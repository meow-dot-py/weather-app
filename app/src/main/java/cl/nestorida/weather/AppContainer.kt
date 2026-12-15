package cl.nestorida.weather

import android.content.Context
import cl.nestorida.weather.data.WeatherRepository
import cl.nestorida.weather.data.api.OpenMeteoClient
import cl.nestorida.weather.data.cache.WeatherCacheStore
import cl.nestorida.weather.data.network.ConnectivityMonitor
import cl.nestorida.weather.data.prefs.UserPrefsStore
import java.io.File

class AppContainer(applicationContext: Context) {
    private val json = OpenMeteoClient.defaultWeatherJson()
    private val apiClient = OpenMeteoClient(json = json)
    private val cacheStore = WeatherCacheStore(
        cacheDir = File(applicationContext.filesDir, "weather_cache"),
        json = json,
    )
    val userPrefsStore = UserPrefsStore(
        dataStore = UserPrefsStore.createDataStore(applicationContext),
        json = json,
    )
    private val connectivityMonitor = ConnectivityMonitor(applicationContext)

    val weatherRepository = WeatherRepository(
        apiClient = apiClient,
        cacheStore = cacheStore,
        userPrefsStore = userPrefsStore,
        onlineStatusProvider = connectivityMonitor,
    )
}
