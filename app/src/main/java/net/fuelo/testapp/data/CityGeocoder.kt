package net.fuelo.testapp.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.fuelo.testapp.model.CityOption
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class CityGeocoder {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun searchCity(query: String): Result<List<CityOption>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url =
                "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=6&addressdetails=1"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "FueloMapTestApp/1.0 (Android)")
                .header("Accept-Language", "bg,en")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Geocoder HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val arr = JSONArray(body)
                val results = mutableListOf<CityOption>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                    val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                    val displayName = obj.optString("display_name", query)
                    val shortName = obj.optString("name").takeIf { it.isNotBlank() }
                        ?: displayName.substringBefore(",")
                    val subtitle = displayName.substringAfter(",", "").trim()
                    results.add(
                        CityOption(
                            name = shortName,
                            subtitle = subtitle,
                            lat = lat,
                            lon = lon,
                            radiusKm = 12.0
                        )
                    )
                }
                results
            }
        }
    }
}
