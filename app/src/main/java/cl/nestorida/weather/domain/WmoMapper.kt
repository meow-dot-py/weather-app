package cl.nestorida.weather.domain

data class WmoPresentation(
    val label: String,
    val icon: WeatherIconType,
    val dailyLead: String,
    val isPrecipitationCode: Boolean,
)

object WmoMapper {
    fun map(code: Int?, isDay: Boolean?): WmoPresentation {
        val daytime = isDay ?: true
        return when (code) {
            0 -> WmoPresentation(
                label = "Clear",
                icon = if (daytime) WeatherIconType.SUN else WeatherIconType.MOON,
                dailyLead = "Clear skies expected today",
                isPrecipitationCode = false,
            )
            1 -> WmoPresentation(
                label = "Mostly Clear",
                icon = if (daytime) WeatherIconType.SUN else WeatherIconType.MOON,
                dailyLead = "Mostly clear today",
                isPrecipitationCode = false,
            )
            2 -> WmoPresentation(
                label = "Partly Cloudy",
                icon = if (daytime) WeatherIconType.PARTLY_CLOUDY_DAY else WeatherIconType.PARTLY_CLOUDY_NIGHT,
                dailyLead = "Partly cloudy today",
                isPrecipitationCode = false,
            )
            3 -> WmoPresentation(
                label = "Overcast",
                icon = WeatherIconType.CLOUD,
                dailyLead = "Overcast skies today",
                isPrecipitationCode = false,
            )
            45, 48 -> WmoPresentation(
                label = "Fog",
                icon = WeatherIconType.FOG,
                dailyLead = "Foggy conditions today",
                isPrecipitationCode = false,
            )
            51, 53, 55 -> WmoPresentation(
                label = "Drizzle",
                icon = WeatherIconType.DRIZZLE,
                dailyLead = "Light drizzle expected today",
                isPrecipitationCode = true,
            )
            56, 57 -> WmoPresentation(
                label = "Freezing Drizzle",
                icon = WeatherIconType.DRIZZLE,
                dailyLead = "Freezing drizzle expected today",
                isPrecipitationCode = true,
            )
            61 -> WmoPresentation(
                label = "Light Rain",
                icon = WeatherIconType.RAIN,
                dailyLead = "Light rain expected today",
                isPrecipitationCode = true,
            )
            63 -> WmoPresentation(
                label = "Rain",
                icon = WeatherIconType.RAIN,
                dailyLead = "Rain expected today",
                isPrecipitationCode = true,
            )
            65 -> WmoPresentation(
                label = "Heavy Rain",
                icon = WeatherIconType.RAIN,
                dailyLead = "Heavy rain expected today",
                isPrecipitationCode = true,
            )
            66, 67 -> WmoPresentation(
                label = "Freezing Rain",
                icon = WeatherIconType.RAIN,
                dailyLead = "Freezing rain expected today",
                isPrecipitationCode = true,
            )
            71, 73, 75, 77 -> WmoPresentation(
                label = "Snow",
                icon = WeatherIconType.SNOW,
                dailyLead = "Snow expected today",
                isPrecipitationCode = true,
            )
            80, 81, 82 -> WmoPresentation(
                label = "Showers",
                icon = if (daytime) WeatherIconType.SHOWERS_DAY else WeatherIconType.SHOWERS_NIGHT,
                dailyLead = "Passing showers expected today",
                isPrecipitationCode = true,
            )
            85, 86 -> WmoPresentation(
                label = "Snow Showers",
                icon = WeatherIconType.SNOW,
                dailyLead = "Snow showers expected today",
                isPrecipitationCode = true,
            )
            95, 96, 99 -> WmoPresentation(
                label = "Thunderstorm",
                icon = WeatherIconType.THUNDERSTORM,
                dailyLead = "Thunderstorms expected today",
                isPrecipitationCode = true,
            )
            else -> WmoPresentation(
                label = "Unavailable",
                icon = WeatherIconType.CLOUD,
                dailyLead = "Forecast for today",
                isPrecipitationCode = false,
            )
        }
    }

    fun buildTodaySummary(today: DailyPoint?, prefs: UserPrefs): String {
        if (today == null) return "Forecast summary unavailable."
        val presentation = map(today.weatherCode, isDay = true)
        val precipMm = today.precipitationSumMm?.coerceAtLeast(0.0)
        val leadSentence = when {
            precipMm != null && precipMm >= 0.05 && presentation.isPrecipitationCode -> {
                "${presentation.dailyLead} (${UnitConverter.formatPrecipitation(precipMm)})."
            }
            precipMm != null && precipMm >= 0.05 && !presentation.isPrecipitationCode -> {
                val phrase = if (precipMm < 2.5) "with light precipitation" else "with precipitation"
                "${presentation.dailyLead} $phrase (${UnitConverter.formatPrecipitation(precipMm)})."
            }
            else -> "${presentation.dailyLead}."
        }

        val tempMin = today.tempMinC
        val tempMax = today.tempMaxC
        val tempPart = if (tempMin != null && tempMax != null) {
            "Temperatures ${UnitConverter.formatTemp(tempMin, prefs.temperatureUnit)}–${UnitConverter.formatTemp(tempMax, prefs.temperatureUnit)}"
        } else {
            null
        }
        val gustPart = today.windGustsMaxKmh?.let {
            "gusts up to ${UnitConverter.formatGustShort(it, prefs.windUnit)}"
        }

        val detailSentence = when {
            tempPart != null && gustPart != null -> "$tempPart with $gustPart."
            tempPart != null -> "$tempPart."
            gustPart != null -> "Wind ${gustPart}."
            else -> null
        }

        return if (detailSentence != null) "$leadSentence $detailSentence" else leadSentence
    }
}
