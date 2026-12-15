package cl.nestorida.weather.data.cache

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import cl.nestorida.weather.data.prefs.UserPrefsStore
import cl.nestorida.weather.domain.AqiStandard
import cl.nestorida.weather.domain.CACHE_SCHEMA_VERSION
import cl.nestorida.weather.domain.CachedCityWeather
import cl.nestorida.weather.domain.CanonicalWeatherPayload
import cl.nestorida.weather.domain.CurrentWeather
import cl.nestorida.weather.domain.DailyPoint
import cl.nestorida.weather.domain.DefaultCities
import cl.nestorida.weather.domain.HourlyPoint
import cl.nestorida.weather.domain.MAX_SAVED_CITIES
import cl.nestorida.weather.domain.SavedCity
import cl.nestorida.weather.domain.TemperatureUnit
import cl.nestorida.weather.domain.WindUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WeatherCacheAndPrefsStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleEntry(fetchedAt: Long = 100_000L): CachedCityWeather = CachedCityWeather(
        schemaVersion = CACHE_SCHEMA_VERSION,
        fetchedAtEpochMs = fetchedAt,
        payload = CanonicalWeatherPayload(
            timezone = "America/Santiago",
            utcOffsetSeconds = -10_800,
            current = CurrentWeather(timeEpochSec = 1_797_352_200L, temperatureC = 13.0),
            hourly = listOf(HourlyPoint(epochSec = 1_797_350_400L, temperatureC = 13.0)),
            daily = listOf(DailyPoint(epochSec = 1_797_303_600L, tempMinC = 13.0, tempMaxC = 22.0)),
        ),
    )

    @Test
    fun cacheStoreAtomicWriteReadSweepAndCorruptDeletion() = runTest {
        val dir = File(tempFolder.root, "weather_cache")
        val store = WeatherCacheStore(dir)

        // Write and read back
        store.write("santiago_cl", sampleEntry(12345L))
        val read = store.read("santiago_cl")
        assertNotNull(read)
        assertEquals(12345L, read!!.fetchedAtEpochMs)

        // Sweep removes .tmp but preserves .json
        val staleTmp = File(dir, "cache_orphan.tmp").apply { writeText("partial") }
        store.sweepTempFiles()
        assertFalse(staleTmp.exists())
        assertTrue(File(dir, "santiago_cl.json").exists())

        // Empty {} fails decoding (schemaVersion has no default) and deletes file
        File(dir, "empty_city.json").writeText("{}")
        assertNull(store.read("empty_city"))
        assertFalse(File(dir, "empty_city.json").exists())

        // Schema version mismatch deletes file
        File(dir, "old_schema.json").writeText(
            """{"schemaVersion":99,"fetchedAtEpochMs":1,"payload":{"timezone":"UTC","utcOffsetSeconds":0,"current":{"timeEpochSec":1,"temperatureC":1.0},"hourly":[],"daily":[]}}""",
        )
        assertNull(store.read("old_schema"))
        assertFalse(File(dir, "old_schema.json").exists())

        // Malformed JSON syntax deletes file
        File(dir, "broken_json.json").writeText("{broken")
        assertNull(store.read("broken_json"))
        assertFalse(File(dir, "broken_json.json").exists())

        // Invalid cityId safely ignored
        assertNull(store.read("../escape"))
    }

    @Test
    fun userPrefsStoreInvariantsDefaultsDeduplicationCapAndMove() = runTest {
        val dsFile = File(tempFolder.root, "test_prefs.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { dsFile }
        val prefsStore = UserPrefsStore(dataStore)

        // Default cities and units on fresh store
        assertEquals(DefaultCities.list, prefsStore.savedCitiesFlow.first())
        val defaultPrefs = prefsStore.userPrefsFlow.first()
        assertEquals(TemperatureUnit.CELSIUS, defaultPrefs.temperatureUnit)
        assertEquals(WindUnit.KMH, defaultPrefs.windUnit)
        assertEquals(AqiStandard.US, defaultPrefs.aqiStandard)

        // Corrupt enum strings fall back cleanly
        dataStore.edit {
            it[UserPrefsStore.KEY_TEMP_UNIT] = "KELVIN"
            it[UserPrefsStore.KEY_SAVED_CITIES_JSON] = """{"schemaVersion":1,"cities":[]}"""
        }
        assertEquals(TemperatureUnit.CELSIUS, prefsStore.userPrefsFlow.first().temperatureUnit)
        assertEquals(DefaultCities.list, prefsStore.savedCitiesFlow.first())

        // Deduplication rejects matching GeoNames ID
        val dupSantiago = SavedCity("geo_3871336", 3871336L, "Santiago", "Santiago Metropolitan", "Chile", -33.45694, -70.64827)
        assertFalse(prefsStore.addCity(dupSantiago))

        // Add up to cap (12)
        for (i in 4..15) {
            val city = SavedCity("geo_$i", i.toLong(), "City $i", null, "Chile", i * 1.0, i * 1.0)
            val added = prefsStore.addCity(city)
            assertEquals(i <= MAX_SAVED_CITIES, added)
        }
        assertEquals(MAX_SAVED_CITIES, prefsStore.savedCitiesFlow.first().size)

        // Move by ID
        assertTrue(prefsStore.moveCity("tokyo_jp", -1))
        assertEquals("tokyo_jp", prefsStore.savedCitiesFlow.first().first().id)

        // Remove down to 1, then block removing last city and missing ID
        val allIds = prefsStore.savedCitiesFlow.first().map { it.id }
        for (id in allIds.drop(1)) {
            assertTrue(prefsStore.removeCity(id).removed)
        }
        val lastId = allIds.first()
        assertFalse(prefsStore.removeCity(lastId).removed)
        assertFalse(prefsStore.removeCity("nonexistent").removed)
        assertEquals(1, prefsStore.savedCitiesFlow.first().size)
    }
}
