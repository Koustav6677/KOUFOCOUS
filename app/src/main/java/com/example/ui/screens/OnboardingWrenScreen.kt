package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.SentinelBackdrop
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class WrenChatBubble(val fromWren: Boolean, val text: String)

/**
 * Offline, scripted Wren onboarding chat:
 * - Typing-dots indicator, bubble pop-in, quick-reply chips sliding in
 * - Asks name, biggest phone problem, what happens when studying, hours/day
 * - Displays personalised calm result + animated setup progress ring -> Permissions screen
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWrenScreen(
    onProceedToPermissions: (name: String, problem: String, studyHabit: String, hours: String) -> Unit
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val bubbles = remember { mutableStateListOf<WrenChatBubble>() }
    var step by remember { mutableIntStateOf(0) } // 0=name, 1=problem, 2=study, 3=hours, 4=result
    var typing by remember { mutableStateOf(true) }

    var name by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var studyHabit by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("") }

    fun pushWren(text: String, nextStep: Int) {
        scope.launch {
            typing = true
            delay(if (reduceMotion) 80L else 620L)
            typing = false
            bubbles.add(WrenChatBubble(true, text))
            step = nextStep
            delay(60L)
            listState.animateScrollToItem(bubbles.size)
        }
    }

    LaunchedEffect(Unit) {
        delay(if (reduceMotion) 50L else 420L)
        typing = false
        bubbles.add(
            WrenChatBubble(
                true,
                "Welcome to KouFocus. Everything here stays 100% local on your phone, with no accounts or guilt. What should I call you?"
            )
        )
    }

    val problemOptions = listOf(
        "Endless Shorts & Reels",
        "Late-night scrolling",
        "Checking phone mid-work",
        "Opening apps on autopilot"
    )
    val studyOptions = listOf(
        "I unlock to check one thing and lose 40 min",
        "Notifications pull me away",
        "I switch to short videos on breaks",
        "I lose track of my study hours"
    )
    val hoursOptions = listOf("2–3 hrs/day", "4–5 hrs/day", "6–7 hrs/day", "8+ hrs/day")

    SentinelBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
        // Header with Wren avatar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_koufocus_logo),
                contentDescription = "KouFocus logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("KOUFOCUS", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = palette.onSurface)
                Text("Block distractions • Achieve more.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
            }
            Text(
                text = "${(step.coerceAtMost(4) * 25)}%",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = palette.primary
            )
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(bubbles) { bubble ->
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.94f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (bubble.fromWren) Arrangement.Start else Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 20.dp,
                                topEnd = 20.dp,
                                bottomStart = if (bubble.fromWren) 6.dp else 20.dp,
                                bottomEnd = if (bubble.fromWren) 20.dp else 6.dp
                            ),
                            color = if (bubble.fromWren) palette.surface else palette.primary,
                            modifier = Modifier.fillMaxWidth(0.84f)
                        ) {
                            Text(
                                text = bubble.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (bubble.fromWren) palette.onSurface else androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }

            if (typing) {
                item {
                    TypingDotsIndicator()
                }
            }

            if (step == 4 && !typing) {
                item {
                    PersonalisedSummaryCard(
                        name = name,
                        problem = problem,
                        hours = hours,
                        onContinue = { onProceedToPermissions(name, problem, studyHabit, hours) }
                    )
                }
            }
        }

        // Bottom input or quick-reply chips
        if (!typing && step < 4) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(220)) + slideInVertically { it / 2 }
            ) {
                Surface(
                    color = palette.surface,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        when (step) {
                            0 -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = nameInput,
                                        onValueChange = { nameInput = it },
                                        placeholder = { Text("Your first name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("onboarding_name_input")
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    IconButton(
                                        onClick = {
                                            val chosen = nameInput.trim().ifBlank { "Friend" }
                                            name = chosen
                                            bubbles.add(WrenChatBubble(false, chosen))
                                            pushWren(
                                                "Nice to meet you, $chosen. What feels like the biggest phone pull for you right now?",
                                                nextStep = 1
                                            )
                                        },
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(palette.primary)
                                            .testTag("onboarding_name_submit")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = "Send name",
                                            tint = androidx.compose.ui.graphics.Color.White
                                        )
                                    }
                                }
                            }

                            1 -> {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    problemOptions.forEach { option ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                problem = option
                                                bubbles.add(WrenChatBubble(false, option))
                                                pushWren(
                                                    "That makes total sense — those feeds are designed to keep thumbs moving. What usually happens when you try to study or do deep work?",
                                                    nextStep = 2
                                                )
                                            },
                                            label = { Text(option) },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.testTag("onboarding_problem_chip")
                                        )
                                    }
                                }
                            }

                            2 -> {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    studyOptions.forEach { option ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                studyHabit = option
                                                bubbles.add(WrenChatBubble(false, option))
                                                pushWren(
                                                    "Last quick question: roughly how many hours a day are you on your phone right now?",
                                                    nextStep = 3
                                                )
                                            },
                                            label = { Text(option) },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.testTag("onboarding_study_chip")
                                        )
                                    }
                                }
                            }

                            3 -> {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    hoursOptions.forEach { option ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                hours = option
                                                bubbles.add(WrenChatBubble(false, option))
                                                pushWren(
                                                    "Thank you, $name. I've tuned KouFocus with Feed Guard (WhatsApp & Instagram chats stay open while Shorts & Reels stay locked), a 30-min Daily Break Allowance, and To-Do Scroll Reminders.",
                                                    nextStep = 4
                                                )
                                            },
                                            label = { Text(option) },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.testTag("onboarding_hours_chip")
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
    }
}

@Composable
private fun TypingDotsIndicator() {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val infinite = rememberInfiniteTransition(label = "wren_typing")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Restart),
        label = "dots"
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            for (i in 0..2) {
                val active = !reduceMotion && phase.toInt() == i
                Box(
                    modifier = Modifier
                        .size(if (active) 9.dp else 7.dp)
                        .clip(CircleShape)
                        .background(if (active) palette.primary else palette.muted.copy(alpha = 0.4f))
                )
            }
        }
    }
}

@Composable
private fun PersonalisedSummaryCard(
    name: String,
    problem: String,
    hours: String,
    onContinue: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    var swept by remember { mutableStateOf(reduceMotion) }
    var setupDone by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) {
        swept = true
        if (!reduceMotion) {
            delay(1050L)
            setupDone = true
        }
    }

    val progress by animateFloatAsState(
        targetValue = if (swept) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else 1000, easing = FastOutSlowInEasing),
        label = "setup_ring"
    )

    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(116.dp)) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val stroke = 10.dp.toPx()
                    val inset = stroke
                    val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                    drawArc(
                        color = palette.surfaceAlt,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = palette.primary,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = if (setupDone) "Ready" else "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = palette.primary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (setupDone) "$name's KouFocus Plan" else "Setting things up…",
                style = MaterialTheme.typography.headlineSmall,
                color = palette.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Focus area: $problem • Starting from $hours.\nNext, let's enable the local permissions KouFocus needs.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted
            )
            Spacer(modifier = Modifier.height(16.dp))
            CreamPrimaryButton(
                text = "Set up permissions",
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_continue_permissions")
            )
        }
    }
}
