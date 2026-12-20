package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.StillwaterTokens
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Root Sentinel backdrop with faint green radial/vertical top glow (#0A0F0D -> #0D1512).
 */
@Composable
fun SentinelBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = StillwaterTokens.palette
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to palette.bgGradientTop,
                    0.35f to palette.bg,
                    1.0f to palette.bg
                )
            )
    ) {
        if (palette.isDark) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.5f, 0f)
                )
            }
        }
        content()
    }
}

/**
 * Floating rounded-pill bottom navigation bar with 5 items.
 * The selected item sits inside a darker rounded capsule with its label.
 */
data class FloatingNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
    val selected: Boolean,
    val onClick: () -> Unit
)

@Composable
fun FloatingPillNavBar(
    items: List<FloatingNavItem>,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = palette.navBarBg,
            border = BorderStroke(1.dp, palette.hairline),
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val capsuleBg by animateColorAsState(
                        targetValue = if (item.selected) palette.navSelectedCapsule else Color.Transparent,
                        animationSpec = tween(220),
                        label = "nav_capsule_${item.tag}"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (item.selected) palette.primary else palette.muted,
                        animationSpec = tween(220),
                        label = "nav_tint_${item.tag}"
                    )
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = capsuleBg,
                        border = if (item.selected) BorderStroke(1.dp, palette.hairline) else null,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(role = Role.Tab, onClick = item.onClick)
                            .testTag(item.tag)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(
                                horizontal = if (item.selected) 13.dp else 11.dp,
                                vertical = 10.dp
                            )
                        ) {
                            Icon(
                                imageVector = if (item.selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            if (item.selected) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Rounded pill toast with shield icon (e.g. "Feed Guard paused for 1 min · 29 min left today").
 */
@Composable
fun ShieldPillToast(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    LaunchedEffect(message) {
        if (message != null) {
            delay(3600L)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 2 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 2 },
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.surfaceAlt,
            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f)),
            shadowElevation = 8.dp,
            onClick = onDismiss
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(9.dp))
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = palette.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Cream CTA primary button (#F2EEE3 with dark text in Sentinel) for signature actions.
 */
@Composable
fun CreamPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    val palette = StillwaterTokens.palette
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.ctaBg,
            contentColor = palette.ctaContent,
            disabledContainerColor = palette.surfaceAlt,
            disabledContentColor = palette.muted
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier.defaultMinSize(minHeight = 52.dp)
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
fun StillwaterCard(
    modifier: Modifier = Modifier,
    containerColor: Color = StillwaterTokens.palette.surface,
    borderColor: Color = StillwaterTokens.palette.hairline,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp
        ) {
            content()
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp
        ) {
            content()
        }
    }
}

@Composable
fun StateChip(
    active: Boolean,
    activeLabel: String = "On",
    inactiveLabel: String = "Off",
    activeColor: Color = StillwaterTokens.palette.primary,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val bgColor by animateColorAsState(
        targetValue = if (active) activeColor.copy(alpha = 0.16f) else palette.surfaceAlt,
        animationSpec = tween(if (reduceMotion) 60 else 260),
        label = "chip_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (active) activeColor else palette.muted,
        animationSpec = tween(if (reduceMotion) 60 else 260),
        label = "chip_fg"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (active) 1f else 0.7f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "chip_dot"
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, if (active) activeColor.copy(alpha = 0.32f) else palette.hairline)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .background(fgColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (active) activeLabel else inactiveLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fgColor
            )
        }
    }
}

@Composable
fun StaggeredItem(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reduceMotion = StillwaterTokens.reduceMotion
    var visible by remember { mutableStateOf(reduceMotion) }

    LaunchedEffect(index, reduceMotion) {
        if (!reduceMotion) {
            delay((index.coerceAtMost(8) * 32L))
            visible = true
        } else {
            visible = true
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 260, easing = FastOutSlowInEasing),
        label = "stagger_alpha"
    )
    val translationY by animateFloatAsState(
        targetValue = if (visible) 0f else 18f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "stagger_y"
    )

    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            this.translationY = if (reduceMotion) 0f else translationY
        }
    ) {
        content()
    }
}

@Composable
fun CountUpNumber(
    target: Int,
    suffix: String = "",
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    color: Color = StillwaterTokens.palette.onSurface,
    modifier: Modifier = Modifier
) {
    val reduceMotion = StillwaterTokens.reduceMotion
    var started by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(target) { started = true }

    val animated by animateIntAsState(
        targetValue = if (started) target else 0,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 520, easing = FastOutSlowInEasing),
        label = "count_up"
    )

    Text(
        text = "$animated$suffix",
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        modifier = modifier
    )
}

/**
 * Interactive horizontal ruler scrubber with spring snapping and tick haptics.
 */
@Composable
fun RulerScrubber(
    value: Int,
    minValue: Int,
    maxValue: Int,
    step: Int = 1,
    unitLabel: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagName: String = "ruler_scrubber"
) {
    val palette = StillwaterTokens.palette
    val haptic = LocalHapticFeedback.current
    var dragAccum by remember { mutableFloatStateOf(0f) }
    var lastHapticVal by remember { mutableIntStateOf(value) }
    val pxPerStep = 28f

    val animatedVal by animateFloatAsState(
        targetValue = value.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "ruler_snap"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTagName)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "$value",
                style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                color = palette.primary
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.titleMedium,
                color = palette.muted,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surfaceAlt)
                .pointerInput(minValue, maxValue, step, value) {
                    detectHorizontalDragGestures(
                        onDragEnd = { dragAccum = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccum -= dragAmount
                            val stepsDelta = (dragAccum / pxPerStep).toInt()
                            if (stepsDelta != 0) {
                                dragAccum -= stepsDelta * pxPerStep
                                val next = (value + stepsDelta * step).coerceIn(minValue, maxValue)
                                if (next != lastHapticVal) {
                                    lastHapticVal = next
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onValueChange(next)
                                }
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val centerX = size.width / 2f
                val stepPx = 18.dp.toPx()
                val visibleRange = ((size.width / stepPx) / 2f).roundToInt() + 2
                val currentStepIndex = (animatedVal - minValue) / step.toFloat()
                val totalSteps = (maxValue - minValue) / step

                val startIdx = (currentStepIndex.toInt() - visibleRange).coerceAtLeast(0)
                val endIdx = (currentStepIndex.toInt() + visibleRange).coerceAtMost(totalSteps)

                for (i in startIdx..endIdx) {
                    val x = centerX + (i - currentStepIndex) * stepPx
                    val isMajor = i % 5 == 0
                    val tickHeight = if (isMajor) size.height * 0.48f else size.height * 0.26f
                    val distRatio = (1f - (kotlin.math.abs(x - centerX) / (size.width / 2f))).coerceIn(0.15f, 1f)
                    drawLine(
                        color = (if (isMajor) palette.onSurface else palette.muted).copy(alpha = distRatio * 0.7f),
                        start = Offset(x, size.height - 10.dp.toPx()),
                        end = Offset(x, size.height - 10.dp.toPx() - tickHeight),
                        strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                drawLine(
                    color = palette.primary,
                    start = Offset(centerX, 8.dp.toPx()),
                    end = Offset(centerX, size.height - 8.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "−",
                style = MaterialTheme.typography.titleLarge,
                color = palette.primary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        val next = (value - step).coerceAtLeast(minValue)
                        if (next != value) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(next)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
            Text(
                text = "Slide ruler or tap ±",
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Text(
                text = "+",
                style = MaterialTheme.typography.titleLarge,
                color = palette.primary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        val next = (value + step).coerceAtMost(maxValue)
                        if (next != value) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onValueChange(next)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun ShimmerPlaceholder(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val infinite = rememberInfiniteTransition(label = "shimmer")
    val offset by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val brush = if (reduceMotion) {
        Brush.linearGradient(listOf(palette.surfaceAlt, palette.surfaceAlt))
    } else {
        Brush.linearGradient(
            colors = listOf(
                palette.surfaceAlt,
                palette.surface.copy(alpha = 0.7f),
                palette.surfaceAlt
            ),
            start = Offset(offset * 400f, 0f),
            end = Offset((offset + 1f) * 400f, 120f)
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

@Composable
fun StillwaterEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val infinite = rememberInfiniteTransition(label = "empty_ripple")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "empty_phase"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Canvas(modifier = Modifier.size(84.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val p = if (reduceMotion) 0.45f else phase
            drawCircle(
                color = palette.primary.copy(alpha = (1f - p) * 0.4f),
                radius = size.minDimension * (0.22f + 0.26f * p),
                center = c,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = palette.primary.copy(alpha = 0.20f),
                radius = size.minDimension * 0.16f,
                center = c
            )
            drawCircle(
                color = palette.primary,
                radius = size.minDimension * 0.08f,
                center = c
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = palette.muted,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SparkleBadgeIcon(
    unlocked: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconContent: @Composable () -> Unit
) {
    val reduceMotion = StillwaterTokens.reduceMotion
    val infinite = rememberInfiniteTransition(label = "sparkle")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkle_pulse"
    )
    val popScale by animateFloatAsState(
        targetValue = if (unlocked) 1f else 0.9f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "badge_pop"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .scale(popScale)
    ) {
        if (unlocked && !reduceMotion) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val r = this.size.minDimension * 0.48f
                for (k in 0 until 6) {
                    val angle = (k * 60.0 + pulse * 18.0) * PI / 180.0
                    val px = cx + (cos(angle) * r).toFloat()
                    val py = cy + (sin(angle) * r).toFloat()
                    drawCircle(
                        color = tint.copy(alpha = 0.25f + 0.5f * pulse),
                        radius = (1.6f + 1.4f * pulse).dp.toPx(),
                        center = Offset(px, py)
                    )
                }
            }
        }
        iconContent()
    }
}

@Composable
fun HonestyNoticeCard(modifier: Modifier = Modifier) {
    val palette = StillwaterTokens.palette
    StillwaterCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = palette.surfaceAlt
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = "Honest limitation note",
                tint = palette.muted,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.honesty_notice),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )
        }
    }
}
