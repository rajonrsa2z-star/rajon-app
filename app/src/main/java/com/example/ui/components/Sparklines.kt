package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SignalSide
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LongBase
import com.example.ui.theme.LongLight
import com.example.ui.theme.LongMid
import com.example.ui.theme.ShortBase
import com.example.ui.theme.ShortLight
import com.example.ui.theme.ShortMid
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarnAmber
import com.example.ui.theme.longStrengthAccent
import com.example.ui.theme.longStrengthBorder
import com.example.ui.theme.longVerticalGradient
import com.example.ui.theme.shortStrengthAccent
import com.example.ui.theme.shortStrengthBorder
import com.example.ui.theme.shortVerticalGradient
import kotlin.math.abs

/**
 * Tiny thread-like RSI sparkline (1.1dp stroke) with 30 / 50 / 70 hairline guides
 * and live endpoint dot so traders instantly see RSI direction and magnitude.
 */
@Composable
fun RsiThreadSparkline(
    values: List<Float>,
    rsiDelta: Double,
    modifier: Modifier = Modifier,
    height: Dp = 20.dp
) {
    val lineColor = when {
        rsiDelta > 0.35 -> LongMid
        rsiDelta < -0.35 -> ShortMid
        else -> TextSecondary
    }
    Canvas(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF0A0E14))
    ) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        val dash = PathEffect.dashPathEffect(floatArrayOf(3f, 3f), 0f)
        // Reference lines for RSI 70, 50, 30
        val y70 = h * (1f - 70f / 100f)
        val y50 = h * 0.5f
        val y30 = h * (1f - 30f / 100f)
        drawLine(ShortMid.copy(alpha = 0.28f), Offset(0f, y70), Offset(w, y70), strokeWidth = 0.8f, pathEffect = dash)
        drawLine(TextMuted.copy(alpha = 0.22f), Offset(0f, y50), Offset(w, y50), strokeWidth = 0.6f)
        drawLine(LongMid.copy(alpha = 0.28f), Offset(0f, y30), Offset(w, y30), strokeWidth = 0.8f, pathEffect = dash)

        if (values.size < 2) return@Canvas

        val padY = 2f
        val usableH = (h - padY * 2f).coerceAtLeast(1f)
        val stepX = w / (values.size - 1).coerceAtLeast(1)

        val path = Path()
        val fillPath = Path()
        var lastX = 0f
        var lastY = h / 2f

        values.forEachIndexed { idx, raw ->
            val v = raw.coerceIn(0f, 100f)
            val x = idx * stepX
            val y = padY + (1f - v / 100f) * usableH
            if (idx == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            lastX = x
            lastY = y
        }
        fillPath.lineTo(lastX, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.20f), Color.Transparent)
            )
        )
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 1.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Bright endpoint thread tip
        drawCircle(color = lineColor, radius = 2.0f.dp.toPx(), center = Offset(lastX, lastY))
    }
}

/**
 * Compact price trend sparkline for the token detail sheet.
 */
@Composable
fun PriceSparkline(
    values: List<Float>,
    isBullish: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp
) {
    val lineColor = if (isBullish) LongMid else ShortMid
    Canvas(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF0A0E14))
            .border(0.5.dp, BorderHairline, RoundedCornerShape(4.dp))
    ) {
        if (values.size < 2) return@Canvas
        val minVal = values.minOrNull() ?: return@Canvas
        val maxVal = values.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).takeIf { it > 0f } ?: (maxVal * 0.001f).coerceAtLeast(1e-6f)
        val pad = 4.dp.toPx()
        val usableH = (size.height - pad * 2f).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1)

        val path = Path()
        val fill = Path()
        var lx = 0f
        var ly = 0f
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val y = pad + (1f - (v - minVal) / range) * usableH
            if (i == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, size.height)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
            lx = x
            ly = y
        }
        fill.lineTo(lx, size.height)
        fill.close()
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.25f), Color.Transparent))
        )
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 1.6f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(color = lineColor, radius = 2.5f.dp.toPx(), center = Offset(lx, ly))
    }
}

/**
 * Tiny horizontal volume bar with color shift based on surge vs low volume.
 */
@Composable
fun VolumeBarIndicator(
    fraction: Float,
    volumeRatio: Double?,
    isRising: Boolean?,
    modifier: Modifier = Modifier
) {
    val barColor = when {
        volumeRatio == null -> TextMuted.copy(alpha = 0.65f)
        volumeRatio >= 1.35 && isRising == true -> LongMid
        volumeRatio >= 1.0 && isRising == true -> Color(0xFF4ADE80)
        volumeRatio < 1.0 -> WarnAmber.copy(alpha = 0.8f)
        else -> Color(0xFF60A5FA)
    }
    Box(
        modifier = modifier
            .height(3.5.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFF1A2230))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                .clip(RoundedCornerShape(2.dp))
                .background(barColor)
        )
    }
}

/**
 * Signal strength badge (0..100):
 * LONG  -> light green to deep green as strength rises to 100
 * SHORT -> light red to deep red as strength rises to 100
 */
@Composable
fun SignalStrengthBadge(
    side: SignalSide,
    strength: Int,
    statusCode: String,
    isEntryReady: Boolean,
    modifier: Modifier = Modifier
) {
    val bgBrush: Brush
    val borderColor: Color
    val fgColor: Color
    val label: String

    when (side) {
        SignalSide.LONG -> {
            bgBrush = longVerticalGradient(strength)
            borderColor = longStrengthBorder(strength)
            fgColor = if (strength >= 80) Color.White else longStrengthAccent(strength)
            label = "L $strength%"
        }
        SignalSide.SHORT -> {
            bgBrush = shortVerticalGradient(strength)
            borderColor = shortStrengthBorder(strength)
            fgColor = if (strength >= 80) Color.White else shortStrengthAccent(strength)
            label = "S $strength%"
        }
        SignalSide.NEUTRAL -> {
            bgBrush = SolidColor(SurfaceElevated)
            borderColor = BorderHairline
            fgColor = TextMuted
            label = "WAIT"
        }
    }

    val clampedStrength = strength.coerceIn(0, 100)
    val fillFraction = clampedStrength / 100f
    val shadeProgress = ((clampedStrength - 50) / 50f).coerceIn(0f, 1f)
    val barFill = when (side) {
        SignalSide.LONG -> lerp(LongLight, LongBase, shadeProgress)
        SignalSide.SHORT -> lerp(ShortLight, ShortBase, shadeProgress)
        SignalSide.NEUTRAL -> TextMuted.copy(alpha = 0.4f)
    }

    val statusColor = when {
        isEntryReady && side == SignalSide.LONG -> Color(0xFF00E676)
        isEntryReady && side == SignalSide.SHORT -> Color(0xFFFF4D4D)
        statusCode == "RSI>70" || statusCode == "RSI<30" -> WarnAmber
        statusCode == "PUMPED" || statusCode == "DUMPED" -> WarnAmber
        statusCode == "LOW VOL" -> WarnAmber.copy(alpha = 0.85f)
        else -> TextMuted
    }

    Column(
        modifier = modifier.width(58.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(bgBrush)
                .border(
                    width = if (isEntryReady) 1.dp else 0.7.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                color = fgColor,
                maxLines = 1
            )
        }
        // Confidence fill bar: exact width = strength / 100 (e.g. 92% -> 92%, 50% -> 50%)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.5.dp)
                .clip(RoundedCornerShape(2.dp))
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(
                color = Color(0xFF1A2230),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = radius
            )
            if (fillFraction > 0f) {
                drawRoundRect(
                    color = barFill,
                    topLeft = Offset.Zero,
                    size = Size(width = size.width * fillFraction, height = size.height),
                    cornerRadius = radius
                )
            }
        }
        Text(
            text = statusCode,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 7.5.sp,
            lineHeight = 9.sp,
            fontWeight = if (isEntryReady) FontWeight.Bold else FontWeight.Medium,
            color = statusColor,
            maxLines = 1
        )
    }
}

@Composable
fun RsiValueLabel(
    rsi: Double,
    delta: Double,
    modifier: Modifier = Modifier
) {
    val arrow = when {
        delta > 0.05 -> "↑"
        delta < -0.05 -> "↓"
        else -> "→"
    }
    val deltaColor = when {
        delta > 0.05 -> LongMid
        delta < -0.05 -> ShortMid
        else -> TextMuted
    }
    val rsiColor = when {
        rsi > 70.0 -> WarnAmber
        rsi < 30.0 -> WarnAmber
        else -> TextPrimary
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "%.1f".format(rsi),
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = rsiColor,
            maxLines = 1
        )
        Text(
            text = "$arrow${"%.1f".format(abs(delta))}",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Medium,
            color = deltaColor,
            maxLines = 1
        )
    }
}
