package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.StillwaterTokens
import kotlin.math.max

data class BarDatum(val label: String, val value: Float)

/**
 * Compose Canvas bar chart whose bars grow smoothly from zero.
 */
@Composable
fun AnimatedBarChart(
    data: List<BarDatum>,
    barColor: Color = StillwaterTokens.palette.primary,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    var launched by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(data) { launched = true }

    val progress by animateFloatAsState(
        targetValue = if (launched) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 650, easing = FastOutSlowInEasing),
        label = "bar_grow"
    )

    if (data.isEmpty()) return
    val maxVal = max(1f, data.maxOf { it.value })

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            val count = data.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.54f).coerceAtMost(28.dp.toPx())
            val chartHeight = size.height - 10.dp.toPx()

            // Subtle baseline
            drawLine(
                color = palette.hairline,
                start = Offset(0f, chartHeight),
                end = Offset(size.width, chartHeight),
                strokeWidth = 1.dp.toPx()
            )

            data.forEachIndexed { idx, datum ->
                val ratio = (datum.value / maxVal).coerceIn(0f, 1f) * progress
                val h = (chartHeight * 0.9f * ratio).coerceAtLeast(if (datum.value > 0f) 4.dp.toPx() else 0f)
                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                val y = chartHeight - h

                drawRoundRect(
                    color = palette.surfaceAlt,
                    topLeft = Offset(x, chartHeight * 0.1f),
                    size = Size(barWidth, chartHeight * 0.9f),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )
                if (h > 0f) {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            data.forEach { datum ->
                Text(
                    text = datum.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted
                )
            }
        }
    }
}

/**
 * Compose Canvas line chart that draws smoothly along its path.
 */
@Composable
fun AnimatedLineChart(
    data: List<BarDatum>,
    lineColor: Color = StillwaterTokens.palette.accent,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    var launched by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(data) { launched = true }

    val progress by animateFloatAsState(
        targetValue = if (launched) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 800, easing = FastOutSlowInEasing),
        label = "line_draw"
    )

    if (data.size < 2) return
    val maxVal = max(1f, data.maxOf { it.value })

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
        ) {
            val padX = 12.dp.toPx()
            val padY = 14.dp.toPx()
            val w = size.width - padX * 2
            val h = size.height - padY * 2

            // Grid lines
            for (g in 0..2) {
                val gy = padY + (h / 2f) * g
                drawLine(
                    color = palette.hairline,
                    start = Offset(padX, gy),
                    end = Offset(size.width - padX, gy),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val points = data.mapIndexed { i, d ->
                val x = padX + w * (i.toFloat() / (data.size - 1).toFloat())
                val y = padY + h * (1f - (d.value / maxVal).coerceIn(0f, 1f))
                Offset(x, y)
            }

            val fullPath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }

            val measure = PathMeasure()
            measure.setPath(fullPath, false)
            val drawnPath = Path()
            measure.getSegment(0f, measure.length * progress, drawnPath, true)

            drawPath(
                path = drawnPath,
                color = lineColor,
                style = Stroke(
                    width = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            points.forEachIndexed { idx, pt ->
                val threshold = idx.toFloat() / (points.size - 1).toFloat()
                if (progress >= threshold) {
                    drawCircle(color = palette.surface, radius = 5.dp.toPx(), center = pt)
                    drawCircle(color = lineColor, radius = 3.5.dp.toPx(), center = pt)
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            data.forEach { d ->
                Text(
                    text = d.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted
                )
            }
        }
    }
}

/**
 * 24-hour focus ring sweeping in with active focus hours highlighted around a 24-segment clock.
 */
@Composable
fun FocusRing24Hour(
    hourlyMinutes: List<Int>,
    totalMinutesLabel: String,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    var launched by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(hourlyMinutes) { launched = true }

    val sweepProgress by animateFloatAsState(
        targetValue = if (launched) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 850, easing = FastOutSlowInEasing),
        label = "ring24_sweep"
    )

    val hours = if (hourlyMinutes.size == 24) hourlyMinutes else List(24) { hourlyMinutes.getOrElse(it) { 0 } }
    val maxHour = max(15, hours.maxOrNull() ?: 15)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(210.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = 16.dp.toPx()
            val inset = stroke + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Base 24h ring
            drawArc(
                color = palette.surfaceAlt,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt)
            )

            val segAngle = 360f / 24f
            hours.forEachIndexed { hour, mins ->
                val startA = -90f + hour * segAngle
                val maxSweep = 360f * sweepProgress
                val relativeStart = hour * segAngle
                if (mins > 0 && relativeStart < maxSweep) {
                    val intensity = (mins.toFloat() / maxHour.toFloat()).coerceIn(0.28f, 1f)
                    val allowedSweep = (segAngle - 2.5f).coerceAtMost(maxSweep - relativeStart)
                    drawArc(
                        color = palette.primary.copy(alpha = intensity),
                        startAngle = startA + 1.25f,
                        sweepAngle = allowedSweep.coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = totalMinutesLabel,
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                color = palette.onSurface
            )
            Text(
                text = "24h Focus Ring",
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted
            )
        }
    }
}

/**
 * 28-day calendar heat map grid (4 rows x 7 columns).
 */
@Composable
fun CalendarHeatMap(
    dayIntensities: List<Float>,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    val padded = List(28) { idx -> dayIntensities.getOrElse(idx) { 0f }.coerceIn(0f, 1f) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        for (row in 0 until 4) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (col in 0 until 7) {
                    val v = padded[row * 7 + col]
                    val cellColor = when {
                        v <= 0.01f -> palette.surfaceAlt
                        v < 0.35f -> palette.success.copy(alpha = 0.28f)
                        v < 0.7f -> palette.success.copy(alpha = 0.58f)
                        else -> palette.success
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1.35f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(cellColor)
                    )
                }
            }
        }
    }
}
