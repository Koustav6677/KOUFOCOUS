package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.TabularTimerStyle

/**
 * Breathing Gate animated circle: inflates & deflates in sync with "Breathe in... out..." text
 * and draws an outer progress arc for the remaining seconds.
 */
@Composable
fun BreathCircle(
    totalSeconds: Int,
    remainingSeconds: Int,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val elapsed = (totalSeconds - remainingSeconds).coerceAtLeast(0)
    val progress = if (totalSeconds > 0) elapsed.toFloat() / totalSeconds.toFloat() else 1f
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (reduceMotion) 80 else 900, easing = FastOutSlowInEasing),
        label = "breath_progress"
    )

    val cyclePos = elapsed % 8
    val isInhale = cyclePos < 4
    val breathLabel = when {
        remainingSeconds <= 0 -> "Ready"
        isInhale -> "Breathe in…"
        else -> "Breathe out…"
    }

    val targetScale = when {
        reduceMotion -> 0.85f
        remainingSeconds <= 0 -> 0.92f
        isInhale -> 1.0f
        else -> 0.68f
    }
    val bubbleScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = if (reduceMotion) 80 else 3600, easing = FastOutSlowInEasing),
        label = "breath_scale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 6.dp.toPx()
            val inset = strokePx + 6.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Outer track
            drawArc(
                color = palette.primary.copy(alpha = 0.14f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            // Outer progress arc
            drawArc(
                color = palette.primary,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Inner inflating circle
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxInnerR = (this.size.minDimension / 2f) * 0.72f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = 0.32f),
                        palette.primary.copy(alpha = 0.10f)
                    ),
                    center = center,
                    radius = maxInnerR * bubbleScale
                ),
                radius = maxInnerR * bubbleScale,
                center = center
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = breathLabel,
                style = MaterialTheme.typography.headlineSmall,
                color = palette.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${remainingSeconds}s",
                style = TabularTimerStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
                color = palette.primary
            )
        }
    }
}

/**
 * Draining Reel Loan bar with smooth colour shift: success -> warning -> danger,
 * gentle final-30-second pulse, and shutter-close visual at zero.
 */
@Composable
fun ReelLoanBar(
    grantedSeconds: Int,
    usedSeconds: Int,
    isRunningOnFeed: Boolean,
    modifier: Modifier = Modifier,
    endAtMs: Long = 0L
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val remaining = if (endAtMs > 0L) {
        (((endAtMs - System.currentTimeMillis()) + 999L) / 1000L).toInt().coerceIn(0, grantedSeconds)
    } else {
        (grantedSeconds - usedSeconds).coerceAtLeast(0)
    }
    val fraction = if (grantedSeconds > 0) remaining.toFloat() / grantedSeconds.toFloat() else 0f

    val targetColor = when {
        remaining <= 0 -> palette.danger
        remaining <= 60 || fraction <= 0.25f -> palette.danger
        fraction <= 0.55f -> palette.warning
        else -> palette.success
    }
    val barColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(if (reduceMotion) 60 else 420),
        label = "loan_color"
    )
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(if (reduceMotion) 60 else 350),
        label = "loan_fraction"
    )

    val isFinal30 = remaining in 1..30
    val infinite = rememberInfiniteTransition(label = "loan_pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (isFinal30 && !reduceMotion) 1.03f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "loan_pulse_scale"
    )

    val mins = remaining / 60
    val secs = remaining % 60
    val timeText = String.format("%d:%02d", mins, secs)

    Column(modifier = modifier.fillMaxWidth().scale(pulseScale)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    remaining <= 0 -> "Time's up · Reels blocked"
                    else -> "Non-stop countdown · Auto re-blocks at 0:00"
                },
                style = MaterialTheme.typography.labelMedium,
                color = barColor
            )
            Text(
                text = timeText,
                style = TabularTimerStyle.copy(
                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                    fontWeight = FontWeight.Bold
                ),
                color = barColor
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.surfaceAlt)
        ) {
            if (remaining > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedFraction)
                        .height(12.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(barColor)
                )
            } else {
                // Soft shutter close bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .background(palette.danger.copy(alpha = 0.25f))
                )
            }
        }
    }
}
