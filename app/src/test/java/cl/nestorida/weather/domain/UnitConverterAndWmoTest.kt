package cl.nestorida.weather.domain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class UnitConverterAndWmoTest {
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        // Force Chilean Spanish locale to verify Locale.US formatting everywhere
        Locale.setDefault(Locale.forLanguageTag("es-CL"))
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun formattingUsesLocaleUsAndNormalizesNegativeZero() {
        assertEquals("0°", UnitConverter.formatTemp(-0.3, TemperatureUnit.CELSIUS))
        assertEquals("32°", UnitConverter.formatTemp(0.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("72°", UnitConverter.formatTemp(22.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("--", UnitConverter.formatTemp(null, TemperatureUnit.CELSIUS))

        assertEquals("11.1 km/h", UnitConverter.formatWind(11.1, WindUnit.KMH))
        assertEquals("0.0 km/h", UnitConverter.formatWind(-0.02, WindUnit.KMH))
        assertEquals("6.9 mph", UnitConverter.formatWind(11.1, WindUnit.MPH))

        assertEquals("0 mm", UnitConverter.formatPrecipitation(0.04))
        assertEquals("0 mm", UnitConverter.formatPrecipitation(-0.1))
        assertEquals("0.4 mm", UnitConverter.formatPrecipitation(0.4))

        assertEquals("1,013 hPa", UnitConverter.formatPressure(1013.2))
        assertEquals("16.0 km", UnitConverter.formatVisibility(16_000.0, WindUnit.KMH))
        assertEquals("9.9 mi", UnitConverter.formatVisibility(16_000.0, WindUnit.MPH))
        assertEquals("N/A", UnitConverter.formatVisibility(null, WindUnit.KMH))
    }

    @Test
    fun aqiAndUvRoundBeforeThresholdClassification() {
        // US AQI all 6 bands + boundary rounding
        assertEquals("50 · Good", UnitConverter.classifyAqi(50.4, null, AqiStandard.US).label)
        assertEquals("51 · Moderate", UnitConverter.classifyAqi(50.6, null, AqiStandard.US).label)
        assertEquals("101 · Sensitive", UnitConverter.classifyAqi(101.0, null, AqiStandard.US).label)
        assertEquals("175 · Unhealthy", UnitConverter.classifyAqi(175.0, null, AqiStandard.US).label)
        assertEquals("245 · Very Unhealthy", UnitConverter.classifyAqi(245.0, null, AqiStandard.US).label)
        assertEquals("350 · Hazardous", UnitConverter.classifyAqi(350.0, null, AqiStandard.US).label)
        assertEquals("N/A", UnitConverter.classifyAqi(null, 20.0, AqiStandard.US).label)

        // EU AQI all 6 bands
        assertEquals("20 · Good", UnitConverter.classifyAqi(null, 20.4, AqiStandard.EU).label)
        assertEquals("21 · Fair", UnitConverter.classifyAqi(null, 20.6, AqiStandard.EU).label)
        assertEquals("55 · Moderate", UnitConverter.classifyAqi(null, 55.0, AqiStandard.EU).label)
        assertEquals("75 · Poor", UnitConverter.classifyAqi(null, 75.0, AqiStandard.EU).label)
        assertEquals("95 · Very Poor", UnitConverter.classifyAqi(null, 95.0, AqiStandard.EU).label)
        assertEquals("115 · Extremely Poor", UnitConverter.classifyAqi(null, 115.0, AqiStandard.EU).label)

        // UV all 5 bands + boundary rounding + nighttime rule
        assertEquals("2 · Low", UnitConverter.classifyUv(2.4, isDay = true).label)
        assertEquals("3 · Moderate", UnitConverter.classifyUv(2.6, isDay = true).label)
        assertEquals("7 · High", UnitConverter.classifyUv(7.0, isDay = true).label)
        assertEquals("10 · Very High", UnitConverter.classifyUv(10.0, isDay = true).label)
        assertEquals("11 · Extreme", UnitConverter.classifyUv(11.2, isDay = true).label)
        assertEquals("0 · Low", UnitConverter.classifyUv(null, isDay = false).label)
        assertEquals("N/A", UnitConverter.classifyUv(null, isDay = true).label)
        assertEquals("N/A", UnitConverter.classifyUv(null, isDay = null).label)
    }

    @Test
    fun halfHourTimezoneHourlySlicingAndFallbacks() {
        // Asia/Kolkata (UTC+5:30 = +19800s)
        val kolkataZone = UnitConverter.resolveCityZoneId("Asia/Kolkata", 19_800)
        // 22:00 IST = 16:30 UTC (epoch divisible by 1800, NOT by 3600)
        val base22Ist = LocalDate.of(2026, 12, 15)
            .atTime(22, 0)
            .atZone(kolkataZone)
            .toEpochSecond()

        val hourly = (0 until 48).map { offset ->
            HourlyPoint(epochSec = base22Ist + offset * 3600L, temperatureC = 20.0 + offset)
        }

        // At 22:30 IST, 22:00 IST must still be included as index 0
        val now2230Ist = base22Ist + 1800L
        val sliced = UnitConverter.sliceNext24Hours(hourly, now2230Ist, base22Ist, kolkataZone)
        assertEquals(24, sliced.size)
        assertEquals(base22Ist, sliced.first().epochSec)
        assertEquals("22:00", UnitConverter.formatHourLabel(sliced.first().epochSec, kolkataZone))

        // Far-future clock falls back to currentTimeEpochSec
        val farFuture = base22Ist + 10L * 86_400L
        val fallback = UnitConverter.sliceNext24Hours(hourly, farFuture, base22Ist + 3600L, kolkataZone)
        assertEquals(24, fallback.size)
        assertEquals(base22Ist + 3600L, fallback.first().epochSec)

        // Even if currentTimeEpochSec is past end of hourly, ultimate fallback returns hourly.take(24)
        val ultimate = UnitConverter.sliceNext24Hours(hourly, farFuture, farFuture, kolkataZone)
        assertEquals(24, ultimate.size)
        assertEquals(base22Ist, ultimate.first().epochSec)
    }

    @Test
    fun dailyWeekdayFormattingSurvivesChileAprilDstFallback() {
        // America/Santiago falls back from CLST (-03:00, -10800s) to CLT (-04:00) on first Sunday of April (2026-04-05)
        // Open-Meteo returns daily.time stepped by exact 86400s using fixed utc_offset_seconds = -10800
        val clstOffset = ZoneOffset.ofTotalSeconds(-10_800)
        val day0Epoch = LocalDate.of(2026, 4, 3) // Friday
            .atStartOfDay(clstOffset)
            .toEpochSecond()
        val weekdays = (0 until 6).map { i ->
            UnitConverter.formatDailyWeekday(day0Epoch + i * 86_400L, -10_800)
        }
        assertEquals(listOf("FRI", "SAT", "SUN", "MON", "TUE", "WED"), weekdays)

        // Out-of-range offset safely defaults to UTC
        assertEquals(ZoneOffset.UTC, UnitConverter.safeZoneOffset(999_999))
    }

    @Test
    fun polarSunriseSunsetHandledCleanly() {
        val utc = ZoneId.of("UTC")
        val midnight = LocalDate.of(2026, 12, 15).atStartOfDay(ZoneOffset.UTC).toEpochSecond()
        assertEquals("--:-- · --:--", UnitConverter.formatSunriseSunset(midnight, midnight, utc))
        assertEquals("--:-- · --:--", UnitConverter.formatSunriseSunset(midnight, midnight + 86_400L, utc))
        assertEquals("--:-- · --:--", UnitConverter.formatSunriseSunset(null, midnight + 3600L, utc))
        assertEquals("06:00 · 20:00", UnitConverter.formatSunriseSunset(midnight + 6 * 3600L, midnight + 20 * 3600L, utc))
    }

    @Test
    fun weatherTodaySummaryIsSnowSafeNullSafeAndUnitReactive() {
        val snowDay = DailyPoint(
            epochSec = 0L,
            weatherCode = 71,
            tempMinC = -4.0,
            tempMaxC = 1.0,
            precipitationSumMm = 0.3,
            windGustsMaxKmh = 30.0,
        )
        val summaryC = WmoMapper.buildTodaySummary(snowDay, UserPrefs())
        assertTrue(summaryC.contains("Snow expected today (0.3 mm)."))
        assertFalse(summaryC.contains("rain"))
        assertTrue(summaryC.contains("-4°–1°"))
        assertTrue(summaryC.contains("30 km/h"))

        val summaryF = WmoMapper.buildTodaySummary(
            snowDay,
            UserPrefs(TemperatureUnit.FAHRENHEIT, WindUnit.MPH, AqiStandard.US),
        )
        assertTrue(summaryF.contains("25°–34°"))
        assertTrue(summaryF.contains("19 mph"))

        // Null optional fields omit gusts cleanly and use fallback lead
        val sparseDay = DailyPoint(
            epochSec = 0L,
            weatherCode = null,
            tempMinC = 10.0,
            tempMaxC = 20.0,
            precipitationSumMm = 3.2,
            windGustsMaxKmh = null,
        )
        val sparseSummary = WmoMapper.buildTodaySummary(sparseDay, UserPrefs())
        assertEquals("Forecast for today with precipitation (3.2 mm). Temperatures 10°–20°.", sparseSummary)
    }

    @Test
    fun freshnessSubtitleAndStatusBadgeMatrix() {
        val fetched = 1_000_000L

        // Within -5s tolerance is still LIVE + Updated now
        assertEquals(StatusBadgeType.LIVE, UnitConverter.computeStatusBadge(true, null, fetched - 2_000L, fetched))
        assertEquals("Updated now", UnitConverter.formatFreshnessSubtitle(true, null, fetched - 2_000L, fetched))

        // Backward clock skew (< -5s) -> CACHED + "Cached"
        assertEquals(StatusBadgeType.CACHED, UnitConverter.computeStatusBadge(true, null, fetched - 10_000L, fetched))
        assertEquals("Cached", UnitConverter.formatFreshnessSubtitle(true, null, fetched - 10_000L, fetched))
        assertEquals("Offline · cached", UnitConverter.formatFreshnessSubtitle(false, null, fetched - 10_000L, fetched))
        assertEquals("Refresh failed · cached", UnitConverter.formatFreshnessSubtitle(true, "err", fetched - 10_000L, fetched))

        // Exact 15m boundary -> CACHED
        val at15m = fetched + CACHE_TTL_MS
        assertEquals(StatusBadgeType.CACHED, UnitConverter.computeStatusBadge(true, null, at15m, fetched))
        assertEquals("Updated 15m ago", UnitConverter.formatFreshnessSubtitle(true, null, at15m, fetched))

        // Offline and Refresh failed relative labels
        assertEquals(StatusBadgeType.OFFLINE, UnitConverter.computeStatusBadge(false, "err", fetched + 30_000L, fetched))
        assertEquals("Offline · cached just now", UnitConverter.formatFreshnessSubtitle(false, null, fetched + 30_000L, fetched))
        assertEquals("Refresh failed · cached 2h ago", UnitConverter.formatFreshnessSubtitle(true, "err", fetched + 2 * 3_600_000L, fetched))
        assertEquals("Updated 2d ago", UnitConverter.formatFreshnessSubtitle(true, null, fetched + 48 * 3_600_000L, fetched))
    }

    @Test
    fun locationFormattingAndDeduplication() {
        val singapore = SavedCity("geo_1", 1L, "Singapore", null, "Singapore", 1.29, 103.85)
        assertEquals("Singapore", formatLocationCompact(singapore))
        assertEquals("SINGAPORE", formatLocationEyebrow(singapore))
        assertEquals("Singapore", formatLocationSubtitle("Singapore", "singapore"))

        val santiagoCandidate = GeocodingCandidate(3871336L, "Santiago", "Santiago Metropolitan", "Chile", -33.45694, -70.64827)
        assertTrue(isCityAlreadySaved(DefaultCities.list, santiagoCandidate))

        val nearSantiago = GeocodingCandidate(9999999L, "Providencia", "Santiago Metropolitan", "Chile", -33.4500, -70.6483)
        assertTrue(isCityAlreadySaved(DefaultCities.list, nearSantiago))

        val santiagoEs = GeocodingCandidate(3109642L, "Santiago de Compostela", "Galicia", "Spain", 42.8805, -8.5457)
        assertFalse(isCityAlreadySaved(DefaultCities.list, santiagoEs))
    }
}
