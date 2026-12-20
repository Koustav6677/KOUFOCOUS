package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.StillwaterTokens

/**
 * Sentinel Protection Orb:
 * - Filled primary-green circle with crisp X (when ON) or Play triangle (when OFF)
 * - Surrounded by 3 concentric dashed rings rotating slowly in opposite directions
 * - Soft green glow pulse while ON; dims, collapses & stops rotating when OFF
 * - Respects system/app Reduce Motion and fires haptic feedback on tap.
 */
@Composable
fun RippleOrb(
    isActive: Boolean,
    activeCount: Int,
    lockedReason: String? = null,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 208.dp
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val haptic = LocalHapticFeedback.current

    val infiniteTransition = rememberInfiniteTransition(label = "sentinel_orb")

    val cwRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 26_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_cw"
    )
    val ccwRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_ccw"
    )
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    val ringSpread by animateFloatAsState(
        targetValue = if (isActive) 1f else 0.72f,
        animationSpec = if (reduceMotion) tween(90) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "ring_spread"
    )

    val coreScale by animateFloatAsState(
        targetValue = if (isActive) 1f else 0.88f,
        animationSpec = if (reduceMotion) tween(90) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "core_scale"
    )

    val coreColor by animateColorAsState(
        targetValue = if (isActive) palette.primary else palette.surfaceAlt,
        animationSpec = tween(durationMillis = if (reduceMotion) 80 else 360),
        label = "core_color"
    )
    val ringTint by animateColorAsState(
        targetValue = if (isActive) palette.primary else palette.muted.copy(alpha = 0.35f),
        animationSpec = tween(durationMillis = if (reduceMotion) 80 else 360),
        label = "ring_tint"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isActive) Color(0xFF0A140D) else palette.primary,
        animationSpec = tween(durationMillis = if (reduceMotion) 80 else 280),
        label = "icon_tint"
    )

    val stateLabel = if (isActive) {
        "Protection is ON with $activeCount tools active. Tap for Break or Turn Off options."
    } else {
        "Protection is OFF. Tap to start blocking distractions."
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = lockedReason ?: stateLabel }
            .testTag("ripple_orb_toggle")
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxR = this.size.minDimension / 2f
            val baseR = maxR * 0.43f * coreScale
            val pulse = if (isActive && !reduceMotion) glowPulse else 1f

            // Soft radial green glow behind orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringTint.copy(alpha = if (isActive) 0.30f else 0.08f),
                        ringTint.copy(alpha = if (isActive) 0.10f else 0.02f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * 0.96f * pulse
                ),
                radius = maxR * 0.96f * pulse,
                center = center
            )

            // 3 concentric dashed rings rotating in opposite directions when ON
            val r1 = (baseR + (maxR - baseR) * 0.32f * ringSpread).coerceAtMost(maxR * 0.96f)
            val r2 = (baseR + (maxR - baseR) * 0.62f * ringSpread).coerceAtMost(maxR * 0.96f)
            val r3 = (baseR + (maxR - baseR) * 0.90f * ringSpread).coerceAtMost(maxR * 0.96f)

            val angle1 = if (isActive && !reduceMotion) cwRotation else 0f
            val angle2 = if (isActive && !reduceMotion) ccwRotation else 18f
            val angle3 = if (isActive && !reduceMotion) cwRotation * 0.6f else 36f

            rotate(degrees = angle1, pivot = center) {
                drawCircle(
                    color = ringTint.copy(alpha = if (isActive) 0.55f else 0.22f),
                    radius = r1,
                    center = center,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f)
                    )
                )
            }
            rotate(degrees = angle2, pivot = center) {
                drawCircle(
                    color = ringTint.copy(alpha = if (isActive) 0.36f else 0.14f),
                    radius = r2,
                    center = center,
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 16f), 6f)
                    )
                )
            }
            if (isActive) {
                rotate(degrees = angle3, pivot = center) {
                    drawCircle(
                        color = ringTint.copy(alpha = 0.20f),
                        radius = r3,
                        center = center,
                        style = Stroke(
                            width = 1.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 20f), 12f)
                        )
                    )
                }
            }

            // Filled orb disc
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isActive) {
                        listOf(palette.primary, palette.primaryPressed)
                    } else {
                        listOf(coreColor, palette.surface)
                    },
                    center = Offset(center.x - baseR * 0.25f, center.y - baseR * 0.25f),
                    radius = baseR * 1.35f
                ),
                radius = baseR,
                center = center
            )

            // Subtle crisp border ring around core disc
            drawCircle(
                color = if (isActive) Color.White.copy(alpha = 0.24f) else palette.hairline,
                radius = baseR,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size * 0.44f)
                .scale(coreScale)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = Color.White),
                    role = Role.Button
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle()
                }
        ) {
            Icon(
                imageVector = if (isActive) Icons.Rounded.Close else Icons.Rounded.PlayArrow,
                contentDescription = if (isActive) "Open protection controls" else "Start protection",
                tint = iconTint,
                modifier = Modifier.size(if (isActive) 34.dp else 40.dp)
            )
        }
    }
}
