package net.fuelo.testapp.model

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class FuelType(
    val apiKey: String,
    val shortLabel: String,
    val fullLabel: String
) {
    GASOLINE("gasoline", "A95", "Gasoline A95"),
    DIESEL("diesel", "Diesel", "Diesel"),
    LPG("lpg", "LPG", "LPG / Autogas"),
    METHANE("methane", "CNG", "Methane (CNG)"),
    GASOLINE_95_PLUS("gasoline95plus", "A95+", "Gasoline A95+"),
    GASOLINE_98("gasoline98", "A98", "Gasoline A98"),
    GASOLINE_100("gasoline98plus", "A100", "Gasoline A100"),
    DIESEL_PLUS("dieselplus", "Diesel+", "Diesel Premium"),
    ELECTRICITY("electricity", "EV", "Electricity");
}

enum class ListMode(val label: String) {
    MAP_VIEW("In View"),
    NEARBY("Nearby"),
    RADIUS("In Radius"),
    CITY("City")
}

enum class SortOrder(val label: String) {
    CHEAPEST("Cheapest"),
    CLOSEST("Closest")
}

data class GeoPointData(
    val lat: Double,
    val lon: Double
)

data class GeoBounds(
    val latMin: Double,
    val latMax: Double,
    val lonMin: Double,
    val lonMax: Double
) {
    fun contains(lat: Double, lon: Double): Boolean {
        return lat in latMin..latMax && lon in lonMin..lonMax
    }
}

data class StationPriceDetail(
    val stationId: Int,
    val name: String,
    val address: String,
    val city: String?,
    val fuelLabel: String?,
    val price: Double?,
    val currency: String?,
    val detailUrl: String?
)

data class StationFuelPrice(
    val fuelType: FuelType,
    val label: String,
    val price: Double,
    val currency: String
) {
    val formattedPrice: String
        get() = String.format(java.util.Locale.US, "%.2f %s", price, currency)
}

data class MapStation(
    val id: Int,
    val lat: Double,
    val lon: Double,
    val logo: String,
    val clusterCount: Int = 1,
    val name: String? = null,
    val address: String? = null,
    val city: String? = null,
    val fuelLabel: String? = null,
    val price: Double? = null,
    val currency: String? = null,
    val detailUrl: String? = null,
    val isLoadingPrice: Boolean = false,
    val distanceKm: Double? = null
) {
    val isCluster: Boolean get() = clusterCount > 1

    val displayName: String
        get() = name?.takeIf { it.isNotBlank() }
            ?: logo.replace("-", " ").replaceFirstChar { it.uppercase() } + " #$id"

    val formattedPrice: String?
        get() = price?.let { p ->
            val cur = currency ?: "€"
            String.format(java.util.Locale.US, "%.2f %s", p, cur)
        }
}

data class CityOption(
    val name: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
    val radiusKm: Double = 12.0
)

val DEFAULT_BULGARIAN_CITIES = listOf(
    CityOption("Sofia", "София", 42.6977, 23.3219, 15.0),
    CityOption("Plovdiv", "Пловдив", 42.1354, 24.7453, 12.0),
    CityOption("Varna", "Варна", 43.2141, 27.9147, 12.0),
    CityOption("Burgas", "Бургас", 42.5048, 27.4626, 12.0),
    CityOption("Ruse", "Русе", 43.8356, 25.9657, 10.0),
    CityOption("Stara Zagora", "Стара Загора", 42.4258, 25.6345, 10.0),
    CityOption("Pleven", "Плевен", 43.4170, 24.6067, 10.0),
    CityOption("Veliko Tarnovo", "Велико Търново", 43.0757, 25.6172, 10.0),
    CityOption("Blagoevgrad", "Благоевград", 42.0119, 23.0897, 10.0)
)

fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return r * c
}

fun boundsAroundPoint(lat: Double, lon: Double, radiusKm: Double): GeoBounds {
    val latDelta = radiusKm / 111.0
    val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.1)
    val lonDelta = radiusKm / (111.320 * cosLat)
    return GeoBounds(
        latMin = (lat - latDelta).coerceIn(-85.0, 85.0),
        latMax = (lat + latDelta).coerceIn(-85.0, 85.0),
        lonMin = (lon - lonDelta).coerceIn(-180.0, 180.0),
        lonMax = (lon + lonDelta).coerceIn(-180.0, 180.0)
    )
}
