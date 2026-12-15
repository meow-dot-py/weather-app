package cl.nestorida.weather.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object WeatherColors {
    val OledBlack = Color(0xFF000000)
    val CardBg = Color(0xFF0C0D10)
    val TileBg = Color(0xFF050608)
    val BannerBg = Color(0xFF080A0F)
    val SheetBg = Color(0xFF0B0C0F)
    val IndicatorBg = Color(0xFF14161A)
    val PillBg = Color(0xFF0D0E11)
    val SkeletonShimmer = Color(0xFF161920)

    val CardBorder = Color.White.copy(alpha = 0.08f)
    val TileBorder = Color.White.copy(alpha = 0.06f)
    val SheetBorder = Color.White.copy(alpha = 0.12f)
    val HairlineDivider = Color.White.copy(alpha = 0.12f)

    val AccentPeach = Color(0xFFF5B084)
    val AccentInk = Color(0xFF120E0B)
    val RainBlue = Color(0xFF7FB6EA)

    val TextPrimary = Color(0xFFF5F6F8)
    val TextSecondary = Color(0xFFD3D8E1)
    val TextMuted = Color(0xFF9EA6B5)
    val TextSubtle = Color(0xFF7D8594)
    val TextFaint = Color(0xFF5A6170)

    val DangerRed = Color(0xFFEF6C57)
}

const val TABULAR_NUMS = "tnum"

private val WeatherDarkColorScheme = darkColorScheme(
    primary = WeatherColors.AccentPeach,
    onPrimary = WeatherColors.AccentInk,
    background = WeatherColors.OledBlack,
    onBackground = WeatherColors.TextPrimary,
    surface = WeatherColors.CardBg,
    onSurface = WeatherColors.TextPrimary,
    surfaceVariant = WeatherColors.TileBg,
    onSurfaceVariant = WeatherColors.TextMuted,
    outline = WeatherColors.CardBorder,
    error = WeatherColors.DangerRed,
)

private val WeatherTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 62.sp,
        lineHeight = 64.sp,
        letterSpacing = (-2).sp,
        fontFeatureSettings = TABULAR_NUMS,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.sp,
    ),
)

@Composable
fun WeatherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WeatherDarkColorScheme,
        typography = WeatherTypography,
        content = content,
    )
}
