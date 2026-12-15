package cl.nestorida.weather.domain

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val MAX_SAVED_CITIES = 12
const val CACHE_SCHEMA_VERSION = 1
const val PREFS_CITIES_SCHEMA_VERSION = 1
const val CACHE_TTL_MS = 15L * 60L * 1000L
const val CLOCK_SKEW_TOLERANCE_MS = -5_000L

@Serializable
data class SavedCity(
    val id: String,
    val geocodingId: Long? = null,
    val name: String,
    val region: String? = null,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class SavedCitiesEnvelope(
    val schemaVersion: Int,
    val cities: List<SavedCity>,
)

enum class TemperatureUnit {
    CELSIUS,
    FAHRENHEIT,
}

enum class WindUnit {
    KMH,
    MPH,
}

enum class AqiStandard {
    US,
    EU,
}

data class UserPrefs(
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val windUnit: WindUnit = WindUnit.KMH,
    val aqiStandard: AqiStandard = AqiStandard.US,
)

enum class WeatherIconType {
    SUN,
    MOON,
    PARTLY_CLOUDY_DAY,
    PARTLY_CLOUDY_NIGHT,
    CLOUD,
    FOG,
    DRIZZLE,
    RAIN,
    SHOWERS_DAY,
    SHOWERS_NIGHT,
    SNOW,
    THUNDERSTORM,
}

@Serializable
data class CurrentWeather(
    val timeEpochSec: Long,
    val temperatureC: Double,
    val apparentTemperatureC: Double? = null,
    val humidityPct: Double? = null,
    val precipitationMm: Double? = null,
    val pressureMslHpa: Double? = null,
    val windSpeedKmh: Double? = null,
    val cloudCoverPct: Double? = null,
    val dewPointC: Double? = null,
    val visibilityMeters: Double? = null,
    val weatherCode: Int? = null,
    val isDay: Boolean? = null,
    val usAqi: Double? = null,
    val europeanAqi: Double? = null,
    val uvIndex: Double? = null,
)

@Serializable
data class HourlyPoint(
    val epochSec: Long,
    val temperatureC: Double? = null,
    val precipitationProbabilityPct: Double? = null,
    val precipitationMm: Double? = null,
    val weatherCode: Int? = null,
    val windGustsKmh: Double? = null,
    val isDay: Boolean? = null,
)

@Serializable
data class DailyPoint(
    val epochSec: Long,
    val weatherCode: Int? = null,
    val tempMaxC: Double? = null,
    val tempMinC: Double? = null,
    val uvIndexMax: Double? = null,
    val precipitationSumMm: Double? = null,
    val windGustsMaxKmh: Double? = null,
    val sunriseEpochSec: Long? = null,
    val sunsetEpochSec: Long? = null,
)

@Serializable
data class CanonicalWeatherPayload(
    val timezone: String,
    val utcOffsetSeconds: Int,
    val current: CurrentWeather,
    val hourly: List<HourlyPoint>,
    val daily: List<DailyPoint>,
)

@Serializable
data class CachedCityWeather(
    val schemaVersion: Int,
    val fetchedAtEpochMs: Long,
    val payload: CanonicalWeatherPayload,
)

data class GeocodingCandidate(
    val geocodingId: Long,
    val name: String,
    val region: String?,
    val country: String?,
    val latitude: Double,
    val longitude: Double,
) {
    fun toSavedCity(): SavedCity = SavedCity(
        id = "geo_$geocodingId",
        geocodingId = geocodingId,
        name = name,
        region = region,
        country = country,
        latitude = latitude,
        longitude = longitude,
    )
}

data class RemoveCityResult(
    val removed: Boolean,
    val removedIndex: Int,
    val remainingCities: List<SavedCity>,
)

sealed class WeatherException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Network(message: String = "Network unavailable", cause: Throwable? = null) : WeatherException(message, cause)
    class RateLimited(message: String = "Rate limited by Open-Meteo") : WeatherException(message)
    class Http(val statusCode: Int, message: String) : WeatherException(message)
    class MalformedResponse(message: String, cause: Throwable? = null) : WeatherException(message, cause)
}

object DefaultCities {
    val list: List<SavedCity> = listOf(
        SavedCity(
            id = "santiago_cl",
            geocodingId = 3871336L,
            name = "Santiago",
            region = "Santiago Metropolitan",
            country = "Chile",
            latitude = -33.45694,
            longitude = -70.64827,
        ),
        SavedCity(
            id = "tokyo_jp",
            geocodingId = 1850147L,
            name = "Tokyo",
            region = "Tokyo",
            country = "Japan",
            latitude = 35.6895,
            longitude = 139.69171,
        ),
        SavedCity(
            id = "london_gb",
            geocodingId = 2643743L,
            name = "London",
            region = "England",
            country = "United Kingdom",
            latitude = 51.50853,
            longitude = -0.12574,
        ),
    )
}

fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earthRadiusKm = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2.0).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2.0).pow(2)
    return 2.0 * earthRadiusKm * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
}

fun isCityAlreadySaved(savedCities: List<SavedCity>, candidate: SavedCity): Boolean {
    return savedCities.any { existing ->
        (existing.id == candidate.id) ||
            (existing.geocodingId != null && candidate.geocodingId != null && existing.geocodingId == candidate.geocodingId) ||
            haversineKm(existing.latitude, existing.longitude, candidate.latitude, candidate.longitude) < 3.0
    }
}

fun isCityAlreadySaved(savedCities: List<SavedCity>, candidate: GeocodingCandidate): Boolean {
    return isCityAlreadySaved(savedCities, candidate.toSavedCity())
}

fun formatLocationSubtitle(region: String?, country: String?): String {
    return listOfNotNull(region, country)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase(Locale.US) }
        .joinToString(" · ")
}

fun formatLocationEyebrow(city: SavedCity): String {
    return formatLocationSubtitle(city.region, city.country).uppercase(Locale.US)
}

fun formatLocationCompact(name: String, region: String?, country: String?): String {
    val suffix = listOfNotNull(region, country)
        .map { it.trim() }
        .firstOrNull { it.isNotBlank() && !it.equals(name.trim(), ignoreCase = true) }
    return if (suffix != null) "${name.trim()}, $suffix" else name.trim()
}

fun formatLocationCompact(city: SavedCity): String {
    return formatLocationCompact(city.name, city.region, city.country)
}
