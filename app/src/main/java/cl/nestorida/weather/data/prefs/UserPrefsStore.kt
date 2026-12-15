package cl.nestorida.weather.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import cl.nestorida.weather.data.api.OpenMeteoClient
import cl.nestorida.weather.domain.AqiStandard
import cl.nestorida.weather.domain.DefaultCities
import cl.nestorida.weather.domain.MAX_SAVED_CITIES
import cl.nestorida.weather.domain.PREFS_CITIES_SCHEMA_VERSION
import cl.nestorida.weather.domain.RemoveCityResult
import cl.nestorida.weather.domain.SavedCitiesEnvelope
import cl.nestorida.weather.domain.SavedCity
import cl.nestorida.weather.domain.TemperatureUnit
import cl.nestorida.weather.domain.UserPrefs
import cl.nestorida.weather.domain.WindUnit
import cl.nestorida.weather.domain.isCityAlreadySaved
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

class UserPrefsStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = OpenMeteoClient.defaultWeatherJson(),
) {
    private val safePrefsFlow: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val savedCitiesFlow: Flow<List<SavedCity>> = safePrefsFlow
        .map { prefs -> parseOrDefaultCities(prefs) }
        .distinctUntilChanged()

    val userPrefsFlow: Flow<UserPrefs> = safePrefsFlow
        .map { prefs -> parseUserPrefs(prefs) }
        .distinctUntilChanged()

    suspend fun isCitySaved(cityId: String): Boolean {
        return parseOrDefaultCities(safePrefsFlow.first()).any { it.id == cityId }
    }

    suspend fun getSavedCity(cityId: String): SavedCity? {
        return parseOrDefaultCities(safePrefsFlow.first()).firstOrNull { it.id == cityId }
    }

    suspend fun addCity(city: SavedCity): Boolean {
        var added = false
        try {
            dataStore.edit { prefs ->
                val current = parseOrDefaultCities(prefs)
                if (current.size < MAX_SAVED_CITIES && !isCityAlreadySaved(current, city)) {
                    val updated = current + city
                    prefs[KEY_SAVED_CITIES_JSON] = encodeCities(updated)
                    added = true
                }
            }
        } catch (_: IOException) {
            return false
        }
        return added
    }

    suspend fun removeCity(cityId: String): RemoveCityResult {
        var result = RemoveCityResult(
            removed = false,
            removedIndex = -1,
            remainingCities = DefaultCities.list,
        )
        try {
            dataStore.edit { prefs ->
                val current = parseOrDefaultCities(prefs)
                val idx = current.indexOfFirst { it.id == cityId }
                if (current.size <= 1 || idx < 0) {
                    result = RemoveCityResult(
                        removed = false,
                        removedIndex = idx,
                        remainingCities = current,
                    )
                } else {
                    val updated = current.toMutableList().apply { removeAt(idx) }.toList()
                    prefs[KEY_SAVED_CITIES_JSON] = encodeCities(updated)
                    result = RemoveCityResult(
                        removed = true,
                        removedIndex = idx,
                        remainingCities = updated,
                    )
                }
            }
        } catch (_: IOException) {
            return RemoveCityResult(
                removed = false,
                removedIndex = -1,
                remainingCities = parseOrDefaultCities(safePrefsFlow.first()),
            )
        }
        return result
    }

    suspend fun moveCity(cityId: String, delta: Int): Boolean {
        if (delta == 0) return false
        var moved = false
        try {
            dataStore.edit { prefs ->
                val current = parseOrDefaultCities(prefs)
                val idx = current.indexOfFirst { it.id == cityId }
                val targetIdx = idx + delta
                if (idx >= 0 && targetIdx in current.indices) {
                    val mutable = current.toMutableList()
                    val item = mutable.removeAt(idx)
                    mutable.add(targetIdx, item)
                    prefs[KEY_SAVED_CITIES_JSON] = encodeCities(mutable)
                    moved = true
                }
            }
        } catch (_: IOException) {
            return false
        }
        return moved
    }

    suspend fun setTemperatureUnit(unit: TemperatureUnit) {
        try {
            dataStore.edit { prefs -> prefs[KEY_TEMP_UNIT] = unit.name }
        } catch (_: IOException) {
            // Best-effort preference write
        }
    }

    suspend fun setWindUnit(unit: WindUnit) {
        try {
            dataStore.edit { prefs -> prefs[KEY_WIND_UNIT] = unit.name }
        } catch (_: IOException) {
            // Best-effort preference write
        }
    }

    suspend fun setAqiStandard(standard: AqiStandard) {
        try {
            dataStore.edit { prefs -> prefs[KEY_AQI_STANDARD] = standard.name }
        } catch (_: IOException) {
            // Best-effort preference write
        }
    }

    private fun parseOrDefaultCities(prefs: Preferences): List<SavedCity> {
        val raw = prefs[KEY_SAVED_CITIES_JSON] ?: return DefaultCities.list
        return runCatching {
            val envelope = json.decodeFromString<SavedCitiesEnvelope>(raw)
            if (envelope.schemaVersion != PREFS_CITIES_SCHEMA_VERSION || envelope.cities.isEmpty()) {
                DefaultCities.list
            } else {
                envelope.cities.take(MAX_SAVED_CITIES)
            }
        }.getOrElse { DefaultCities.list }
    }

    private fun parseUserPrefs(prefs: Preferences): UserPrefs {
        val tempUnit = prefs[KEY_TEMP_UNIT]?.let { raw ->
            TemperatureUnit.entries.firstOrNull { it.name == raw }
        } ?: TemperatureUnit.CELSIUS

        val windUnit = prefs[KEY_WIND_UNIT]?.let { raw ->
            WindUnit.entries.firstOrNull { it.name == raw }
        } ?: WindUnit.KMH

        val aqiStandard = prefs[KEY_AQI_STANDARD]?.let { raw ->
            AqiStandard.entries.firstOrNull { it.name == raw }
        } ?: AqiStandard.US

        return UserPrefs(
            temperatureUnit = tempUnit,
            windUnit = windUnit,
            aqiStandard = aqiStandard,
        )
    }

    private fun encodeCities(cities: List<SavedCity>): String {
        return json.encodeToString(
            SavedCitiesEnvelope(
                schemaVersion = PREFS_CITIES_SCHEMA_VERSION,
                cities = cities,
            ),
        )
    }

    companion object {
        val KEY_SAVED_CITIES_JSON = stringPreferencesKey("saved_cities_json")
        val KEY_TEMP_UNIT = stringPreferencesKey("temp_unit")
        val KEY_WIND_UNIT = stringPreferencesKey("wind_unit")
        val KEY_AQI_STANDARD = stringPreferencesKey("aqi_standard")

        fun createDataStore(context: Context): DataStore<Preferences> {
            return PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { context.applicationContext.preferencesDataStoreFile("weather_prefs") },
            )
        }
    }
}
