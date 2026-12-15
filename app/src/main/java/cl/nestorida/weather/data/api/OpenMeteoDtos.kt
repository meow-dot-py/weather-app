package cl.nestorida.weather.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OpenMeteoErrorDto(
    val error: Boolean = false,
    val reason: String? = null,
)

@Serializable
data class ForecastResponseDto(
    val timezone: String? = null,
    @SerialName("utc_offset_seconds")
    val utcOffsetSeconds: Int? = null,
    val current: CurrentForecastDto? = null,
    val hourly: HourlyForecastDto? = null,
    val daily: DailyForecastDto? = null,
)

@Serializable
data class CurrentForecastDto(
    val time: Long? = null,
    @SerialName("temperature_2m")
    val temperature2m: Double? = null,
    @SerialName("apparent_temperature")
    val apparentTemperature: Double? = null,
    @SerialName("relative_humidity_2m")
    val relativeHumidity2m: Double? = null,
    val precipitation: Double? = null,
    @SerialName("weather_code")
    val weatherCode: Int? = null,
    @SerialName("pressure_msl")
    val pressureMsl: Double? = null,
    @SerialName("wind_speed_10m")
    val windSpeed10m: Double? = null,
    @SerialName("cloud_cover")
    val cloudCover: Double? = null,
    @SerialName("dew_point_2m")
    val dewPoint2m: Double? = null,
    val visibility: Double? = null,
    @SerialName("is_day")
    val isDay: Int? = null,
)

@Serializable
data class HourlyForecastDto(
    val time: List<Long?> = emptyList(),
    @SerialName("temperature_2m")
    val temperature2m: List<Double?> = emptyList(),
    @SerialName("precipitation_probability")
    val precipitationProbability: List<Double?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    @SerialName("weather_code")
    val weatherCode: List<Int?> = emptyList(),
    @SerialName("wind_gusts_10m")
    val windGusts10m: List<Double?> = emptyList(),
    @SerialName("is_day")
    val isDay: List<Int?> = emptyList(),
)

@Serializable
data class DailyForecastDto(
    val time: List<Long?> = emptyList(),
    @SerialName("weather_code")
    val weatherCode: List<Int?> = emptyList(),
    @SerialName("temperature_2m_max")
    val temperature2mMax: List<Double?> = emptyList(),
    @SerialName("temperature_2m_min")
    val temperature2mMin: List<Double?> = emptyList(),
    @SerialName("uv_index_max")
    val uvIndexMax: List<Double?> = emptyList(),
    @SerialName("precipitation_sum")
    val precipitationSum: List<Double?> = emptyList(),
    @SerialName("wind_gusts_10m_max")
    val windGusts10mMax: List<Double?> = emptyList(),
    val sunrise: List<Long?> = emptyList(),
    val sunset: List<Long?> = emptyList(),
)

@Serializable
data class AirQualityResponseDto(
    val current: CurrentAirQualityDto? = null,
)

@Serializable
data class CurrentAirQualityDto(
    @SerialName("us_aqi")
    val usAqi: Double? = null,
    @SerialName("european_aqi")
    val europeanAqi: Double? = null,
    @SerialName("uv_index")
    val uvIndex: Double? = null,
)

@Serializable
data class GeocodingResponseDto(
    val results: List<GeocodingResultDto> = emptyList(),
)

@Serializable
data class GeocodingResultDto(
    val id: Long,
    val name: String,
    val admin1: String? = null,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double,
)
