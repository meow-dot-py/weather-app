package cl.nestorida.weather.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.nestorida.weather.domain.CanonicalWeatherPayload
import cl.nestorida.weather.domain.HourlyPoint
import cl.nestorida.weather.domain.SavedCity
import cl.nestorida.weather.domain.UnitConverter
import cl.nestorida.weather.domain.UserPrefs
import cl.nestorida.weather.domain.WmoMapper
import cl.nestorida.weather.domain.formatLocationCompact
import cl.nestorida.weather.ui.components.WeatherConditionIcon
import cl.nestorida.weather.ui.theme.TABULAR_NUMS
import cl.nestorida.weather.ui.theme.WeatherColors
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtendedDetailsSheet(
    city: SavedCity,
    payload: CanonicalWeatherPayload,
    hourly24: List<HourlyPoint>,
    cityZoneId: ZoneId,
    prefs: UserPrefs,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val today = payload.daily.firstOrNull()
    val sunriseSunset = remember(today, cityZoneId) {
        UnitConverter.formatSunriseSunset(today?.sunriseEpochSec, today?.sunsetEpochSec, cityZoneId)
    }

    OledModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Extended details",
                    color = WeatherColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${formatLocationCompact(city)} · Next 24h & Atmosphere",
                    color = WeatherColors.TextSubtle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Close",
                    color = WeatherColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        HorizontalDivider(color = WeatherColors.CardBorder)

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = navBottom + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "atmosphere_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AtmoTile(
                            label = "Sunrise / Sunset",
                            value = sunriseSunset,
                            modifier = Modifier.weight(1f),
                        )
                        AtmoTile(
                            label = "Dew Point",
                            value = UnitConverter.formatTemp(payload.current.dewPointC, prefs.temperatureUnit),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AtmoTile(
                            label = "Cloud Cover",
                            value = UnitConverter.formatPercent(payload.current.cloudCoverPct),
                            modifier = Modifier.weight(1f),
                        )
                        AtmoTile(
                            label = "Visibility",
                            value = UnitConverter.formatVisibility(payload.current.visibilityMeters, prefs.windUnit),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item(key = "hourly_header") {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "HOURLY RAIN & WIND GUSTS",
                    color = WeatherColors.TextSubtle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }

            items(items = hourly24, key = { it.epochSec }) { hour ->
                val icon = WmoMapper.map(hour.weatherCode, hour.isDay).icon
                val rainText = "${UnitConverter.formatPrecipitation(hour.precipitationMm)} · ${UnitConverter.formatPercent(hour.precipitationProbabilityPct)}"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(WeatherColors.TileBg)
                        .border(1.dp, WeatherColors.TileBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = UnitConverter.formatHourLabel(hour.epochSec, cityZoneId),
                        color = WeatherColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(min = 48.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    WeatherConditionIcon(type = icon, size = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = UnitConverter.formatTemp(hour.temperatureC, prefs.temperatureUnit),
                        color = WeatherColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(min = 44.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = rainText,
                        color = WeatherColors.RainBlue,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = UnitConverter.formatGustShort(hour.windGustsKmh, prefs.windUnit),
                        color = WeatherColors.TextMuted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.End,
                        style = TextStyle(fontFeatureSettings = TABULAR_NUMS),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun AtmoTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(WeatherColors.TileBg)
            .border(1.dp, WeatherColors.TileBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = WeatherColors.TextSubtle,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = WeatherColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = TABULAR_NUMS),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
