package cl.nestorida.weather.data.cache

import cl.nestorida.weather.data.api.OpenMeteoClient
import cl.nestorida.weather.domain.CACHE_SCHEMA_VERSION
import cl.nestorida.weather.domain.CachedCityWeather
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class WeatherCacheStore(
    private val cacheDir: File,
    private val json: Json = OpenMeteoClient.defaultWeatherJson(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun sweepTempFiles() = withContext(ioDispatcher) {
        runCatching {
            cacheDir.mkdirs()
            cacheDir.listFiles { file -> file.isFile && file.name.endsWith(".tmp") }
                ?.forEach { it.delete() }
        }
        Unit
    }

    suspend fun read(cityId: String): CachedCityWeather? = withContext(ioDispatcher) {
        if (!isValidCityId(cityId)) return@withContext null
        val target = cacheFile(cityId)
        if (!target.exists()) return@withContext null

        val raw = try {
            target.readText(Charsets.UTF_8)
        } catch (_: IOException) {
            // Preserve valid offline cache on transient I/O errors
            return@withContext null
        }

        try {
            val decoded = json.decodeFromString<CachedCityWeather>(raw)
            if (decoded.schemaVersion != CACHE_SCHEMA_VERSION) {
                target.delete()
                return@withContext null
            }
            decoded
        } catch (_: SerializationException) {
            target.delete()
            null
        } catch (_: IllegalArgumentException) {
            target.delete()
            null
        }
    }

    suspend fun write(cityId: String, entry: CachedCityWeather) = withContext(ioDispatcher) {
        require(isValidCityId(cityId)) { "Invalid cityId for cache path: $cityId" }
        cacheDir.mkdirs()
        val target = cacheFile(cityId)
        val tmp = File.createTempFile("cache_${cityId}_", ".tmp", cacheDir)
        try {
            tmp.writeText(json.encodeToString(entry), Charsets.UTF_8)
            try {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (tmp.exists()) {
                tmp.delete()
            }
        }
    }

    suspend fun delete(cityId: String) = withContext(ioDispatcher) {
        if (!isValidCityId(cityId)) return@withContext
        runCatching {
            cacheFile(cityId).delete()
        }
        Unit
    }

    private fun cacheFile(cityId: String): File = File(cacheDir, "$cityId.json")

    companion object {
        private val CITY_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,64}$")

        fun isValidCityId(cityId: String): Boolean = CITY_ID_REGEX.matches(cityId)
    }
}
