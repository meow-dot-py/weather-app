package cl.nestorida.weather.data.api

import cl.nestorida.weather.domain.CanonicalWeatherPayload
import cl.nestorida.weather.domain.CurrentWeather
import cl.nestorida.weather.domain.DailyPoint
import cl.nestorida.weather.domain.GeocodingCandidate
import cl.nestorida.weather.domain.HourlyPoint
import cl.nestorida.weather.domain.WeatherException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OpenMeteoClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val json: Json = defaultWeatherJson(),
    private val forecastBaseUrl: HttpUrl = "https://api.open-meteo.com/v1/forecast".toHttpUrl(),
    private val airQualityBaseUrl: HttpUrl = "https://air-quality-api.open-meteo.com/v1/air-quality".toHttpUrl(),
    private val geocodingBaseUrl: HttpUrl = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl(),
) {
    suspend fun fetchForecast(latitude: Double, longitude: Double): ForecastResponseDto {
        val url = forecastBaseUrl.newBuilder()
            .addQueryParameter("latitude", latitude.toString())
            .addQueryParameter("longitude", longitude.toString())
            .addQueryParameter("timezone", "auto")
            .addQueryParameter("timeformat", "unixtime")
            .addQueryParameter("forecast_days", "6")
            .addQueryParameter("temperature_unit", "celsius")
            .addQueryParameter("wind_speed_unit", "kmh")
            .addQueryParameter("precipitation_unit", "mm")
            .addQueryParameter(
                "current",
                "temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,pressure_msl,wind_speed_10m,cloud_cover,dew_point_2m,visibility,is_day",
            )
            .addQueryParameter(
                "hourly",
                "temperature_2m,precipitation_probability,precipitation,weather_code,wind_gusts_10m,is_day",
            )
            .addQueryParameter(
                "daily",
                "weather_code,temperature_2m_max,temperature_2m_min,uv_index_max,precipitation_sum,wind_gusts_10m_max,sunrise,sunset",
            )
            .build()
        val body = executeGet(url)
        return decodeJson<ForecastResponseDto>(body)
    }

    suspend fun fetchAirQuality(latitude: Double, longitude: Double): AirQualityResponseDto {
        val url = airQualityBaseUrl.newBuilder()
            .addQueryParameter("latitude", latitude.toString())
            .addQueryParameter("longitude", longitude.toString())
            .addQueryParameter("timezone", "auto")
            .addQueryParameter("timeformat", "unixtime")
            .addQueryParameter("current", "us_aqi,european_aqi,uv_index")
            .build()
        val body = executeGet(url)
        return decodeJson<AirQualityResponseDto>(body)
    }

    suspend fun searchCities(query: String): List<GeocodingCandidate> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val url = geocodingBaseUrl.newBuilder()
            .addQueryParameter("name", trimmed)
            .addQueryParameter("count", "8")
            .addQueryParameter("language", "en")
            .addQueryParameter("format", "json")
            .build()
        val body = executeGet(url)
        val dto = decodeJson<GeocodingResponseDto>(body)
        return dto.results.distinctBy { it.id }.map { r ->
            GeocodingCandidate(
                geocodingId = r.id,
                name = r.name,
                region = r.admin1,
                country = r.country,
                latitude = r.latitude,
                longitude = r.longitude,
            )
        }
    }

    fun mapToCanonicalPayload(
        forecast: ForecastResponseDto,
        airQuality: AirQualityResponseDto?,
    ): CanonicalWeatherPayload {
        val currentDto = forecast.current
            ?: throw WeatherException.MalformedResponse("Missing current weather block")
        val currentTime = currentDto.time
            ?: throw WeatherException.MalformedResponse("Missing current.time")
        val currentTemp = currentDto.temperature2m
            ?: throw WeatherException.MalformedResponse("Missing current.temperature_2m")

        val hourlyDto = forecast.hourly
            ?: throw WeatherException.MalformedResponse("Missing hourly block")
        val seenHours = HashSet<Long>()
        val hourlyPoints = buildList {
            for (i in hourlyDto.time.indices) {
                val epoch = hourlyDto.time.getOrNull(i) ?: continue
                if (!seenHours.add(epoch)) continue
                add(
                    HourlyPoint(
                        epochSec = epoch,
                        temperatureC = hourlyDto.temperature2m.getOrNull(i),
                        precipitationProbabilityPct = hourlyDto.precipitationProbability.getOrNull(i),
                        precipitationMm = hourlyDto.precipitation.getOrNull(i),
                        weatherCode = hourlyDto.weatherCode.getOrNull(i),
                        windGustsKmh = hourlyDto.windGusts10m.getOrNull(i),
                        isDay = hourlyDto.isDay.getOrNull(i)?.let { it != 0 },
                    ),
                )
            }
        }
        if (hourlyPoints.isEmpty()) {
            throw WeatherException.MalformedResponse("Empty hourly forecast")
        }

        val dailyDto = forecast.daily
            ?: throw WeatherException.MalformedResponse("Missing daily block")
        val dailyPoints = buildList {
            for (i in dailyDto.time.indices) {
                val epoch = dailyDto.time.getOrNull(i) ?: continue
                add(
                    DailyPoint(
                        epochSec = epoch,
                        weatherCode = dailyDto.weatherCode.getOrNull(i),
                        tempMaxC = dailyDto.temperature2mMax.getOrNull(i),
                        tempMinC = dailyDto.temperature2mMin.getOrNull(i),
                        uvIndexMax = dailyDto.uvIndexMax.getOrNull(i),
                        precipitationSumMm = dailyDto.precipitationSum.getOrNull(i),
                        windGustsMaxKmh = dailyDto.windGusts10mMax.getOrNull(i),
                        sunriseEpochSec = dailyDto.sunrise.getOrNull(i),
                        sunsetEpochSec = dailyDto.sunset.getOrNull(i),
                    ),
                )
            }
        }
        val firstDay = dailyPoints.firstOrNull()
            ?: throw WeatherException.MalformedResponse("Empty daily forecast")
        if (firstDay.tempMinC == null || firstDay.tempMaxC == null) {
            throw WeatherException.MalformedResponse("Missing daily[0] min/max temperature")
        }

        val aqiCurrent = airQuality?.current
        return CanonicalWeatherPayload(
            timezone = forecast.timezone?.takeIf { it.isNotBlank() } ?: "UTC",
            utcOffsetSeconds = forecast.utcOffsetSeconds ?: 0,
            current = CurrentWeather(
                timeEpochSec = currentTime,
                temperatureC = currentTemp,
                apparentTemperatureC = currentDto.apparentTemperature,
                humidityPct = currentDto.relativeHumidity2m,
                precipitationMm = currentDto.precipitation,
                pressureMslHpa = currentDto.pressureMsl,
                windSpeedKmh = currentDto.windSpeed10m,
                cloudCoverPct = currentDto.cloudCover,
                dewPointC = currentDto.dewPoint2m,
                visibilityMeters = currentDto.visibility,
                weatherCode = currentDto.weatherCode,
                isDay = currentDto.isDay?.let { it != 0 },
                usAqi = aqiCurrent?.usAqi,
                europeanAqi = aqiCurrent?.europeanAqi,
                uvIndex = aqiCurrent?.uvIndex,
            ),
            hourly = hourlyPoints,
            daily = dailyPoints,
        )
    }

    private suspend fun executeGet(url: HttpUrl): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return try {
            httpClient.newCall(request).awaitBody()
        } catch (ce: CancellationException) {
            throw ce
        } catch (we: WeatherException) {
            throw we
        } catch (io: IOException) {
            throw WeatherException.Network(io.message ?: "Network request failed", io)
        }
    }

    private suspend fun Call.awaitBody(): String = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { res ->
                            val bodyStr = res.body?.string().orEmpty()
                            if (!res.isSuccessful) {
                                val apiReason = runCatching {
                                    json.decodeFromString<OpenMeteoErrorDto>(bodyStr).reason
                                }.getOrNull()?.takeIf { it.isNotBlank() }

                                val ex = if (res.code == 429) {
                                    WeatherException.RateLimited(apiReason ?: "Rate limited by Open-Meteo")
                                } else {
                                    WeatherException.Http(
                                        res.code,
                                        apiReason ?: "HTTP ${res.code} from Open-Meteo",
                                    )
                                }
                                if (cont.isActive) cont.resumeWithException(ex)
                                return
                            }
                            if (cont.isActive) cont.resume(bodyStr)
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resumeWithException(t)
                    }
                }
            },
        )
    }

    private inline fun <reified T> decodeJson(body: String): T {
        return try {
            json.decodeFromString<T>(body)
        } catch (e: SerializationException) {
            throw WeatherException.MalformedResponse("Failed to parse Open-Meteo response", e)
        } catch (e: IllegalArgumentException) {
            throw WeatherException.MalformedResponse("Invalid Open-Meteo payload", e)
        }
    }

    companion object {
        const val USER_AGENT = "WeatherAndroid/1.0 (personal-client)"

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()

        fun defaultWeatherJson(): Json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }
}
