package net.fuelo.testapp.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.fuelo.testapp.model.FuelType
import net.fuelo.testapp.model.GeoBounds
import net.fuelo.testapp.model.MapStation
import net.fuelo.testapp.model.StationFuelPrice
import net.fuelo.testapp.model.StationPriceDetail
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.util.concurrent.ConcurrentHashMap

class FueloRepository {

    private data class TimedEntry<T>(
        val value: T,
        val fetchedAtMs: Long = System.currentTimeMillis()
    ) {
        fun isFresh(): Boolean = (System.currentTimeMillis() - fetchedAtMs) < CACHE_TTL_MS
    }

    private val client get() = HttpClientProvider.client

    // Cache station details per (stationId, fuelType) with TTL
    private val detailCache = ConcurrentHashMap<String, TimedEntry<StationPriceDetail>>()
    // Cache full offered-fuel price list per stationId with TTL
    private val allPricesCache = ConcurrentHashMap<Int, TimedEntry<List<StationFuelPrice>>>()

    fun getCachedDetail(stationId: Int, fuel: FuelType): StationPriceDetail? {
        val entry = detailCache["$stationId:${fuel.apiKey}"] ?: return null
        return if (entry.isFresh()) entry.value else null
    }

    fun clearCaches() {
        detailCache.clear()
        allPricesCache.clear()
    }

    suspend fun fetchStationsInBounds(
        bounds: GeoBounds,
        fuel: FuelType,
        zoom: Int
    ): Result<List<MapStation>> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("lat_max", bounds.latMax.toString())
                .add("lon_max", bounds.lonMax.toString())
                .add("lat_min", bounds.latMin.toString())
                .add("lon_min", bounds.lonMin.toString())
                .add("fuel", fuel.apiKey)
                .add("zoom", zoom.coerceIn(5, 19).toString())
                .build()

            val request = Request.Builder()
                .url("https://m.fuelo.net/ajax/get_gasstations_within_bounds_mysql_clustering")
                .header("User-Agent", USER_AGENT)
                .post(form)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} from Fuelo map endpoint")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val status = json.optString("status")
                if (status == "warning" && json.optInt("count", 0) == 0) {
                    return@runCatching emptyList()
                }
                if (status != "OK") {
                    error(json.optString("text", "Unexpected response status: $status"))
                }

                val arr = json.optJSONArray("gasstations") ?: return@runCatching emptyList()
                val list = ArrayList<MapStation>(arr.length())
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val id = item.optString("id").toIntOrNull() ?: continue
                    val lat = item.optString("lat").toDoubleOrNull() ?: continue
                    val lon = item.optString("lon").toDoubleOrNull() ?: continue
                    val logo = item.optString("logo", "default")
                    val clusterCount = item.optString("cluster_count", "1").toIntOrNull() ?: 1

                    val cached = if (clusterCount == 1) getCachedDetail(id, fuel) else null
                    list.add(
                        MapStation(
                            id = id,
                            lat = lat,
                            lon = lon,
                            logo = logo,
                            clusterCount = clusterCount,
                            name = cached?.name,
                            address = cached?.address,
                            city = cached?.city,
                            fuelLabel = cached?.fuelLabel,
                            price = cached?.price,
                            currency = cached?.currency,
                            detailUrl = cached?.detailUrl
                        )
                    )
                }
                list
            }
        }
    }

    suspend fun fetchStationDetail(
        stationId: Int,
        fuel: FuelType,
        lang: String = "bg"
    ): Result<StationPriceDetail> = withContext(Dispatchers.IO) {
        val cacheKey = "$stationId:${fuel.apiKey}"
        detailCache[cacheKey]?.takeIf { it.isFresh() }?.let { return@withContext Result.success(it.value) }

        runCatching {
            val form = FormBody.Builder()
                .add("id", stationId.toString())
                .add("fuel", fuel.apiKey)
                .add("lang", lang)
                .build()

            val request = Request.Builder()
                .url("https://m.fuelo.net/ajax/m_infowindow_content")
                .header("User-Agent", USER_AGENT)
                .post(form)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} from Fuelo detail endpoint")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                if (json.optString("status") != "OK") {
                    error(json.optString("text", "Failed to load station info"))
                }
                val html = json.optString("text", "")
                val parsed = parseInfowindowHtml(stationId, html)
                detailCache[cacheKey] = TimedEntry(parsed)
                parsed
            }
        }
    }

    suspend fun fetchAllFuelPricesForStation(
        stationId: Int,
        lang: String = "bg"
    ): List<StationFuelPrice> = withContext(Dispatchers.IO) {
        allPricesCache[stationId]?.takeIf { it.isFresh() }?.let { return@withContext it.value }

        val parsed = runCatching {
            val request = Request.Builder()
                .url("https://fuelo.net/gasstation/id/$stationId?lang=$lang")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val html = response.body?.string().orEmpty()
                parseStationPageFuelPrices(html)
            }
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            allPricesCache[stationId] = TimedEntry(parsed)
        }
        parsed
    }

    private fun parseStationPageFuelPrices(html: String): List<StationFuelPrice> {
        val doc = Jsoup.parse(html)
        val rows = doc.select("tr[itemtype*=schema.org/Product]")
        val results = mutableListOf<StationFuelPrice>()

        for (row in rows) {
            val imgSrc = row.selectFirst("img[src*=/img/fuels/]")?.attr("src").orEmpty()
            val fuelSlug = Regex("/img/fuels/[^/]+/([^./]+)\\.png")
                .find(imgSrc)
                ?.groupValues
                ?.getOrNull(1)
                ?.lowercase()

            val fuelType = FuelType.entries.find { it.apiKey == fuelSlug } ?: continue
            val label = row.selectFirst("[itemprop=name]")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: fuelType.fullLabel

            val priceEl = row.selectFirst("[itemprop=price]")
            val priceStr = priceEl?.attr("content")?.takeIf { it.isNotBlank() }
                ?: priceEl?.text()?.trim()
            val price = priceStr?.replace(",", ".")?.toDoubleOrNull() ?: continue
            if (price <= 0.0) continue

            val rawCurr = row.selectFirst("[itemprop=priceCurrency]")?.attr("content")
                ?.trim()?.lowercase().orEmpty()
            val currency = when (rawCurr) {
                "eur", "" -> "€"
                "bgn" -> "лв."
                "gbp" -> "£"
                else -> rawCurr.uppercase()
            }

            results.add(
                StationFuelPrice(
                    fuelType = fuelType,
                    label = label,
                    price = price,
                    currency = currency
                )
            )
        }
        return results
    }

    private fun parseInfowindowHtml(stationId: Int, html: String): StationPriceDetail {
        val doc = Jsoup.parse(html)
        val linkEl = doc.selectFirst("a[href]")
        val href = linkEl?.attr("href")?.takeIf { it.isNotBlank() }
        val detailUrl = href?.let {
            if (it.startsWith("http")) it else "https://m.fuelo.net$it"
        } ?: "https://m.fuelo.net/m/gasstation/$stationId?lang=bg"

        val name = doc.selectFirst("h4")?.text()?.trim().orEmpty()
            .ifBlank { "Station #$stationId" }

        // h5 typically looks like:
        // България, <br />София, бул. Александър Малинов<br>FuelSave 95: 1,47 € <i ...></i>
        val h5Html = doc.selectFirst("h5")?.html().orEmpty()
        val lines = h5Html
            .split(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE))
            .map { Jsoup.parse(it).text().trim() }
            .filter { it.isNotBlank() }

        var priceLine: String? = null
        val addressLines = mutableListOf<String>()

        val priceRegex = Regex("(.+?):\\s*([0-9]+[.,][0-9]+)\\s*([^\\s<]+)?")
        for (line in lines) {
            if (priceLine == null && priceRegex.containsMatchIn(line)) {
                priceLine = line
            } else {
                addressLines.add(line)
            }
        }

        val fullAddress = addressLines
            .joinToString(" ")
            .replace(Regex(",\\s*,"), ",")
            .trim()
            .trimEnd(',')

        // Second line is usually "София, бул. ..."
        val city = addressLines.getOrNull(1)?.substringBefore(",")?.trim()
            ?: addressLines.firstOrNull()?.substringBefore(",")?.trim()

        var fuelLabel: String? = null
        var priceValue: Double? = null
        var currency: String? = null

        if (priceLine != null) {
            val match = priceRegex.find(priceLine)
            if (match != null) {
                fuelLabel = match.groupValues[1].trim()
                priceValue = match.groupValues[2].replace(",", ".").toDoubleOrNull()
                currency = match.groupValues.getOrNull(3)?.trim()?.takeIf { it.isNotBlank() } ?: "€"
            }
        }

        return StationPriceDetail(
            stationId = stationId,
            name = name,
            address = fullAddress,
            city = city,
            fuelLabel = fuelLabel,
            price = priceValue,
            currency = currency,
            detailUrl = detailUrl
        )
    }

    companion object {
        private const val USER_AGENT = "FueloMapTest/1.0"
        private const val CACHE_TTL_MS = 30L * 60L * 1000L
    }
}
