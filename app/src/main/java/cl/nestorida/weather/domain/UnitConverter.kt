package cl.nestorida.weather.domain

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class MetricSeverity(
    val label: String,
    val colorHex: Long,
)

enum class StatusBadgeType(val label: String, val colorHex: Long) {
    LIVE("LIVE", 0xFF58C472),
    CACHED("CACHED", 0xFFE8B931),
    OFFLINE("OFFLINE", 0xFFEF6C57),
}

object UnitConverter {
    private const val KMH_TO_MPH = 0.621371
    private const val METERS_PER_MILE = 1609.344
    private const val COLOR_GREEN = 0xFF58C472
    private const val COLOR_LIGHT_GREEN = 0xFF7ED18D
    private const val COLOR_YELLOW = 0xFFE8B931
    private const val COLOR_ORANGE = 0xFFF59B4C
    private const val COLOR_RED = 0xFFEF6C57
    private const val COLOR_PURPLE = 0xFFB86BFF
    private const val COLOR_CRIMSON = 0xFFD9436B
    private const val COLOR_MUTED = 0xFFC5CBD6

    private val hourFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:00", Locale.US)
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val weekdayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.US)

    fun normalizeNearZero(value: Double): Double = if (abs(value) < 0.05) 0.0 else value

    fun formatTemp(tempC: Double?, unit: TemperatureUnit): String {
        if (tempC == null || tempC.isNaN()) return "--"
        val converted = when (unit) {
            TemperatureUnit.CELSIUS -> tempC
            TemperatureUnit.FAHRENHEIT -> tempC * 9.0 / 5.0 + 32.0
        }
        val rounded = converted.roundToInt()
        return "${if (rounded == 0) 0 else rounded}°"
    }

    fun formatWind(kmh: Double?, unit: WindUnit): String {
        if (kmh == null || kmh.isNaN()) return "--"
        val nonNeg = kmh.coerceAtLeast(0.0)
        return when (unit) {
            WindUnit.KMH -> String.format(Locale.US, "%.1f km/h", normalizeNearZero(nonNeg))
            WindUnit.MPH -> String.format(Locale.US, "%.1f mph", normalizeNearZero(nonNeg * KMH_TO_MPH))
        }
    }

    fun formatGustShort(kmh: Double?, unit: WindUnit): String {
        if (kmh == null || kmh.isNaN()) return "--"
        val nonNeg = kmh.coerceAtLeast(0.0)
        return when (unit) {
            WindUnit.KMH -> "${nonNeg.roundToInt()} km/h"
            WindUnit.MPH -> "${(nonNeg * KMH_TO_MPH).roundToInt()} mph"
        }
    }

    fun formatVisibility(meters: Double?, unit: WindUnit): String {
        if (meters == null || meters.isNaN()) return "N/A"
        val nonNeg = meters.coerceAtLeast(0.0)
        return when (unit) {
            WindUnit.KMH -> String.format(Locale.US, "%.1f km", normalizeNearZero(nonNeg / 1000.0))
            WindUnit.MPH -> String.format(Locale.US, "%.1f mi", normalizeNearZero(nonNeg / METERS_PER_MILE))
        }
    }

    fun formatPrecipitation(mm: Double?): String {
        if (mm == null || mm.isNaN()) return "--"
        val nonNeg = mm.coerceAtLeast(0.0)
        return if (nonNeg < 0.05) "0 mm" else String.format(Locale.US, "%.1f mm", nonNeg)
    }

    fun formatPressure(hpa: Double?): String {
        if (hpa == null || hpa.isNaN()) return "--"
        return String.format(Locale.US, "%,d hPa", hpa.roundToInt())
    }

    fun formatPercent(value: Double?): String {
        if (value == null || value.isNaN()) return "--"
        return "${value.roundToInt().coerceIn(0, 100)}%"
    }

    fun formatUvMax(uvMax: Double?): String {
        if (uvMax == null || uvMax.isNaN()) return "--"
        return uvMax.roundToInt().coerceAtLeast(0).toString()
    }

    fun classifyAqi(usAqi: Double?, euAqi: Double?, standard: AqiStandard): MetricSeverity {
        val raw = when (standard) {
            AqiStandard.US -> usAqi
            AqiStandard.EU -> euAqi
        } ?: return MetricSeverity("N/A", COLOR_MUTED)
        if (raw.isNaN()) return MetricSeverity("N/A", COLOR_MUTED)
        val value = raw.roundToInt().coerceAtLeast(0)
        return when (standard) {
            AqiStandard.US -> when {
                value <= 50 -> MetricSeverity("$value · Good", COLOR_GREEN)
                value <= 100 -> MetricSeverity("$value · Moderate", COLOR_YELLOW)
                value <= 150 -> MetricSeverity("$value · Sensitive", COLOR_ORANGE)
                value <= 200 -> MetricSeverity("$value · Unhealthy", COLOR_RED)
                value <= 300 -> MetricSeverity("$value · Very Unhealthy", COLOR_PURPLE)
                else -> MetricSeverity("$value · Hazardous", COLOR_CRIMSON)
            }
            AqiStandard.EU -> when {
                value <= 20 -> MetricSeverity("$value · Good", COLOR_GREEN)
                value <= 40 -> MetricSeverity("$value · Fair", COLOR_LIGHT_GREEN)
                value <= 60 -> MetricSeverity("$value · Moderate", COLOR_YELLOW)
                value <= 80 -> MetricSeverity("$value · Poor", COLOR_ORANGE)
                value <= 100 -> MetricSeverity("$value · Very Poor", COLOR_RED)
                else -> MetricSeverity("$value · Extremely Poor", COLOR_PURPLE)
            }
        }
    }

    fun classifyUv(uvIndex: Double?, isDay: Boolean?): MetricSeverity {
        val effectiveRaw: Double? = when {
            uvIndex != null && !uvIndex.isNaN() -> uvIndex
            isDay == false -> 0.0
            else -> null
        }
        if (effectiveRaw == null) return MetricSeverity("N/A", COLOR_MUTED)
        val value = effectiveRaw.roundToInt().coerceAtLeast(0)
        return when {
            value <= 2 -> MetricSeverity("$value · Low", COLOR_GREEN)
            value <= 5 -> MetricSeverity("$value · Moderate", COLOR_YELLOW)
            value <= 7 -> MetricSeverity("$value · High", COLOR_ORANGE)
            value <= 10 -> MetricSeverity("$value · Very High", COLOR_RED)
            else -> MetricSeverity("$value · Extreme", COLOR_PURPLE)
        }
    }

    fun safeZoneOffset(utcOffsetSeconds: Int): ZoneOffset {
        return runCatching { ZoneOffset.ofTotalSeconds(utcOffsetSeconds) }.getOrDefault(ZoneOffset.UTC)
    }

    fun resolveCityZoneId(timezone: String, utcOffsetSeconds: Int): ZoneId {
        return runCatching { ZoneId.of(timezone) }.getOrElse { safeZoneOffset(utcOffsetSeconds) }
    }

    fun sliceNext24Hours(
        hourly: List<HourlyPoint>,
        nowEpochSec: Long,
        currentTimeEpochSec: Long,
        cityZoneId: ZoneId,
    ): List<HourlyPoint> {
        if (hourly.isEmpty()) return emptyList()
        val nowHourStart = Instant.ofEpochSecond(nowEpochSec)
            .atZone(cityZoneId)
            .truncatedTo(ChronoUnit.HOURS)
            .toEpochSecond()
        val liveSlice = hourly.filter { it.epochSec >= nowHourStart }.take(24)
        if (liveSlice.isNotEmpty()) return liveSlice

        val fallbackHourStart = Instant.ofEpochSecond(currentTimeEpochSec)
            .atZone(cityZoneId)
            .truncatedTo(ChronoUnit.HOURS)
            .toEpochSecond()
        val fallbackSlice = hourly.filter { it.epochSec >= fallbackHourStart }.take(24)
        return fallbackSlice.ifEmpty { hourly.take(24) }
    }

    fun formatHourLabel(epochSec: Long, cityZoneId: ZoneId): String {
        return Instant.ofEpochSecond(epochSec).atZone(cityZoneId).format(hourFormatter)
    }

    fun formatDailyWeekday(epochSec: Long, utcOffsetSeconds: Int): String {
        val localDate = Instant.ofEpochSecond(epochSec)
            .atOffset(safeZoneOffset(utcOffsetSeconds))
            .toLocalDate()
        return localDate.format(weekdayFormatter).uppercase(Locale.US)
    }

    fun formatSunriseSunset(sunriseEpochSec: Long?, sunsetEpochSec: Long?, cityZoneId: ZoneId): String {
        if (sunriseEpochSec == null ||
            sunsetEpochSec == null ||
            sunsetEpochSec <= sunriseEpochSec ||
            (sunsetEpochSec - sunriseEpochSec) >= 86_400L
        ) {
            return "--:-- · --:--"
        }
        val rise = Instant.ofEpochSecond(sunriseEpochSec).atZone(cityZoneId).format(timeFormatter)
        val set = Instant.ofEpochSecond(sunsetEpochSec).atZone(cityZoneId).format(timeFormatter)
        return "$rise · $set"
    }

    fun isStale(nowEpochMs: Long, fetchedAtEpochMs: Long): Boolean {
        val ageMs = nowEpochMs - fetchedAtEpochMs
        return ageMs >= CACHE_TTL_MS || ageMs < CLOCK_SKEW_TOLERANCE_MS
    }

    fun computeStatusBadge(
        isOnline: Boolean,
        lastRefreshError: String?,
        nowEpochMs: Long,
        fetchedAtEpochMs: Long,
    ): StatusBadgeType {
        if (!isOnline) return StatusBadgeType.OFFLINE
        val ageMs = nowEpochMs - fetchedAtEpochMs
        if (lastRefreshError != null || ageMs >= CACHE_TTL_MS || ageMs < CLOCK_SKEW_TOLERANCE_MS) {
            return StatusBadgeType.CACHED
        }
        return StatusBadgeType.LIVE
    }

    fun formatFreshnessSubtitle(
        isOnline: Boolean,
        lastRefreshError: String?,
        nowEpochMs: Long,
        fetchedAtEpochMs: Long,
    ): String {
        val ageMs = nowEpochMs - fetchedAtEpochMs
        val isClockSkew = ageMs < CLOCK_SKEW_TOLERANCE_MS
        val clampedMs = ageMs.coerceAtLeast(0L)
        val rel = formatRelativeAge(clampedMs)

        return when {
            !isOnline -> if (isClockSkew) "Offline · cached" else "Offline · cached $rel"
            lastRefreshError != null -> if (isClockSkew) "Refresh failed · cached" else "Refresh failed · cached $rel"
            isClockSkew -> "Cached"
            clampedMs < 60_000L -> "Updated now"
            else -> "Updated $rel"
        }
    }

    private fun formatRelativeAge(clampedMs: Long): String {
        val minutes = clampedMs / 60_000L
        if (minutes < 1L) return "just now"
        if (minutes < 60L) return "${minutes}m ago"
        val hours = minutes / 60L
        if (hours < 24L) return "${hours}h ago"
        val days = hours / 24L
        return "${days}d ago"
    }
}
