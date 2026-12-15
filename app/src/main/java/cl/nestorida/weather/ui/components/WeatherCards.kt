package cl.nestorida.weather.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.nestorida.weather.domain.CanonicalWeatherPayload
import cl.nestorida.weather.domain.DailyPoint
import cl.nestorida.weather.domain.HourlyPoint
import cl.nestorida.weather.domain.SavedCity
import cl.nestorida.weather.domain.StatusBadgeType
import cl.nestorida.weather.domain.UnitConverter
import cl.nestorida.weather.domain.UserPrefs
import cl.nestorida.weather.domain.WmoMapper
import cl.nestorida.weather.domain.formatLocationEyebrow
import cl.nestorida.weather.ui.theme.TABULAR_NUMS
import cl.nestorida.weather.ui.theme.WeatherColors
import java.time.ZoneId

@Composable
fun WeatherTopBar(
    compactCityTitle: String,
    showStickyTitle: Boolean,
    isRefreshing: Boolean,
    onOpenCities: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
) {
    val titleAlpha by animateFloatAsState(
        targetValue = if (showStickyTitle) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "stickyTitleAlpha",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(WeatherColors.OledBlack)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = compactCityTitle,
                color = WeatherColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .alpha(titleAlpha),
            )
            IconButton(onClick = onOpenCities) {
                PinPlusIcon(tint = WeatherColors.TextPrimary)
            }
            IconButton(onClick = onOpenSettings) {
                SettingsGearIcon(tint = WeatherColors.TextPrimary)
            }
            IconButton(onClick = onRefresh) {
                SpinningRefreshIcon(
                    isRefreshing = isRefreshing,
                    tint = WeatherColors.TextPrimary,
                )
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = if (showStickyTitle) WeatherColors.CardBorder else Color.Transparent,
        )
    }
}

@Composable
private fun SpinningRefreshIcon(
    isRefreshing: Boolean,
    tint: Color,
) {
    if (!isRefreshing) {
        RefreshIcon(tint = tint)
    } else {
        val spinTransition = rememberInfiniteTransition(label = "refreshSpin")
        val spinAngle by spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "refreshAngle",
        )
        RefreshIcon(
            tint = tint,
            modifier = Modifier.graphicsLayer { rotationZ = spinAngle },
        )
    }
}

@Composable
fun HeroSection(
    city: SavedCity,
    payload: CanonicalWeatherPayload,
    prefs: UserPrefs,
) {
    val eyebrow = remember(city) { formatLocationEyebrow(city) }
    val wmo = remember(payload.current.weatherCode, payload.current.isDay) {
        WmoMapper.map(payload.current.weatherCode, payload.current.isDay)
    }
    val today = payload.daily.firstOrNull()
    val minMaxText = if (today != null) {
        "${UnitConverter.formatTemp(today.tempMinC, prefs.temperatureUnit)}–${UnitConverter.formatTemp(today.tempMaxC, prefs.temperatureUnit)}"
    } else {
        "--"
    }
    val feelsText = UnitConverter.formatTemp(payload.current.apparentTemperatureC, prefs.temperatureUnit)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        if (eyebrow.isNotEmpty()) {
            Text(
                text = eyebrow,
                color = WeatherColors.TextSubtle,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
        }
        Text(
            text = city.name,
            color = WeatherColors.TextPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 33.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = UnitConverter.formatTemp(payload.current.temperatureC, prefs.temperatureUnit),
                color = WeatherColors.TextPrimary,
                fontSize = 62.sp,
                lineHeight = 64.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2).sp,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(16.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(48.dp)
                    .background(WeatherColors.HairlineDivider),
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherConditionIcon(type = wmo.icon, size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = wmo.label,
                        color = WeatherColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$minMaxText · Feels like $feelsText",
                    color = WeatherColors.TextMuted,
                    fontSize = 13.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun CurrentConditionsCard(
    payload: CanonicalWeatherPayload,
    prefs: UserPrefs,
    statusBadge: StatusBadgeType,
) {
    val current = payload.current
    val aqi = UnitConverter.classifyAqi(current.usAqi, current.europeanAqi, prefs.aqiStandard)
    val uv = UnitConverter.classifyUv(current.uvIndex, current.isDay)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(WeatherColors.CardBg)
            .border(1.dp, WeatherColors.CardBorder, RoundedCornerShape(22.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "CURRENT CONDITIONS",
                color = WeatherColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = statusBadge.label,
                    color = Color(statusBadge.colorHex),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                title = "AQI",
                value = aqi.label,
                valueColor = Color(aqi.colorHex),
                icon = { AqiLeafIcon(tint = WeatherColors.TextSecondary) },
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                title = "UV Index",
                value = uv.label,
                valueColor = Color(uv.colorHex),
                icon = { UvBadgeIcon() },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                title = "Precipitation",
                value = UnitConverter.formatPrecipitation(current.precipitationMm),
                valueColor = WeatherColors.TextSecondary,
                icon = { PrecipDropIcon(tint = WeatherColors.TextSecondary) },
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                title = "Humidity",
                value = UnitConverter.formatPercent(current.humidityPct),
                valueColor = WeatherColors.TextSecondary,
                icon = { HumidityIcon(tint = WeatherColors.TextSecondary) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                title = "Wind",
                value = UnitConverter.formatWind(current.windSpeedKmh, prefs.windUnit),
                valueColor = WeatherColors.TextSecondary,
                icon = { WindIcon(tint = WeatherColors.TextSecondary) },
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                title = "Pressure",
                value = UnitConverter.formatPressure(current.pressureMslHpa),
                valueColor = WeatherColors.TextSecondary,
                icon = { PressureGaugeIcon(tint = WeatherColors.TextSecondary) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    valueColor: Color,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(WeatherColors.TileBg)
            .border(1.dp, WeatherColors.TileBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = WeatherColors.TextSubtle,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                color = valueColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 16.sp,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun WeatherTodayBanner(
    today: DailyPoint?,
    prefs: UserPrefs,
) {
    val summary = remember(today, prefs) { WmoMapper.buildTodaySummary(today, prefs) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WeatherColors.BannerBg)
            .border(1.dp, WeatherColors.CardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = "WEATHER TODAY",
            color = WeatherColors.TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = summary,
            color = WeatherColors.TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
        )
    }
}

@Composable
fun HourlyForecastCard(
    hourly24: List<HourlyPoint>,
    cityZoneId: ZoneId,
    freshnessSubtitle: String,
    prefs: UserPrefs,
    onOpenExtendedDetails: () -> Unit,
) {
    // Consume leftover horizontal overscroll/fling so scrolling Hourly never accidentally swipes HorizontalPager
    val horizontalIsolation = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = Offset(x = available.x, y = 0f)

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                return Velocity(x = available.x, y = 0f)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(WeatherColors.CardBg)
            .border(1.dp, WeatherColors.CardBorder, RoundedCornerShape(22.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "HOURLY FORECAST",
                color = WeatherColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = freshnessSubtitle,
                color = WeatherColors.TextSubtle,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(12.dp))

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(horizontalIsolation),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            items(items = hourly24, key = { it.epochSec }) { hour ->
                val icon = WmoMapper.map(hour.weatherCode, hour.isDay).icon
                Column(
                    modifier = Modifier.widthIn(min = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = UnitConverter.formatHourLabel(hour.epochSec, cityZoneId),
                        color = WeatherColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(8.dp))
                    WeatherConditionIcon(type = icon, size = 22.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = UnitConverter.formatTemp(hour.temperatureC, prefs.temperatureUnit),
                        color = WeatherColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = UnitConverter.formatPercent(hour.precipitationProbabilityPct),
                        color = WeatherColors.TextSubtle,
                        fontSize = 11.sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onOpenExtendedDetails,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = WeatherColors.AccentPeach,
                contentColor = WeatherColors.AccentInk,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        ) {
            Text(
                text = "More weather details",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyForecastCard(
    daily: List<DailyPoint>,
    utcOffsetSeconds: Int,
    selectedDayIndex: Int?,
    prefs: UserPrefs,
    onSelectDay: (Int) -> Unit,
) {
    val days = remember(daily) { daily.take(6) }
    val selectedDay = selectedDayIndex?.let { days.getOrNull(it) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(WeatherColors.CardBg)
            .border(1.dp, WeatherColors.CardBorder, RoundedCornerShape(22.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "6-DAY FORECAST",
                color = WeatherColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            Text(
                text = "Tap day",
                color = WeatherColors.TextSubtle,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            days.forEachIndexed { idx, day ->
                val isSelected = selectedDayIndex == idx
                val icon = WmoMapper.map(day.weatherCode, isDay = true).icon
                val weekday = UnitConverter.formatDailyWeekday(day.epochSec, utcOffsetSeconds)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    1.dp,
                                    WeatherColors.AccentPeach.copy(alpha = 0.6f),
                                    RoundedCornerShape(12.dp),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelectDay(idx) }
                        .padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = weekday,
                        color = WeatherColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(8.dp))
                    WeatherConditionIcon(type = icon, size = 22.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = UnitConverter.formatTemp(day.tempMaxC, prefs.temperatureUnit),
                        color = WeatherColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = UnitConverter.formatTemp(day.tempMinC, prefs.temperatureUnit),
                        color = WeatherColors.TextSubtle,
                        fontSize = 12.sp,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = selectedDay != null,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
        ) {
            if (selectedDay != null) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = WeatherColors.CardBorder)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val dayLabel = UnitConverter.formatDailyWeekday(selectedDay.epochSec, utcOffsetSeconds)
                        Text(
                            text = dayLabel,
                            color = WeatherColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = "Rain ${UnitConverter.formatPrecipitation(selectedDay.precipitationSumMm)}",
                            color = WeatherColors.TextMuted,
                            fontSize = 12.sp,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = "Gusts ${UnitConverter.formatGustShort(selectedDay.windGustsMaxKmh, prefs.windUnit)}",
                            color = WeatherColors.TextMuted,
                            fontSize = 12.sp,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = "UV ${UnitConverter.formatUvMax(selectedDay.uvIndexMax)}",
                            color = WeatherColors.TextMuted,
                            fontSize = 12.sp,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TABULAR_NUMS),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CityHeaderOnly(city: SavedCity) {
    val eyebrow = remember(city) { formatLocationEyebrow(city) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        if (eyebrow.isNotEmpty()) {
            Text(
                text = eyebrow,
                color = WeatherColors.TextSubtle,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
        }
        Text(
            text = city.name,
            color = WeatherColors.TextPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 33.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LoadingSkeletonContent(city: SavedCity, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CityHeaderOnly(city)
        Box(
            modifier = Modifier
                .width(160.dp)
                .height(58.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(WeatherColors.SkeletonShimmer),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(WeatherColors.CardBg)
                .border(1.dp, WeatherColors.CardBorder, RoundedCornerShape(22.dp)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(WeatherColors.BannerBg)
                .border(1.dp, WeatherColors.CardBorder, RoundedCornerShape(18.dp)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(WeatherColors.CardBg)
                .border(1.dp, WeatherColors.CardBorder, RoundedCornerShape(22.dp)),
        )
    }
}

@Composable
fun ErrorCityContent(
    city: SavedCity,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    ) {
        CityHeaderOnly(city)
        Spacer(Modifier.height(32.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(WeatherColors.CardBg)
                .border(1.dp, WeatherColors.CardBorder, RoundedCornerShape(22.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                color = WeatherColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = WeatherColors.AccentPeach,
                    contentColor = WeatherColors.AccentInk,
                ),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "Retry",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun FloatingPageIndicator(
    cities: List<SavedCity>,
    activeCityId: String,
    onSelectCity: (String) -> Unit,
    onOpenCities: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (cities.size <= 1) return
    val activeIdx = cities.indexOfFirst { it.id == activeCityId }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(WeatherColors.PillBg.copy(alpha = 0.94f))
            .border(1.dp, WeatherColors.SheetBorder, CircleShape)
            .then(
                if (cities.size > 6) Modifier.clickable(onClick = onOpenCities) else Modifier,
            )
            .padding(horizontal = if (cities.size <= 6) 8.dp else 12.dp, vertical = if (cities.size <= 6) 2.dp else 7.dp),
    ) {
        if (cities.size <= 6) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                cities.forEach { city ->
                    val active = city.id == activeCityId
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectCity(city.id) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 20.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (active) Color.White else Color.White.copy(alpha = 0.30f)),
                        )
                    }
                }
            }
        } else {
            Text(
                text = "${activeIdx + 1} / ${cities.size}",
                color = WeatherColors.TextPrimary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
