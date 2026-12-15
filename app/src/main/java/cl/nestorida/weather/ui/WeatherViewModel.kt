package cl.nestorida.weather.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.nestorida.weather.data.WeatherRepository
import cl.nestorida.weather.data.prefs.UserPrefsStore
import cl.nestorida.weather.domain.AqiStandard
import cl.nestorida.weather.domain.CachedCityWeather
import cl.nestorida.weather.domain.GeocodingCandidate
import cl.nestorida.weather.domain.SavedCity
import cl.nestorida.weather.domain.StatusBadgeType
import cl.nestorida.weather.domain.TemperatureUnit
import cl.nestorida.weather.domain.UnitConverter
import cl.nestorida.weather.domain.UserPrefs
import cl.nestorida.weather.domain.WeatherException
import cl.nestorida.weather.domain.WindUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CityPageState {
    data class Content(
        val cached: CachedCityWeather,
        val statusBadge: StatusBadgeType,
        val freshnessSubtitle: String,
        val nowEpochSec: Long,
    ) : CityPageState

    data object Loading : CityPageState

    data class Error(val message: String) : CityPageState
}

sealed interface CitySearchState {
    data object Idle : CitySearchState
    data object Loading : CitySearchState
    data class Results(val candidates: List<GeocodingCandidate>) : CitySearchState
    data class Error(val message: String) : CitySearchState
}

data class WeatherUiState(
    val isInitialized: Boolean = false,
    val cities: List<SavedCity> = emptyList(),
    val effectiveActiveCityId: String = "",
    val cityPageStates: Map<String, CityPageState> = emptyMap(),
    val cachedByCityId: Map<String, CachedCityWeather> = emptyMap(),
    val refreshingCityIds: Set<String> = emptySet(),
    val pullRefreshingCityIds: Set<String> = emptySet(),
    val selectedDayByCity: Map<String, Int?> = emptyMap(),
    val prefs: UserPrefs = UserPrefs(),
    val isOnline: Boolean = true,
)

private data class SearchTrigger(
    val query: String,
    val nonce: Int,
    val isRetry: Boolean,
)

private data class RepoProjectionInputs(
    val cachedByCityId: Map<String, CachedCityWeather>,
    val lastErrorByCityId: Map<String, String>,
    val refreshingCityIds: Set<String>,
    val nowEpochMs: Long,
    val isOnline: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WeatherViewModel(
    private val repository: WeatherRepository,
    private val userPrefsStore: UserPrefsStore,
) : ViewModel() {

    private val _isInitialized = MutableStateFlow(false)
    private val _activeCityId = MutableStateFlow("")
    @Volatile
    private var lastKnownActiveIndex = 0
    @Volatile
    private var isForeground = true
    private val _pullRefreshingCityIds = MutableStateFlow<Set<String>>(emptySet())
    private val _selectedDayByCity = MutableStateFlow<Map<String, Int?>>(emptyMap())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchTrigger = MutableStateFlow(SearchTrigger(query = "", nonce = 0, isRetry = false))

    val searchState: StateFlow<CitySearchState> = _searchTrigger
        .distinctUntilChanged { old, new ->
            old.query.trim() == new.query.trim() && old.nonce == new.nonce
        }
        .flatMapLatest { trigger ->
            val trimmed = trigger.query.trim()
            if (trimmed.length < 2) {
                flowOf<CitySearchState>(CitySearchState.Idle)
            } else {
                flow<CitySearchState> {
                    if (!trigger.isRetry) {
                        delay(350L)
                    }
                    emit(CitySearchState.Loading)
                    try {
                        val candidates = repository.searchCities(trimmed)
                        emit(CitySearchState.Results(candidates))
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (we: WeatherException) {
                        val msg = when (we) {
                            is WeatherException.Network -> "Offline or unable to reach Open-Meteo"
                            is WeatherException.RateLimited -> "Search rate-limited — try again shortly"
                            else -> "City search failed"
                        }
                        emit(CitySearchState.Error(msg))
                    } catch (_: Exception) {
                        emit(CitySearchState.Error("City search failed"))
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), CitySearchState.Idle)

    private val repoInputsFlow = combine(
        repository.cachedByCityId,
        repository.lastErrorByCityId,
        repository.refreshingCityIds,
        repository.nowEpochMs,
        repository.isOnline,
    ) { cached, errors, refreshing, nowMs, online ->
        RepoProjectionInputs(cached, errors, refreshing, nowMs, online)
    }

    private val uiControlFlow = combine(
        _isInitialized,
        _activeCityId,
        _pullRefreshingCityIds,
        _selectedDayByCity,
    ) { initialized, activeId, pullRefreshing, selectedDays ->
        UiControlSnapshot(initialized, activeId, pullRefreshing, selectedDays)
    }

    val uiState: StateFlow<WeatherUiState> = combine(
        userPrefsStore.savedCitiesFlow,
        userPrefsStore.userPrefsFlow,
        repoInputsFlow,
        uiControlFlow,
    ) { cities, prefs, repo, ctrl ->
        if (!ctrl.isInitialized || cities.isEmpty()) {
            WeatherUiState(isInitialized = false, prefs = prefs, isOnline = repo.isOnline)
        } else {
            val foundIdx = cities.indexOfFirst { it.id == ctrl.activeCityId }
            val effectiveCityId = if (foundIdx >= 0) {
                lastKnownActiveIndex = foundIdx
                ctrl.activeCityId
            } else {
                cities[lastKnownActiveIndex.coerceIn(0, cities.lastIndex)].id
            }

            val pageStates = LinkedHashMap<String, CityPageState>(cities.size)
            for (city in cities) {
                val cached = repo.cachedByCityId[city.id]
                val lastError = repo.lastErrorByCityId[city.id]
                val isRefreshing = city.id in repo.refreshingCityIds

                pageStates[city.id] = when {
                    cached != null -> CityPageState.Content(
                        cached = cached,
                        statusBadge = UnitConverter.computeStatusBadge(
                            isOnline = repo.isOnline,
                            lastRefreshError = lastError,
                            nowEpochMs = repo.nowEpochMs,
                            fetchedAtEpochMs = cached.fetchedAtEpochMs,
                        ),
                        freshnessSubtitle = UnitConverter.formatFreshnessSubtitle(
                            isOnline = repo.isOnline,
                            lastRefreshError = lastError,
                            nowEpochMs = repo.nowEpochMs,
                            fetchedAtEpochMs = cached.fetchedAtEpochMs,
                        ),
                        nowEpochSec = repo.nowEpochMs / 1000L,
                    )
                    isRefreshing -> CityPageState.Loading
                    !repo.isOnline -> CityPageState.Error("You're offline — connect to load weather")
                    lastError != null -> CityPageState.Error(lastError)
                    // Unvisited adjacent pager page mid-swipe or pre-trigger frame
                    else -> CityPageState.Loading
                }
            }

            WeatherUiState(
                isInitialized = true,
                cities = cities,
                effectiveActiveCityId = effectiveCityId,
                cityPageStates = pageStates,
                cachedByCityId = repo.cachedByCityId,
                refreshingCityIds = repo.refreshingCityIds,
                pullRefreshingCityIds = ctrl.pullRefreshingCityIds,
                selectedDayByCity = ctrl.selectedDayByCity.filterKeys { id -> pageStates.containsKey(id) },
                prefs = prefs,
                isOnline = repo.isOnline,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), WeatherUiState())

    init {
        viewModelScope.launch {
            val initialCities = userPrefsStore.savedCitiesFlow.first()
            repository.initializeIfNeeded(initialCities)
            val firstCity = initialCities.first()
            _activeCityId.value = firstCity.id
            lastKnownActiveIndex = 0
            // Trigger initial refresh alongside flipping isInitialized to avoid 1-frame error flash
            if (repository.needsAutoRefresh(firstCity.id)) {
                launch { repository.refreshCity(firstCity, explicit = false) }
            }
            _isInitialized.value = true
        }

        // Offline -> Online reconnect auto-recovery (foreground-only to avoid Doze socket errors)
        viewModelScope.launch {
            var wasOnline = repository.isOnline.value
            repository.isOnline.collect { online ->
                if (!wasOnline && online && isForeground) {
                    refreshActiveCityIfNeeded()
                }
                wasOnline = online
            }
        }
    }

    fun setForeground(foreground: Boolean) {
        isForeground = foreground
    }

    fun tickClock() {
        repository.tickClock()
    }

    fun onResume() {
        repository.tickClock()
        refreshActiveCityIfNeeded()
    }

    fun refreshActiveCityIfNeeded() {
        if (!_isInitialized.value) return
        val activeId = uiState.value.effectiveActiveCityId.ifEmpty { _activeCityId.value }
        if (activeId.isEmpty() || !repository.needsAutoRefresh(activeId)) return
        viewModelScope.launch {
            val city = uiState.value.cities.firstOrNull { it.id == activeId }
                ?: userPrefsStore.getSavedCity(activeId)
                ?: return@launch
            repository.refreshCity(city, explicit = false)
        }
    }

    fun selectActiveCity(
        cityId: String,
        forceExplicit: Boolean = false,
        cityOverride: SavedCity? = null,
    ) {
        _activeCityId.value = cityId
        if (!_isInitialized.value) return
        if (forceExplicit || repository.needsAutoRefresh(cityId)) {
            viewModelScope.launch {
                val city = cityOverride
                    ?: uiState.value.cities.firstOrNull { it.id == cityId }
                    ?: userPrefsStore.getSavedCity(cityId)
                    ?: return@launch
                repository.refreshCity(city, explicit = forceExplicit)
            }
        }
    }

    fun onManualRefresh() {
        if (!_isInitialized.value) return
        val activeId = uiState.value.effectiveActiveCityId
        val city = uiState.value.cities.firstOrNull { it.id == activeId } ?: return
        viewModelScope.launch {
            repository.refreshCity(city, explicit = true)
        }
    }

    fun onRetry(cityId: String) {
        if (!_isInitialized.value) return
        val city = uiState.value.cities.firstOrNull { it.id == cityId } ?: return
        viewModelScope.launch {
            repository.refreshCity(city, explicit = true)
        }
    }

    fun onPullRefresh(cityId: String) {
        if (!_isInitialized.value) return
        if (cityId in _pullRefreshingCityIds.value) return
        val city = uiState.value.cities.firstOrNull { it.id == cityId } ?: return

        _pullRefreshingCityIds.update { it + cityId }
        viewModelScope.launch {
            val startNanos = System.nanoTime()
            try {
                repository.refreshCity(city, explicit = true)
            } finally {
                try {
                    val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
                    val remaining = 250L - elapsedMs
                    if (remaining > 0L) delay(remaining)
                } finally {
                    _pullRefreshingCityIds.update { it - cityId }
                }
            }
        }
    }

    fun onToggleDayDetail(cityId: String, dayIndex: Int) {
        _selectedDayByCity.update { map ->
            val next = if (map[cityId] == dayIndex) null else dayIndex
            map + (cityId to next)
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        _searchTrigger.update { prev ->
            SearchTrigger(query = query, nonce = prev.nonce, isRetry = false)
        }
    }

    fun onRetrySearch() {
        _searchTrigger.update { prev ->
            SearchTrigger(query = _searchQuery.value, nonce = prev.nonce + 1, isRetry = true)
        }
    }

    fun onClearSearch() {
        _searchQuery.value = ""
        _searchTrigger.update { prev ->
            SearchTrigger(query = "", nonce = prev.nonce, isRetry = false)
        }
    }

    fun onAddCity(candidate: GeocodingCandidate, onAdded: () -> Unit) {
        viewModelScope.launch {
            val savedCity = candidate.toSavedCity()
            val added = userPrefsStore.addCity(savedCity)
            if (added) {
                onClearSearch()
                onAdded()
                selectActiveCity(savedCity.id, forceExplicit = true, cityOverride = savedCity)
            }
        }
    }

    fun onDeleteCity(cityId: String) {
        viewModelScope.launch {
            val wasActive = (uiState.value.effectiveActiveCityId == cityId || _activeCityId.value == cityId)
            val result = repository.deleteCity(cityId)
            if (result.removed) {
                _selectedDayByCity.update { it - cityId }
                _pullRefreshingCityIds.update { it - cityId }
                val liveCities = userPrefsStore.savedCitiesFlow.first()
                if (liveCities.isNotEmpty() &&
                    (wasActive || _activeCityId.value == cityId || liveCities.none { it.id == _activeCityId.value })
                ) {
                    val nextIdx = result.removedIndex.coerceIn(0, liveCities.lastIndex)
                    val nextCity = liveCities[nextIdx]
                    selectActiveCity(nextCity.id, forceExplicit = false, cityOverride = nextCity)
                }
            }
        }
    }

    fun onMoveCity(cityId: String, delta: Int) {
        viewModelScope.launch {
            userPrefsStore.moveCity(cityId, delta)
        }
    }

    fun onSetTemperatureUnit(unit: TemperatureUnit) {
        viewModelScope.launch { userPrefsStore.setTemperatureUnit(unit) }
    }

    fun onSetWindUnit(unit: WindUnit) {
        viewModelScope.launch { userPrefsStore.setWindUnit(unit) }
    }

    fun onSetAqiStandard(standard: AqiStandard) {
        viewModelScope.launch { userPrefsStore.setAqiStandard(standard) }
    }

    private data class UiControlSnapshot(
        val isInitialized: Boolean,
        val activeCityId: String,
        val pullRefreshingCityIds: Set<String>,
        val selectedDayByCity: Map<String, Int?>,
    )

    class Factory(
        private val repository: WeatherRepository,
        private val userPrefsStore: UserPrefsStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WeatherViewModel(repository, userPrefsStore) as T
        }
    }
}
