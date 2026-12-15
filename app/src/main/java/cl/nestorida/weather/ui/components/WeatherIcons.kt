package cl.nestorida.weather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.nestorida.weather.domain.WeatherIconType

private val SunOrange = Color(0xFFF29E4C)
private val CloudGray = Color(0xFF9299A6)
private val RainCyan = Color(0xFF5BB5F0)
private val SnowWhite = Color(0xFFDCE6F4)
private val BoltYellow = Color(0xFFF5C84C)

@Composable
fun WeatherConditionIcon(
    type: WeatherIconType,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        when (type) {
            WeatherIconType.SUN -> {
                drawCircle(color = SunOrange, radius = w * 0.30f, center = Offset(w * 0.5f, h * 0.5f))
            }
            WeatherIconType.MOON -> {
                drawCrescentMoon(Offset(w * 0.50f, h * 0.50f), w * 0.33f)
            }
            WeatherIconType.PARTLY_CLOUDY_DAY -> {
                drawCircle(color = SunOrange, radius = w * 0.21f, center = Offset(w * 0.64f, h * 0.37f))
                drawCloudShape(yOffset = h * 0.14f, scale = 0.88f)
            }
            WeatherIconType.PARTLY_CLOUDY_NIGHT -> {
                drawCrescentMoon(Offset(w * 0.65f, h * 0.35f), w * 0.20f)
                drawCloudShape(yOffset = h * 0.14f, scale = 0.88f)
            }
            WeatherIconType.CLOUD -> {
                drawCloudShape(yOffset = h * 0.08f, scale = 0.96f)
            }
            WeatherIconType.FOG -> {
                drawCloudShape(yOffset = -h * 0.02f, scale = 0.86f)
                val stroke = w * 0.075f
                drawLine(
                    color = CloudGray.copy(alpha = 0.8f),
                    start = Offset(w * 0.20f, h * 0.74f),
                    end = Offset(w * 0.80f, h * 0.74f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = CloudGray.copy(alpha = 0.55f),
                    start = Offset(w * 0.28f, h * 0.87f),
                    end = Offset(w * 0.72f, h * 0.87f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            WeatherIconType.DRIZZLE -> {
                drawCloudShape(yOffset = -h * 0.04f, scale = 0.88f)
                drawRainDrops(count = 2, yStart = h * 0.72f, yEnd = h * 0.85f)
            }
            WeatherIconType.RAIN -> {
                drawCloudShape(yOffset = -h * 0.05f, scale = 0.90f)
                drawRainDrops(count = 3, yStart = h * 0.71f, yEnd = h * 0.89f)
            }
            WeatherIconType.SHOWERS_DAY -> {
                drawCircle(color = SunOrange, radius = w * 0.18f, center = Offset(w * 0.68f, h * 0.30f))
                drawCloudShape(yOffset = -h * 0.01f, scale = 0.84f)
                drawRainDrops(count = 2, yStart = h * 0.73f, yEnd = h * 0.89f)
            }
            WeatherIconType.SHOWERS_NIGHT -> {
                drawCrescentMoon(Offset(w * 0.68f, h * 0.29f), w * 0.17f)
                drawCloudShape(yOffset = -h * 0.01f, scale = 0.84f)
                drawRainDrops(count = 2, yStart = h * 0.73f, yEnd = h * 0.89f)
            }
            WeatherIconType.SNOW -> {
                drawCloudShape(yOffset = -h * 0.05f, scale = 0.88f)
                val r = w * 0.055f
                drawCircle(SnowWhite, r, Offset(w * 0.34f, h * 0.78f))
                drawCircle(SnowWhite, r, Offset(w * 0.52f, h * 0.85f))
                drawCircle(SnowWhite, r, Offset(w * 0.68f, h * 0.78f))
            }
            WeatherIconType.THUNDERSTORM -> {
                drawCloudShape(yOffset = -h * 0.06f, scale = 0.90f)
                val bolt = Path().apply {
                    moveTo(w * 0.54f, h * 0.62f)
                    lineTo(w * 0.41f, h * 0.79f)
                    lineTo(w * 0.51f, h * 0.79f)
                    lineTo(w * 0.45f, h * 0.94f)
                    lineTo(w * 0.62f, h * 0.73f)
                    lineTo(w * 0.52f, h * 0.73f)
                    close()
                }
                drawPath(bolt, color = BoltYellow)
            }
        }
    }
}

private fun DrawScope.drawCrescentMoon(center: Offset, radius: Float) {
    val path = Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(
                left = center.x - radius,
                top = center.y - radius,
                right = center.x + radius,
                bottom = center.y + radius,
            ),
        )
    }
    val cutout = Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(
                left = center.x - radius * 0.45f,
                top = center.y - radius * 1.15f,
                right = center.x + radius * 1.25f,
                bottom = center.y + radius * 0.55f,
            ),
        )
    }
    val crescent = Path().apply {
        op(path, cutout, androidx.compose.ui.graphics.PathOperation.Difference)
    }
    drawPath(crescent, color = SunOrange)
}

private fun DrawScope.drawCloudShape(yOffset: Float, scale: Float) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val baseTop = h * 0.46f + yOffset
    val baseHeight = h * 0.26f * scale
    val baseWidth = w * 0.72f * scale
    drawRoundRect(
        color = CloudGray,
        topLeft = Offset(cx - baseWidth / 2f, baseTop),
        size = Size(baseWidth, baseHeight),
        cornerRadius = CornerRadius(baseHeight / 2f, baseHeight / 2f),
    )
    drawCircle(
        color = CloudGray,
        radius = w * 0.19f * scale,
        center = Offset(cx - w * 0.08f * scale, baseTop + baseHeight * 0.12f),
    )
    drawCircle(
        color = CloudGray,
        radius = w * 0.14f * scale,
        center = Offset(cx + w * 0.13f * scale, baseTop + baseHeight * 0.24f),
    )
}

private fun DrawScope.drawRainDrops(count: Int, yStart: Float, yEnd: Float) {
    val w = size.width
    val stroke = w * 0.075f
    val xs = if (count == 2) listOf(0.40f, 0.60f) else listOf(0.32f, 0.50f, 0.68f)
    xs.forEach { fx ->
        drawLine(
            color = RainCyan,
            start = Offset(w * fx, yStart),
            end = Offset(w * (fx - 0.05f), yEnd),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun PinPlusIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(21.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val pin = Path().apply {
            moveTo(w * 0.50f, h * 0.90f)
            cubicTo(w * 0.22f, h * 0.68f, w * 0.17f, h * 0.52f, w * 0.17f, h * 0.40f)
            cubicTo(w * 0.17f, h * 0.21f, w * 0.32f, h * 0.09f, w * 0.50f, h * 0.09f)
            cubicTo(w * 0.68f, h * 0.09f, w * 0.83f, h * 0.21f, w * 0.83f, h * 0.40f)
            cubicTo(w * 0.83f, h * 0.52f, w * 0.78f, h * 0.68f, w * 0.50f, h * 0.90f)
            close()
        }
        drawPath(pin, color = tint, style = stroke)
        drawLine(tint, Offset(w * 0.50f, h * 0.29f), Offset(w * 0.50f, h * 0.53f), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.38f, h * 0.41f), Offset(w * 0.62f, h * 0.41f), stroke.width, StrokeCap.Round)
    }
}

@Composable
fun SettingsGearIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(21.dp)) {
        val w = size.width
        val h = size.height
        val c = Offset(w * 0.5f, h * 0.5f)
        val sw = w * 0.085f
        drawCircle(color = tint, radius = w * 0.15f, center = c, style = Stroke(sw))
        drawCircle(color = tint, radius = w * 0.31f, center = c, style = Stroke(sw))
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val cos = kotlin.math.cos(angle).toFloat()
            val sin = kotlin.math.sin(angle).toFloat()
            drawLine(
                color = tint,
                start = Offset(c.x + cos * w * 0.31f, c.y + sin * h * 0.31f),
                end = Offset(c.x + cos * w * 0.42f, c.y + sin * h * 0.42f),
                strokeWidth = sw * 1.1f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun RefreshIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(21.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.085f
        val pad = w * 0.16f
        drawArc(
            color = tint,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2f, h - pad * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        // Arrow head at top-left
        drawLine(tint, Offset(w * 0.16f, h * 0.18f), Offset(w * 0.16f, h * 0.38f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.38f), Offset(w * 0.36f, h * 0.38f), sw, StrokeCap.Round)
    }
}

@Composable
fun AqiLeafIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val leaf = Path().apply {
            moveTo(w * 0.85f, h * 0.15f)
            cubicTo(w * 0.35f, h * 0.15f, w * 0.15f, h * 0.45f, w * 0.22f, h * 0.78f)
            cubicTo(w * 0.55f, h * 0.85f, w * 0.85f, h * 0.65f, w * 0.85f, h * 0.15f)
            close()
        }
        drawPath(leaf, color = tint, style = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.55f, h * 0.45f), w * 0.10f, StrokeCap.Round)
    }
}

@Composable
fun UvBadgeIcon(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(16.dp)
            .background(Color(0xFFD5DAE3), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "UV",
            color = Color.Black,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 9.sp,
        )
    }
}

@Composable
fun PrecipDropIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val drop = Path().apply {
            moveTo(w * 0.50f, h * 0.10f)
            cubicTo(w * 0.50f, h * 0.10f, w * 0.84f, h * 0.48f, w * 0.84f, h * 0.64f)
            cubicTo(w * 0.84f, h * 0.82f, w * 0.69f, h * 0.92f, w * 0.50f, h * 0.92f)
            cubicTo(w * 0.31f, h * 0.92f, w * 0.16f, h * 0.82f, w * 0.16f, h * 0.64f)
            cubicTo(w * 0.16f, h * 0.48f, w * 0.50f, h * 0.10f, w * 0.50f, h * 0.10f)
            close()
        }
        drawPath(drop, color = tint)
    }
}

@Composable
fun HumidityIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val drop = Path().apply {
            moveTo(w * 0.50f, h * 0.12f)
            cubicTo(w * 0.50f, h * 0.12f, w * 0.82f, h * 0.48f, w * 0.82f, h * 0.64f)
            cubicTo(w * 0.82f, h * 0.81f, w * 0.68f, h * 0.90f, w * 0.50f, h * 0.90f)
            cubicTo(w * 0.32f, h * 0.90f, w * 0.18f, h * 0.81f, w * 0.18f, h * 0.64f)
            cubicTo(w * 0.18f, h * 0.48f, w * 0.50f, h * 0.12f, w * 0.50f, h * 0.12f)
            close()
        }
        drawPath(drop, color = tint, style = Stroke(width = w * 0.11f, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.38f, h * 0.72f), Offset(w * 0.62f, h * 0.48f), w * 0.09f, StrokeCap.Round)
    }
}

@Composable
fun WindIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.105f
        drawLine(tint, Offset(w * 0.12f, h * 0.35f), Offset(w * 0.64f, h * 0.35f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.55f), Offset(w * 0.86f, h * 0.55f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.75f), Offset(w * 0.56f, h * 0.75f), sw, StrokeCap.Round)
    }
}

@Composable
fun PressureGaugeIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.105f
        val pad = w * 0.14f
        drawArc(
            color = tint,
            startAngle = 140f,
            sweepAngle = 260f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2f, h - pad * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        drawLine(tint, Offset(w * 0.50f, h * 0.58f), Offset(w * 0.70f, h * 0.36f), sw, StrokeCap.Round)
    }
}
