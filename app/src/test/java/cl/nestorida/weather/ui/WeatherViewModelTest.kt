package cl.nestorida.weather.ui

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import cl.nestorida.weather.data.WeatherClock
import cl.nestorida.weather.data.WeatherRepository
import cl.nestorida.weather.data.api.OpenMeteoClient
import cl.nestorida.weather.data.cache.WeatherCacheStore
import cl.nestorida.weather.data.network.OnlineStatusProvider
import cl.nestorida.weather.data.prefs.UserPrefsStore
import cl.nestorida.weather.domain.DefaultCities
import cl.nestorida.weather.domain.StatusBadgeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class WeatherViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var viewModelStore: ViewModelStore
    private val mainDispatcher = UnconfinedTestDispatcher()

    private val validForecastJson = """
        {
          "timezone": "America/Santiago",
          "utc_offset_seconds": -10800,
          "current": { "time": 1797352200, "temperature_2m": 16.0, "weather_code": 0, "is_day": 1 },
          "hourly": { "time": [1797350400], "temperature_2m": [16.0] },
          "daily": { "time": [1797303600], "temperature_2m_max": [22.0], "temperature_2m_min": [12.0] }
        }
    """.trimIndent()
    private val validAqiJson = """{"current":{"us_aqi":35.0,"european_aqi":20.0,"uv_index":2.0}}"""
    private val geocodingJson = """
        {"results":[{"id":5128581,"name":"New York","admin1":"New York","country":"United States","latitude":40.71427,"longitude":-74.00597}]}
    """.trimIndent()

    private class FakeOnlineProvider(initial: Boolean) : OnlineStatusProvider {
        val mutable = MutableStateFlow(initial)
        override val isOnline: StateFlow<Boolean> = mutable
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        viewModelStore = ViewModelStore()
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun createVm(repo: WeatherRepository, prefs: UserPrefsStore): WeatherViewModel {
        return ViewModelProvider(
            viewModelStore,
            WeatherViewModel.Factory(repo, prefs),
        )[WeatherViewModel::class.java]
    }

    private fun buildClient(): OpenMeteoClient = OpenMeteoClient(
        forecastBaseUrl = server.url("/v1/forecast"),
        airQualityBaseUrl = server.url("/v1/air-quality"),
        geocodingBaseUrl = server.url("/v1/search"),
    )

    @Test
    fun fiveBranchProjectionShowsLoadingForUnvisitedAdjacentCityAndErrorWhenOffline() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.startsWith("/v1/forecast") -> MockResponse().setBody(validForecastJson)
                request.path!!.startsWith("/v1/air-quality") -> MockResponse().setBody(validAqiJson)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "vm1.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cache = WeatherCacheStore(File(tempFolder.root, "vmc1"))
        val repo = WeatherRepository(buildClient(), cache, prefs, online, WeatherClock { 1_000_000L })
        val vm = createVm(repo, prefs)

        val collectJob = backgroundScope.launch { vm.uiState.collect {} }

        // Wait for initialization & city 0 fetch
        val loadedState = vm.uiState.first {
            it.isInitialized && it.cityPageStates["santiago_cl"] is CityPageState.Content
        }
        assertEquals("santiago_cl", loadedState.effectiveActiveCityId)

        // Branch 5: unvisited adjacent city while online MUST project as Loading (never Error flash mid-swipe!)
        assertTrue(loadedState.cityPageStates["tokyo_jp"] is CityPageState.Loading)

        // Go offline -> uncached city transitions immediately to Error with offline copy
        online.mutable.value = false
        val offlineState = vm.uiState.first { !it.isOnline }
        val tokyoState = offlineState.cityPageStates["tokyo_jp"]
        assertTrue(tokyoState is CityPageState.Error)
        assertTrue((tokyoState as CityPageState.Error).message.contains("offline", ignoreCase = true))

        collectJob.cancel()
    }

    @Test
    fun reconnectClearsGhostRefreshErrorAndDeleteActiveSelectsNeighbor() = runTest {
        val failForecast = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.startsWith("/v1/forecast") -> {
                    if (failForecast.get() == 1) MockResponse().setResponseCode(500)
                    else MockResponse().setBody(validForecastJson)
                }
                request.path!!.startsWith("/v1/air-quality") -> MockResponse().setBody(validAqiJson)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "vm2.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cache = WeatherCacheStore(File(tempFolder.root, "vmc2"))
        val repo = WeatherRepository(buildClient(), cache, prefs, online, WeatherClock { 1_000_000L })
        val vm = createVm(repo, prefs)
        val collectJob = backgroundScope.launch { vm.uiState.collect {} }

        vm.uiState.first { it.isInitialized && it.cityPageStates["santiago_cl"] is CityPageState.Content }

        // Simulate offline + explicit manual refresh failure -> records lastRefreshError
        online.mutable.value = false
        failForecast.set(1)
        vm.onManualRefresh()
        vm.uiState.first { repo.lastErrorByCityId.value["santiago_cl"] != null }

        // Reconnect with healthy server -> clears ghost error and restores LIVE badge
        failForecast.set(0)
        online.mutable.value = true
        val recovered = vm.uiState.first {
            val st = it.cityPageStates["santiago_cl"]
            st is CityPageState.Content && st.statusBadge == StatusBadgeType.LIVE
        }
        assertEquals(StatusBadgeType.LIVE, (recovered.cityPageStates["santiago_cl"] as CityPageState.Content).statusBadge)

        // Select day on active city, then delete active city -> selects adjacent neighbor & clears selectedDay
        vm.onToggleDayDetail("santiago_cl", 2)
        assertEquals(2, vm.uiState.first { it.selectedDayByCity["santiago_cl"] == 2 }.selectedDayByCity["santiago_cl"])

        vm.onDeleteCity("santiago_cl")
        val afterDelete = vm.uiState.first { it.cities.size == 2 && it.effectiveActiveCityId == "tokyo_jp" }
        assertEquals(DefaultCities.list.drop(1).map { it.id }, afterDelete.cities.map { it.id })
        assertNull(afterDelete.selectedDayByCity["santiago_cl"])

        collectJob.cancel()
    }

    @Test
    fun searchPipelineDebouncesClearsImmediatelyAndRetriesWithoutBreakingDebounce() = runTest {
        val searchFail = AtomicInteger(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.startsWith("/v1/search") -> {
                    if (searchFail.get() == 1) MockResponse().setResponseCode(500)
                    else MockResponse().setBody(geocodingJson)
                }
                request.path!!.startsWith("/v1/forecast") -> MockResponse().setBody(validForecastJson)
                request.path!!.startsWith("/v1/air-quality") -> MockResponse().setBody(validAqiJson)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val online = FakeOnlineProvider(true)
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tempFolder.root, "vm3.preferences_pb") }
        val prefs = UserPrefsStore(ds)
        val cache = WeatherCacheStore(File(tempFolder.root, "vmc3"))
        val repo = WeatherRepository(buildClient(), cache, prefs, online, WeatherClock { 1_000_000L })
        val vm = createVm(repo, prefs)
        val collectJob = backgroundScope.launch { vm.searchState.collect {} }

        // < 2 chars stays Idle immediately
        vm.onSearchQueryChanged("N")
        assertEquals(CitySearchState.Idle, vm.searchState.value)

        // >= 2 chars hits mock error after debounce
        vm.onSearchQueryChanged("New")
        val errState = vm.searchState.first { it is CitySearchState.Error }
        assertTrue(errState is CitySearchState.Error)

        // Retry with fixed server succeeds immediately
        searchFail.set(0)
        vm.onRetrySearch()
        val okState = vm.searchState.first { it is CitySearchState.Results } as CitySearchState.Results
        assertEquals(1, okState.candidates.size)
        assertEquals("New York", okState.candidates[0].name)

        // Clear search returns immediately to Idle
        vm.onClearSearch()
        assertEquals(CitySearchState.Idle, vm.searchState.first { it is CitySearchState.Idle })

        // Verify debounce is still active after retry: typing then immediately clearing (< 350ms) stays Idle
        vm.onSearchQueryChanged("New ")
        delay(50)
        vm.onClearSearch()
        assertEquals(CitySearchState.Idle, vm.searchState.value)

        // Verify onAddCity appends city, triggers callback, switches active city, and fetches
        var addedCallbackFired = false
        vm.onAddCity(okState.candidates[0]) { addedCallbackFired = true }
        val afterAdd = vm.uiState.first {
            it.effectiveActiveCityId == "geo_5128581" && it.cityPageStates["geo_5128581"] is CityPageState.Content
        }
        assertTrue(addedCallbackFired)
        assertEquals(4, afterAdd.cities.size)

        // Verify onPullRefresh clears pullRefreshingCityIds cleanly
        vm.onPullRefresh("geo_5128581")
        val settledPull = vm.uiState.first { "geo_5128581" !in it.pullRefreshingCityIds }
        assertTrue("geo_5128581" !in settledPull.pullRefreshingCityIds)

        collectJob.cancel()
    }
}
