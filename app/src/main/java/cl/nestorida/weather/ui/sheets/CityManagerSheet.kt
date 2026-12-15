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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.nestorida.weather.domain.CachedCityWeather
import cl.nestorida.weather.domain.GeocodingCandidate
import cl.nestorida.weather.domain.MAX_SAVED_CITIES
import cl.nestorida.weather.domain.SavedCity
import cl.nestorida.weather.domain.UnitConverter
import cl.nestorida.weather.domain.UserPrefs
import cl.nestorida.weather.domain.WmoMapper
import cl.nestorida.weather.domain.formatLocationCompact
import cl.nestorida.weather.domain.formatLocationSubtitle
import cl.nestorida.weather.domain.isCityAlreadySaved
import cl.nestorida.weather.ui.CitySearchState
import cl.nestorida.weather.ui.theme.TABULAR_NUMS
import cl.nestorida.weather.ui.theme.WeatherColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityManagerSheet(
    cities: List<SavedCity>,
    activeCityId: String,
    cachedByCityId: Map<String, CachedCityWeather>,
    prefs: UserPrefs,
    searchQuery: String,
    searchState: CitySearchState,
    onSearchQueryChange: (String) -> Unit,
    onRetrySearch: () -> Unit,
    onAddCity: (GeocodingCandidate) -> Unit,
    onSelectCity: (String) -> Unit,
    onMoveCity: (String, Int) -> Unit,
    onDeleteCity: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val atCap = cities.size >= MAX_SAVED_CITIES

    OledModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
        ) {
            // Pinned Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Saved locations",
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

            // Pinned Search Input
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(WeatherColors.OledBlack)
                    .border(1.dp, WeatherColors.SheetBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search city (min 2 chars)...",
                        color = WeatherColors.TextFaint,
                        fontSize = 13.sp,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = WeatherColors.TextPrimary,
                            fontSize = 13.sp,
                        ),
                        cursorBrush = SolidColor(WeatherColors.AccentPeach),
                        modifier = Modifier.weight(1f),
                    )
                    if (searchQuery.isNotEmpty()) {
                        Text(
                            text = "✕",
                            color = WeatherColors.TextSubtle,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable { onSearchQueryChange("") }
                                .padding(start = 8.dp),
                        )
                    }
                }
            }

            // Scrollable Search Results + Saved Cities
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 2.dp,
                    bottom = navBottom + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (searchState) {
                    CitySearchState.Idle -> Unit
                    CitySearchState.Loading -> {
                        item(key = "search_loading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    color = WeatherColors.AccentPeach,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Searching Open-Meteo...",
                                    color = WeatherColors.TextSubtle,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                    is CitySearchState.Error -> {
                        item(key = "search_error") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(WeatherColors.IndicatorBg)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = searchState.message,
                                    color = WeatherColors.DangerRed,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Retry",
                                    color = WeatherColors.AccentPeach,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable(onClick = onRetrySearch),
                                )
                            }
                        }
                    }
                    is CitySearchState.Results -> {
                        if (searchState.candidates.isEmpty()) {
                            item(key = "search_empty") {
                                Text(
                                    text = "No matching cities found",
                                    color = WeatherColors.TextSubtle,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = searchState.candidates,
                                key = { _, c -> "cand_${c.geocodingId}" },
                            ) { _, candidate ->
                                val alreadySaved = isCityAlreadySaved(cities, candidate)
                                val subtitle = formatLocationSubtitle(candidate.region, candidate.country)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(WeatherColors.IndicatorBg)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.name,
                                            color = WeatherColors.TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (subtitle.isNotEmpty()) {
                                            Text(
                                                text = subtitle,
                                                color = WeatherColors.TextSubtle,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    when {
                                        alreadySaved -> {
                                            Text(
                                                text = "Added",
                                                color = WeatherColors.TextSubtle,
                                                fontSize = 12.sp,
                                                fontFamily = FontFamily.Monospace,
                                            )
                                        }
                                        atCap -> {
                                            Text(
                                                text = "Max $MAX_SAVED_CITIES",
                                                color = WeatherColors.TextFaint,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        else -> {
                                            Text(
                                                text = "+ Add",
                                                color = WeatherColors.AccentPeach,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onAddCity(candidate) }
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "saved_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Active cities (tap to open)",
                            color = WeatherColors.TextSubtle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "${cities.size} / $MAX_SAVED_CITIES",
                            color = WeatherColors.TextSubtle,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }

                itemsIndexed(
                    items = cities,
                    key = { _, city -> "saved_${city.id}" },
                ) { idx, city ->
                    val isActive = city.id == activeCityId
                    val cached = cachedByCityId[city.id]
                    val subtitle = if (cached != null) {
                        val cond = WmoMapper.map(cached.payload.current.weatherCode, cached.payload.current.isDay).label
                        val d0 = cached.payload.daily.firstOrNull()
                        if (d0 != null) {
                            "$cond · ${UnitConverter.formatTemp(d0.tempMinC, prefs.temperatureUnit)}–${UnitConverter.formatTemp(d0.tempMaxC, prefs.temperatureUnit)}"
                        } else {
                            cond
                        }
                    } else {
                        formatLocationSubtitle(city.region, city.country).ifEmpty { "Not loaded yet" }
                    }
                    val tempText = if (cached != null) {
                        UnitConverter.formatTemp(cached.payload.current.temperatureC, prefs.temperatureUnit)
                    } else {
                        "--"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(WeatherColors.TileBg)
                            .border(
                                width = 1.dp,
                                color = if (isActive) WeatherColors.AccentPeach.copy(alpha = 0.6f) else WeatherColors.TileBorder,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectCity(city.id) },
                        ) {
                            Text(
                                text = formatLocationCompact(city),
                                color = WeatherColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                color = WeatherColors.TextSubtle,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = TABULAR_NUMS),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tempText,
                            color = WeatherColors.TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = TABULAR_NUMS),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Spacer(Modifier.width(8.dp))

                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                val canUp = idx > 0
                                val canDown = idx < cities.lastIndex
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .alpha(if (canUp) 1f else 0.25f)
                                        .clickable(enabled = canUp) { onMoveCity(city.id, -1) }
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(text = "▲", color = WeatherColors.TextSecondary, fontSize = 9.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .alpha(if (canDown) 1f else 0.25f)
                                        .clickable(enabled = canDown) { onMoveCity(city.id, +1) }
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(text = "▼", color = WeatherColors.TextSecondary, fontSize = 9.sp)
                                }
                            }

                            if (cities.size > 1) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .clickable { onDeleteCity(city.id) }
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = "✕",
                                        color = WeatherColors.TextMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
