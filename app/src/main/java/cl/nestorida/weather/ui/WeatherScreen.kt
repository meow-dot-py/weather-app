package cl.nestorida.weather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import cl.nestorida.weather.domain.UnitConverter
import cl.nestorida.weather.domain.formatLocationCompact
import cl.nestorida.weather.ui.components.CurrentConditionsCard
import cl.nestorida.weather.ui.components.DailyForecastCard
import cl.nestorida.weather.ui.components.ErrorCityContent
import cl.nestorida.weather.ui.components.FloatingPageIndicator
import cl.nestorida.weather.ui.components.HeroSection
import cl.nestorida.weather.ui.components.HourlyForecastCard
import cl.nestorida.weather.ui.components.LoadingSkeletonContent
import cl.nestorida.weather.ui.components.WeatherTodayBanner
import cl.nestorida.weather.ui.components.WeatherTopBar
import cl.nestorida.weather.ui.sheets.CityManagerSheet
import cl.nestorida.weather.ui.sheets.ExtendedDetailsSheet
import cl.nestorida.weather.ui.sheets.SettingsSheet
import cl.nestorida.weather.ui.theme.WeatherColors
import kotlinx.coroutines.delay

@Stable
private class CityScrollStateHolder {
    private val states = HashMap<String, LazyListState>()

    fun getOrCreate(cityId: String): LazyListState {
        return states.getOrPut(cityId) { LazyListState() }
    }

    fun prune(validIds: Set<String>) {
        states.keys.retainAll(validIds)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(viewModel: WeatherViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.tickClock()
                delay(60_000L)
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.setForeground(true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.setForeground(false)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onResume()
    }

    if (!uiState.isInitialized || uiState.cities.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(WeatherColors.OledBlack),
        )
        return
    }

    var showExtendedDetails by remember { mutableStateOf(false) }
    var showCityManager by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    val scrollHolder = remember { CityScrollStateHolder() }
    LaunchedEffect(uiState.cities) {
        scrollHolder.prune(uiState.cities.mapTo(HashSet()) { it.id })
    }

    val activeCity = uiState.cities.firstOrNull { it.id == uiState.effectiveActiveCityId }
        ?: uiState.cities.first()

    // Resolve active LazyListState outside derivedStateOf so Compose always tracks its snapshot reads from frame 1
    val activeListState = scrollHolder.getOrCreate(activeCity.id)
    val thresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    val showStickyTitle by remember(activeListState, thresholdPx) {
        derivedStateOf {
            activeListState.firstVisibleItemIndex > 0 ||
                activeListState.firstVisibleItemScrollOffset > thresholdPx
        }
    }

    val initialPage = remember(uiState.cities) {
        uiState.cities.indexOfFirst { it.id == uiState.effectiveActiveCityId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { uiState.cities.size },
    )

    // State -> Pager one-way sync
    LaunchedEffect(uiState.cities, uiState.effectiveActiveCityId) {
        val targetIdx = uiState.cities.indexOfFirst { it.id == uiState.effectiveActiveCityId }
        if (targetIdx >= 0 && pagerState.currentPage != targetIdx) {
            pagerState.scrollToPage(targetIdx)
        }
    }

    // User Swipe -> State (strictly gesture-end true -> false + change guard)
    val latestCities by rememberUpdatedState(uiState.cities)
    val latestActiveId by rememberUpdatedState(uiState.effectiveActiveCityId)
    LaunchedEffect(pagerState) {
        var wasScrolling = false
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            if (wasScrolling && !scrolling) {
                val swiped = latestCities.getOrNull(pagerState.settledPage)
                if (swiped != null && swiped.id != latestActiveId) {
                    viewModel.selectActiveCity(swiped.id)
                }
            }
            wasScrolling = scrolling
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WeatherColors.OledBlack),
    ) {
        WeatherTopBar(
            compactCityTitle = formatLocationCompact(activeCity),
            showStickyTitle = showStickyTitle,
            isRefreshing = activeCity.id in uiState.refreshingCityIds,
            onOpenCities = { showCityManager = true },
            onOpenSettings = { showSettings = true },
            onRefresh = { viewModel.onManualRefresh() },
        )

        Box(modifier = Modifier.weight(1f)) {
            HorizontalPager(
                state = pagerState,
                key = { idx -> uiState.cities.getOrNull(idx)?.id ?: "missing-$idx" },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val city = uiState.cities.getOrNull(page) ?: return@HorizontalPager
                val pageState = uiState.cityPageStates[city.id] ?: CityPageState.Loading
                val listState = scrollHolder.getOrCreate(city.id)
                val isPullRefreshing = city.id in uiState.pullRefreshingCityIds
                val pullState = rememberPullToRefreshState()

                PullToRefreshBox(
                    isRefreshing = isPullRefreshing,
                    onRefresh = { viewModel.onPullRefresh(city.id) },
                    state = pullState,
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = isPullRefreshing,
                            containerColor = WeatherColors.IndicatorBg,
                            color = WeatherColors.AccentPeach,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = navBottom + 64.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (pageState) {
                            CityPageState.Loading -> {
                                item(key = "loading_${city.id}") {
                                    LoadingSkeletonContent(
                                        city = city,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            is CityPageState.Error -> {
                                item(key = "error_${city.id}") {
                                    ErrorCityContent(
                                        city = city,
                                        message = pageState.message,
                                        onRetry = { viewModel.onRetry(city.id) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            is CityPageState.Content -> {
                                val payload = pageState.cached.payload
                                val cityZoneId = UnitConverter.resolveCityZoneId(
                                    payload.timezone,
                                    payload.utcOffsetSeconds,
                                )
                                val hourly24 = UnitConverter.sliceNext24Hours(
                                    hourly = payload.hourly,
                                    nowEpochSec = pageState.nowEpochSec,
                                    currentTimeEpochSec = payload.current.timeEpochSec,
                                    cityZoneId = cityZoneId,
                                )

                                item(key = "hero") {
                                    HeroSection(
                                        city = city,
                                        payload = payload,
                                        prefs = uiState.prefs,
                                    )
                                }
                                item(key = "conditions") {
                                    CurrentConditionsCard(
                                        payload = payload,
                                        prefs = uiState.prefs,
                                        statusBadge = pageState.statusBadge,
                                    )
                                }
                                item(key = "today") {
                                    WeatherTodayBanner(
                                        today = payload.daily.firstOrNull(),
                                        prefs = uiState.prefs,
                                    )
                                }
                                item(key = "hourly") {
                                    HourlyForecastCard(
                                        hourly24 = hourly24,
                                        cityZoneId = cityZoneId,
                                        freshnessSubtitle = pageState.freshnessSubtitle,
                                        prefs = uiState.prefs,
                                        onOpenExtendedDetails = { showExtendedDetails = true },
                                    )
                                }
                                item(key = "daily") {
                                    DailyForecastCard(
                                        daily = payload.daily,
                                        utcOffsetSeconds = payload.utcOffsetSeconds,
                                        selectedDayIndex = uiState.selectedDayByCity[city.id],
                                        prefs = uiState.prefs,
                                        onSelectDay = { dayIdx -> viewModel.onToggleDayDetail(city.id, dayIdx) },
                                    )
                                }
                                item(key = "footer") {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Open-Meteo · Local Cache · 0 Trackers",
                                        color = WeatherColors.TextFaint,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FloatingPageIndicator(
                cities = uiState.cities,
                activeCityId = activeCity.id,
                onSelectCity = { cityId -> viewModel.selectActiveCity(cityId) },
                onOpenCities = { showCityManager = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
            )
        }
    }

    if (showExtendedDetails) {
        val activePage = uiState.cityPageStates[activeCity.id]
        if (activePage is CityPageState.Content) {
            val payload = activePage.cached.payload
            val cityZoneId = UnitConverter.resolveCityZoneId(payload.timezone, payload.utcOffsetSeconds)
            val hourly24 = UnitConverter.sliceNext24Hours(
                hourly = payload.hourly,
                nowEpochSec = activePage.nowEpochSec,
                currentTimeEpochSec = payload.current.timeEpochSec,
                cityZoneId = cityZoneId,
            )
            ExtendedDetailsSheet(
                city = activeCity,
                payload = payload,
                hourly24 = hourly24,
                cityZoneId = cityZoneId,
                prefs = uiState.prefs,
                onDismiss = { showExtendedDetails = false },
            )
        } else {
            LaunchedEffect(Unit) {
                showExtendedDetails = false
            }
        }
    }

    if (showCityManager) {
        CityManagerSheet(
            cities = uiState.cities,
            activeCityId = activeCity.id,
            cachedByCityId = uiState.cachedByCityId,
            prefs = uiState.prefs,
            searchQuery = searchQuery,
            searchState = searchState,
            onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
            onRetrySearch = { viewModel.onRetrySearch() },
            onAddCity = { candidate ->
                viewModel.onAddCity(candidate) {
                    showCityManager = false
                }
            },
            onSelectCity = { cityId ->
                showCityManager = false
                viewModel.onClearSearch()
                viewModel.selectActiveCity(cityId)
            },
            onMoveCity = { cityId, delta -> viewModel.onMoveCity(cityId, delta) },
            onDeleteCity = { cityId -> viewModel.onDeleteCity(cityId) },
            onDismiss = {
                viewModel.onClearSearch()
                showCityManager = false
            },
        )
    }

    if (showSettings) {
        SettingsSheet(
            prefs = uiState.prefs,
            onSetTemperatureUnit = { viewModel.onSetTemperatureUnit(it) },
            onSetWindUnit = { viewModel.onSetWindUnit(it) },
            onSetAqiStandard = { viewModel.onSetAqiStandard(it) },
            onDismiss = { showSettings = false },
        )
    }
}
