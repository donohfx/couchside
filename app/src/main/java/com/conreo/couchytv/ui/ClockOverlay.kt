package com.conreo.couchytv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.conreo.couchytv.R
import com.conreo.couchytv.data.Weather
import kotlin.math.cos
import kotlin.math.sin

private val Inter = FontFamily(
    Font(R.font.inter_extralight, FontWeight.ExtraLight),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
)

private val softShadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), blurRadius = 10f)

/** Trims the font's built-in top/bottom padding so lines stack on their glyphs. */
private val tight = TextStyle(
    fontFamily = Inter,
    shadow = softShadow,
    fontFeatureSettings = "tnum",
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/** Large, translucent clock + date + weather that floats over the wallpaper. */
@Composable
fun ClockOverlay(time: String, date: String, weather: Weather?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = time,
            style = tight.copy(
                fontSize = 112.sp,
                lineHeight = 112.sp,
                // Proportional digits: the tabular "1" has a foot that looks odd this big.
                fontFeatureSettings = null,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = (-0.04).em,
                color = Color.White.copy(alpha = 0.88f),
            ),
            // Inter's digits carry a side bearing; pull back so the glyph edge
            // lines up with the date and weather below.
            modifier = Modifier.offset(x = (-5).dp),
        )
        Text(
            text = date.uppercase(),
            style = tight.copy(
                fontSize = 14.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.18.em,
                color = Color.White.copy(alpha = 0.6f),
            ),
            modifier = Modifier.padding(top = 14.dp),
        )
        if (weather != null) {
            Row(
                modifier = Modifier.padding(top = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WeatherIcon(weather.code, weather.isDay, Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "${weather.temp}°",
                    style = tight.copy(
                        fontSize = 34.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.ExtraLight,
                        color = Color.White.copy(alpha = 0.88f),
                    ),
                )
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                )
                Spacer(Modifier.width(16.dp))
                Column {
                    if (weather.description.isNotEmpty()) {
                        Text(
                            text = weather.description,
                            style = tight.copy(
                                fontSize = 15.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = 0.78f),
                            ),
                        )
                    }
                    Text(
                        text = "H ${weather.high}°   L ${weather.low}°",
                        style = tight.copy(
                            fontSize = 13.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color.White.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

/** Thin line-art weather glyph drawn on a 24-unit grid. */
@Composable
private fun WeatherIcon(code: Int, isDay: Boolean, modifier: Modifier) {
    val ink = Color.White.copy(alpha = 0.82f)
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val stroke = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(ink, p(x1, y1), p(x2, y2), strokeWidth = stroke.width, cap = StrokeCap.Round)

        fun sun(cx: Float, cy: Float, r: Float, rays: Boolean) {
            drawCircle(ink, r * u, p(cx, cy), style = stroke)
            if (!rays) return
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val c = cos(a).toFloat(); val s = sin(a).toFloat()
                line(cx + c * (r + 2.2f), cy + s * (r + 2.2f), cx + c * (r + 4f), cy + s * (r + 4f))
            }
        }
        fun moon(cx: Float, cy: Float, r: Float) {
            val path = Path().apply {
                addArc(androidx.compose.ui.geometry.Rect(p(cx - r, cy - r), Size(2 * r * u, 2 * r * u)), 40f, 280f)
                val inner = r * 0.78f
                arcTo(
                    androidx.compose.ui.geometry.Rect(p(cx - inner + 3.2f, cy - inner - 2f), Size(2 * inner * u, 2 * inner * u)),
                    -40f, -200f, false,
                )
            }
            drawPath(path, ink, style = stroke)
        }
        fun cloud(dy: Float = 0f) {
            val path = Path().apply {
                moveTo(7f * u, (18f + dy) * u)
                cubicTo(3.6f * u, (18f + dy) * u, 3f * u, (13f + dy) * u, 6.6f * u, (12.4f + dy) * u)
                cubicTo(7.2f * u, (8.2f + dy) * u, 13.4f * u, (7f + dy) * u, 15f * u, (10.8f + dy) * u)
                cubicTo(19.6f * u, (10.4f + dy) * u, 21.4f * u, (17.4f + dy) * u, 17f * u, (18f + dy) * u)
                close()
            }
            drawPath(path, ink, style = stroke)
        }
        fun DrawScope.drops(snow: Boolean) {
            for (x in listOf(8.5f, 12f, 15.5f)) {
                if (snow) drawCircle(ink, 0.9f * u, p(x, 20.8f))
                else line(x, 19.6f, x - 0.8f, 22.2f)
            }
        }

        when (code) {
            0, 1 -> if (isDay) sun(12f, 12f, 4.2f, rays = true) else moon(12f, 12f, 7f)
            2 -> {
                if (isDay) sun(8.4f, 7.6f, 3f, rays = true) else moon(8f, 7.4f, 4.4f)
                cloud(dy = 2.4f)
            }
            3 -> cloud(dy = 0.6f)
            45, 48 -> {
                line(4f, 9f, 20f, 9f); line(6f, 13f, 18f, 13f); line(4f, 17f, 20f, 17f)
            }
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> { cloud(dy = -2.4f); drops(snow = false) }
            71, 73, 75, 77, 85, 86 -> { cloud(dy = -2.4f); drops(snow = true) }
            95, 96, 99 -> {
                cloud(dy = -2.4f)
                val bolt = Path().apply {
                    moveTo(12.8f * u, 15.8f * u); lineTo(10.6f * u, 19.4f * u)
                    lineTo(13.2f * u, 19.4f * u); lineTo(11.2f * u, 23f * u)
                }
                drawPath(bolt, ink, style = stroke)
            }
            else -> cloud(dy = 0.6f)
        }
    }
}
