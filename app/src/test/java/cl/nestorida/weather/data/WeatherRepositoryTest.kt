package cl.nestorida.weather.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import cl.nestorida.weather.data.api.OpenMeteoClient
import cl.nestorida.weather.data.cache.WeatherCacheStore
import cl.nestorida.weather.data.network.OnlineStatusProvider
import cl.nestorida.weather.data.prefs.UserPrefsStore
import cl.nestorida.weather.domain.DefaultCities
import cl.nestorida.weather.domain.StatusBadgeType
import cl.nestorida.weather.domain.UnitConverter
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class WeatherRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer

    private val validForecastJson = """
        {
          "timezone": "America/Santiago",
          "utc_offset_seconds": -10800,
          "current": {
            "time": 1797352200,
            "temperature_2m": 15.0,
            "weather_code": 1,
            "is_day": 1
          },
          "hourly": {
            "time": [1797350400],
            "temperature_2m": [15.0]
          },
          "daily": {
            "time": [1797303600],
            "temperature_2m_max": [22.0],
            "temperature_2m_min": [12.0]
          }
        }
    """.trimIndent()

    private val validAqiJson = """{"current":{"us_aqi":42.0,"european_aqi":28.0,"uv_index":3.0}}"""

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private class FakeOnlineProvider(initial: Boolean = true) : OnlineStatusProvider {
        val mutable = MutableStateFlow(initial)
        override val isOnline: StateFlow<Boolean> = mutable
    }

    @Test
    fun aqiFailureDegradesGracefullyWithoutCancellingForecast() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path!!.startsWith("/v1/forecast") -> MockResponse().setBody(validForecastJson)
                    request.path!!.startsWith("/v1/air-quality") -> MockResponse().setResponseCode(500)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "p1.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cache = WeatherCacheStore(File(tempFolder.root, "c1"))
        val client = OpenMeteoClient(
            forecastBaseUrl = server.url("/v1/forecast"),
            airQualityBaseUrl = server.url("/v1/air-quality"),
            geocodingBaseUrl = server.url("/v1/search"),
        )
        var nowMs = 500_000L
        val repo = WeatherRepository(client, cache, prefs, online, WeatherClock { nowMs })
        repo.initializeIfNeeded(DefaultCities.list)

        val result = repo.refreshCity(DefaultCities.list[0], explicit = true)
        assertTrue(result is RefreshResult.Success)
        val entry = repo.cachedByCityId.value["santiago_cl"]!!
        assertEquals(15.0, entry.payload.current.temperatureC, 0.01)
        assertNull(entry.payload.current.usAqi)
        assertNull(repo.lastErrorByCityId.value["santiago_cl"])

        // Backward clock jump before next commit updates nowEpochMs directly -> still LIVE
        nowMs = 100_000L
        val result2 = repo.refreshCity(DefaultCities.list[0], explicit = true)
        assertTrue(result2 is RefreshResult.Success)
        assertEquals(100_000L, repo.nowEpochMs.value)
        assertEquals(
            StatusBadgeType.LIVE,
            UnitConverter.computeStatusBadge(true, null, repo.nowEpochMs.value, 100_000L),
        )
    }

    @Test
    fun singleFlightCoalescesAndCallerCancellationDoesNotPoisonSibling() = runTest {
        val forecastHits = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path!!.startsWith("/v1/forecast") -> {
                        forecastHits.incrementAndGet()
                        MockResponse().setBody(validForecastJson).setBodyDelay(150, TimeUnit.MILLISECONDS)
                    }
                    request.path!!.startsWith("/v1/air-quality") -> MockResponse().setBody(validAqiJson)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "p2.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cache = WeatherCacheStore(File(tempFolder.root, "c2"))
        val client = OpenMeteoClient(
            forecastBaseUrl = server.url("/v1/forecast"),
            airQualityBaseUrl = server.url("/v1/air-quality"),
            geocodingBaseUrl = server.url("/v1/search"),
        )
        val repo = WeatherRepository(client, cache, prefs, online, WeatherClock { 1_000_000L })
        repo.initializeIfNeeded(DefaultCities.list)

        val caller1 = async { repo.refreshCity(DefaultCities.list[0], explicit = true) }
        val caller2 = async { repo.refreshCity(DefaultCities.list[0], explicit = true) }
        delay(40)
        caller1.cancel()

        val result2 = caller2.await()
        assertTrue(result2 is RefreshResult.Success)
        assertEquals(1, forecastHits.get())
        assertTrue(repo.refreshingCityIds.value.isEmpty())
    }

    @Test
    fun deleteWhileRefreshingLeavesNoZombieCacheOrMemoryEntry() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return MockResponse().setBody(validForecastJson).setBodyDelay(200, TimeUnit.MILLISECONDS)
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "p3.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cacheDir = File(tempFolder.root, "c3")
        val cache = WeatherCacheStore(cacheDir)
        val client = OpenMeteoClient(
            forecastBaseUrl = server.url("/v1/forecast"),
            airQualityBaseUrl = server.url("/v1/air-quality"),
            geocodingBaseUrl = server.url("/v1/search"),
        )
        val repo = WeatherRepository(client, cache, prefs, online, WeatherClock { 1_000_000L })
        repo.initializeIfNeeded(DefaultCities.list)

        val target = DefaultCities.list[2] // london_gb
        val refreshJob = async {
            runCatching { repo.refreshCity(target, explicit = true) }
        }
        delay(50)
        val removeResult = repo.deleteCity(target.id)
        assertTrue(removeResult.removed)
        refreshJob.await()

        assertNull(repo.cachedByCityId.value[target.id])
        assertNull(repo.lastErrorByCityId.value[target.id])
        assertFalse(File(cacheDir, "${target.id}.json").exists())
        assertTrue(repo.refreshingCityIds.value.isEmpty())
    }

    @Test
    fun malformedResponsePreservesExistingCacheAndNeedsAutoRefreshClearsError() = runTest {
        val failNext = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path!!.startsWith("/v1/forecast") -> {
                        if (failNext.get() == 0) {
                            MockResponse().setBody(validForecastJson)
                        } else {
                            MockResponse().setBody("""{"current":{"time":1,"temperature_2m":null}}""")
                        }
                    }
                    request.path!!.startsWith("/v1/air-quality") -> MockResponse().setBody(validAqiJson)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "p4.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cache = WeatherCacheStore(File(tempFolder.root, "c4"))
        val client = OpenMeteoClient(
            forecastBaseUrl = server.url("/v1/forecast"),
            airQualityBaseUrl = server.url("/v1/air-quality"),
            geocodingBaseUrl = server.url("/v1/search"),
        )
        val repo = WeatherRepository(client, cache, prefs, online, WeatherClock { 1_000_000L })
        repo.initializeIfNeeded(DefaultCities.list)

        assertTrue(repo.refreshCity(DefaultCities.list[0], explicit = true) is RefreshResult.Success)
        assertFalse(repo.needsAutoRefresh("santiago_cl"))

        // Malformed response fails without wiping valid cached payload
        failNext.set(1)
        val failRes = repo.refreshCity(DefaultCities.list[0], explicit = true)
        assertTrue(failRes is RefreshResult.Failure)
        assertNotNull(repo.cachedByCityId.value["santiago_cl"])
        assertNotNull(repo.lastErrorByCityId.value["santiago_cl"])
        assertTrue(repo.needsAutoRefresh("santiago_cl"))

        // Next success clears error
        failNext.set(0)
        assertTrue(repo.refreshCity(DefaultCities.list[0], explicit = true) is RefreshResult.Success)
        assertNull(repo.lastErrorByCityId.value["santiago_cl"])
    }

    @Test
    fun initializeIfNeededIsIdempotentAndDoesNotClobberFresherStateOrActiveTmp() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.startsWith("/v1/forecast") -> MockResponse().setBody(validForecastJson)
                request.path!!.startsWith("/v1/air-quality") -> MockResponse().setBody(validAqiJson)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "p5.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cacheDir = File(tempFolder.root, "c5")
        val cache = WeatherCacheStore(cacheDir)
        val client = OpenMeteoClient(
            forecastBaseUrl = server.url("/v1/forecast"),
            airQualityBaseUrl = server.url("/v1/air-quality"),
            geocodingBaseUrl = server.url("/v1/search"),
        )
        val repo = WeatherRepository(client, cache, prefs, online, WeatherClock { 2_000_000L })
        repo.initializeIfNeeded(DefaultCities.list)
        assertTrue(repo.refreshCity(DefaultCities.list[0], explicit = true) is RefreshResult.Success)

        // Simulate an active in-progress .tmp file created after initialization
        val activeTmp = File(cacheDir, "cache_active.tmp").apply { writeText("in-progress") }
        // Second initializeIfNeeded (e.g. Activity recreation) must be a no-op
        repo.initializeIfNeeded(DefaultCities.list)
        assertTrue(activeTmp.exists())
        assertEquals(2_000_000L, repo.cachedByCityId.value["santiago_cl"]?.fetchedAtEpochMs)
    }

    @Test
    fun deleteWhileRefreshingFailureAndDeleteThenReaddLeaveNoStaleState() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return MockResponse().setResponseCode(500).setBodyDelay(200, TimeUnit.MILLISECONDS)
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "p6.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cacheDir = File(tempFolder.root, "c6")
        val cache = WeatherCacheStore(cacheDir)
        val client = OpenMeteoClient(
            forecastBaseUrl = server.url("/v1/forecast"),
            airQualityBaseUrl = server.url("/v1/air-quality"),
            geocodingBaseUrl = server.url("/v1/search"),
        )
        val repo = WeatherRepository(client, cache, prefs, online, WeatherClock { 1_000_000L })
        repo.initializeIfNeeded(DefaultCities.list)

        val target = DefaultCities.list[2] // london_gb
        val failingRefresh = async { runCatching { repo.refreshCity(target, explicit = true) } }
        delay(50)
        assertTrue(repo.deleteCity(target.id).removed)
        // Immediately re-add target while old cancelled refresh unwinds
        assertTrue(prefs.addCity(target))
        failingRefresh.await()

        // Old cancelled failure must NOT pollute re-added city's error state
        assertNull(repo.lastErrorByCityId.value[target.id])
        assertNull(repo.cachedByCityId.value[target.id])
    }
}
