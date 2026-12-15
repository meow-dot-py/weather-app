package cl.nestorida.weather.data

import cl.nestorida.weather.data.api.OpenMeteoClient
import cl.nestorida.weather.data.cache.WeatherCacheStore
import cl.nestorida.weather.data.network.OnlineStatusProvider
import cl.nestorida.weather.data.prefs.UserPrefsStore
import cl.nestorida.weather.domain.CACHE_SCHEMA_VERSION
import cl.nestorida.weather.domain.CachedCityWeather
import cl.nestorida.weather.domain.GeocodingCandidate
import cl.nestorida.weather.domain.RemoveCityResult
import cl.nestorida.weather.domain.SavedCity
import cl.nestorida.weather.domain.UnitConverter
import cl.nestorida.weather.domain.WeatherException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

fun interface WeatherClock {
    fun nowEpochMs(): Long
}

sealed interface RefreshResult {
    data class Success(val cached: CachedCityWeather) : RefreshResult
    data class Failure(val message: String) : RefreshResult
    data object SkippedOffline : RefreshResult
    data object AbortedDeleted : RefreshResult
}

class WeatherRepository(
    private val apiClient: OpenMeteoClient,
    private val cacheStore: WeatherCacheStore,
    private val userPrefsStore: UserPrefsStore,
    private val onlineStatusProvider: OnlineStatusProvider,
    private val clock: WeatherClock = WeatherClock { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val repositoryScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val initMutex = Mutex()
    private var initialized = false

    private val inFlightMutex = Mutex()
    private val inFlightRefreshes = HashMap<String, Deferred<RefreshResult>>()

    private val cityLocks = ConcurrentHashMap<String, Mutex>()

    private val _cachedByCityId = MutableStateFlow<Map<String, CachedCityWeather>>(emptyMap())
    val cachedByCityId: StateFlow<Map<String, CachedCityWeather>> = _cachedByCityId.asStateFlow()

    private val _lastErrorByCityId = MutableStateFlow<Map<String, String>>(emptyMap())
    val lastErrorByCityId: StateFlow<Map<String, String>> = _lastErrorByCityId.asStateFlow()

    private val _refreshingCityIds = MutableStateFlow<Set<String>>(emptySet())
    val refreshingCityIds: StateFlow<Set<String>> = _refreshingCityIds.asStateFlow()

    private val _nowEpochMs = MutableStateFlow(clock.nowEpochMs())
    val nowEpochMs: StateFlow<Long> = _nowEpochMs.asStateFlow()

    val isOnline: StateFlow<Boolean> = onlineStatusProvider.isOnline

    fun tickClock() {
        _nowEpochMs.value = clock.nowEpochMs()
    }

    suspend fun initializeIfNeeded(cities: List<SavedCity>) {
        initMutex.withLock {
            if (initialized) return
            cacheStore.sweepTempFiles()
            val loaded = LinkedHashMap<String, CachedCityWeather>()
            for (city in cities) {
                val entry = cacheStore.read(city.id)
                if (entry != null) {
                    loaded[city.id] = entry
                }
            }
            if (loaded.isNotEmpty()) {
                _cachedByCityId.update { existing ->
                    // Never clobber fresher in-memory entries
                    loaded + existing
                }
            }
            initialized = true
        }
    }

    fun needsAutoRefresh(cityId: String): Boolean {
        if (!onlineStatusProvider.isOnline.value) return false
        val cached = _cachedByCityId.value[cityId] ?: return true
        if (_lastErrorByCityId.value[cityId] != null) return true
        return UnitConverter.isStale(clock.nowEpochMs(), cached.fetchedAtEpochMs)
    }

    suspend fun refreshCity(city: SavedCity, explicit: Boolean): RefreshResult {
        if (!explicit && !onlineStatusProvider.isOnline.value) {
            return RefreshResult.SkippedOffline
        }

        var newlyCreated = false
        val deferred: Deferred<RefreshResult> = inFlightMutex.withLock {
            val existing = inFlightRefreshes[city.id]
            if (existing != null) {
                existing
            } else {
                newlyCreated = true
                lateinit var created: Deferred<RefreshResult>
                created = repositoryScope.async(start = CoroutineStart.LAZY) {
                    try {
                        executeFetchAndCommit(city)
                    } finally {
                        withContext(NonCancellable) {
                            inFlightMutex.withLock {
                                if (inFlightRefreshes[city.id] === created) {
                                    inFlightRefreshes.remove(city.id)
                                    _refreshingCityIds.value = inFlightRefreshes.keys.toSet()
                                }
                            }
                        }
                    }
                }
                inFlightRefreshes[city.id] = created
                _refreshingCityIds.value = inFlightRefreshes.keys.toSet()
                created
            }
        }

        if (newlyCreated) {
            // Non-suspending start ensures finally cleanup always runs even if caller 1 cancels pre-await
            deferred.start()
        }
        return deferred.await()
    }

    suspend fun deleteCity(cityId: String): RemoveCityResult {
        return cityLockFor(cityId).withLock {
            val result = userPrefsStore.removeCity(cityId)
            if (!result.removed) return@withLock result

            inFlightMutex.withLock {
                inFlightRefreshes.remove(cityId)?.cancel()
                _refreshingCityIds.value = inFlightRefreshes.keys.toSet()
            }
            cacheStore.delete(cityId)
            _cachedByCityId.update { it - cityId }
            _lastErrorByCityId.update { it - cityId }
            result
        }
    }

    suspend fun searchCities(query: String): List<GeocodingCandidate> {
        return apiClient.searchCities(query)
    }

    private suspend fun executeFetchAndCommit(city: SavedCity): RefreshResult {
        val fetchOutcome = try {
            val payload = supervisorScope {
                val forecastDeferred = async {
                    apiClient.fetchForecast(city.latitude, city.longitude)
                }
                val airQualityDeferred = async {
                    try {
                        apiClient.fetchAirQuality(city.latitude, city.longitude)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        null
                    }
                }
                val forecast = forecastDeferred.await()
                val airQuality = airQualityDeferred.await()
                apiClient.mapToCanonicalPayload(forecast, airQuality)
            }
            Result.success(payload)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }

        return cityLockFor(city.id).withLock {
            currentCoroutineContext().ensureActive()
            if (!userPrefsStore.isCitySaved(city.id)) {
                return@withLock RefreshResult.AbortedDeleted
            }

            fetchOutcome.fold(
                onSuccess = { payload ->
                    val fetchedAt = clock.nowEpochMs()
                    val entry = CachedCityWeather(
                        schemaVersion = CACHE_SCHEMA_VERSION,
                        fetchedAtEpochMs = fetchedAt,
                        payload = payload,
                    )
                    try {
                        cacheStore.write(city.id, entry)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        // Best-effort disk write; keep in-memory cache updated
                    }
                    _cachedByCityId.update { it + (city.id to entry) }
                    _lastErrorByCityId.update { it - city.id }
                    _nowEpochMs.value = fetchedAt
                    RefreshResult.Success(entry)
                },
                onFailure = { error ->
                    val msg = friendlyErrorMessage(error)
                    _lastErrorByCityId.update { it + (city.id to msg) }
                    RefreshResult.Failure(msg)
                },
            )
        }
    }

    private fun friendlyErrorMessage(error: Throwable): String {
        return when (error) {
            is WeatherException.RateLimited -> "Open-Meteo rate limit reached — try again shortly"
            is WeatherException.MalformedResponse -> "Unexpected weather data from Open-Meteo"
            is WeatherException.Http -> "Weather service error (HTTP ${error.statusCode})"
            is WeatherException.Network -> {
                if (!onlineStatusProvider.isOnline.value) {
                    "You're offline — connect to load weather"
                } else {
                    "Unable to reach Open-Meteo"
                }
            }
            else -> "Unable to load weather"
        }
    }

    private fun cityLockFor(cityId: String): Mutex {
        return cityLocks.computeIfAbsent(cityId) { Mutex() }
    }
}
