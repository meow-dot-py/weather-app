package cl.nestorida.weather.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.nestorida.weather.domain.AqiStandard
import cl.nestorida.weather.domain.TemperatureUnit
import cl.nestorida.weather.domain.UserPrefs
import cl.nestorida.weather.domain.WindUnit
import cl.nestorida.weather.ui.theme.WeatherColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    prefs: UserPrefs,
    onSetTemperatureUnit: (TemperatureUnit) -> Unit,
    onSetWindUnit: (WindUnit) -> Unit,
    onSetAqiStandard: (AqiStandard) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
            Text(
                text = "Units & Preferences",
                color = WeatherColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Done",
                    color = WeatherColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        HorizontalDivider(color = WeatherColors.CardBorder)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = navBottom + 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SegmentedPrefRow(
                title = "Temperature",
                subtitle = "Instant local conversion",
                leftLabel = "°C",
                rightLabel = "°F",
                isLeftSelected = prefs.temperatureUnit == TemperatureUnit.CELSIUS,
                onSelectLeft = { onSetTemperatureUnit(TemperatureUnit.CELSIUS) },
                onSelectRight = { onSetTemperatureUnit(TemperatureUnit.FAHRENHEIT) },
            )
            SegmentedPrefRow(
                title = "Wind & visibility",
                subtitle = "Wind, gusts & visibility (km / mi)",
                leftLabel = "km/h",
                rightLabel = "mph",
                isLeftSelected = prefs.windUnit == WindUnit.KMH,
                onSelectLeft = { onSetWindUnit(WindUnit.KMH) },
                onSelectRight = { onSetWindUnit(WindUnit.MPH) },
            )
            SegmentedPrefRow(
                title = "AQI Standard",
                subtitle = "Open-Meteo Air Quality",
                leftLabel = "US",
                rightLabel = "EU",
                isLeftSelected = prefs.aqiStandard == AqiStandard.US,
                onSelectLeft = { onSetAqiStandard(AqiStandard.US) },
                onSelectRight = { onSetAqiStandard(AqiStandard.EU) },
            )
        }
    }
}

@Composable
private fun SegmentedPrefRow(
    title: String,
    subtitle: String,
    leftLabel: String,
    rightLabel: String,
    isLeftSelected: Boolean,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(WeatherColors.TileBg)
            .border(1.dp, WeatherColors.TileBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = WeatherColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = WeatherColors.TextSubtle,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(WeatherColors.IndicatorBg)
                .padding(3.dp),
        ) {
            SegmentButton(text = leftLabel, selected = isLeftSelected, onClick = onSelectLeft)
            SegmentButton(text = rightLabel, selected = !isLeftSelected, onClick = onSelectRight)
        }
    }
}

@Composable
private fun SegmentButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) WeatherColors.AccentPeach else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            color = if (selected) WeatherColors.AccentInk else WeatherColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
