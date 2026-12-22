package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.BreathCircle
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.ReelLoanBar
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.TabularTimerStyle
import kotlinx.coroutines.delay

private enum class SheetTab { TAKE_BREAK, TURN_OFF }
private enum class SheetFrictionStep { NONE, BREATHING, REASON }

/**
 * Sentinel Feed Guard Bottom Sheet:
 * - Animated sliding segmented control: [Take a Break] [Turn Off]
 * - Take a Break: remaining daily allowance chip, huge "5 min" value, 1m / 5m / 10m / Custom chips,
 *   cream CTA "Pause for X Minutes", optional 10s breathing + reason friction.
 * - Turn Off: Keyholder instant code (or Add contact / Share invite) OR escalating N-minute wait
 *   (5 -> 10 -> 15..30 min) with live countdown that keeps screen on and RESETS if user leaves app.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedGuardControlSheet(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onOpenKeyholder: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember { mutableStateOf(if (initialTab == 1) SheetTab.TURN_OFF else SheetTab.TAKE_BREAK) }
    var chosenMinutes by remember { mutableIntStateOf(5) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var customMinInput by remember { mutableStateOf("15") }

    // Break friction step
    var frictionStep by remember { mutableStateOf(SheetFrictionStep.NONE) }
    var breathRemaining by remember { mutableIntStateOf(10) }

    // Turn off via Keyholder
    var keyholderCode by remember { mutableStateOf("") }
    var keyholderError by remember { mutableStateOf<String?>(null) }

    // Turn off via Escalating Wait Timer
    val waitMinutes = state.nextTurnOffWaitMinutes
    var showWaitConfirmDialog by remember { mutableStateOf(false) }
    var waitTimerActive by remember { mutableStateOf(false) }
    var waitRemainingSec by remember(waitMinutes) { mutableIntStateOf(waitMinutes * 60) }
    var waitResetNotice by remember { mutableStateOf<String?>(null) }

    val lockedByCommitOrLockdown = state.activePledge != null ||
        state.activeLockdown != null ||
        state.activeKoustavStrict != null
    val activeBreak = state.activeReelLoan?.takeIf { it.active }
    val breakBlockedReason = when {
        state.activeKoustavStrict != null -> "Disabled during Koustav Strict Mode"
        state.activePledge != null && state.isPledged("FEED_GUARD") -> "Breaks locked during active Commit"
        state.activeLockdown != null -> "Breaks disabled during Lockdown"
        state.activePhoneLock != null -> "Breaks disabled during Lock My Phone"
        state.settings.activeDeepSession?.isRunning == true -> "Breaks disabled during Study Mode"
        !state.hasBreakCreditsToday -> "0/${state.maxDailyBreakCredits} pause credits left today · Resets at ${state.settings.newDayHour}:00 AM"
        state.settings.dailyBreakAllowanceMinutes <= 0 -> "Daily Feed Limit is 0 min/day"
        state.remainingBreakMinutes < chosenMinutes && !state.settings.borrowFromTomorrowEnabled ->
            "Only ${state.remainingBreakMinutes}m left in today's allowance"
        else -> null
    }

    // Keep screen on & reset countdown if user leaves app during Turn-Off wait timer!
    DisposableEffect(waitTimerActive, lifecycleOwner) {
        val window = (context as? Activity)?.window
        if (waitTimerActive) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val obs = LifecycleEventObserver { _, event ->
            if (waitTimerActive && (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP)) {
                waitTimerActive = false
                waitRemainingSec = waitMinutes * 60
                waitResetNotice = "Timer reset because you left Stillwater."
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            lifecycleOwner.lifecycle.removeObserver(obs)
        }
    }

    LaunchedEffect(waitTimerActive) {
        if (waitTimerActive) {
            waitResetNotice = null
            while (waitTimerActive && waitRemainingSec > 0) {
                delay(1_000L)
                waitRemainingSec--
            }
            if (waitTimerActive && waitRemainingSec <= 0) {
                waitTimerActive = false
                vm.completeTurnOffFeedGuardAfterWait(waitMinutes)
                onDismiss()
            }
        }
    }

    LaunchedEffect(frictionStep) {
        if (frictionStep == SheetFrictionStep.BREATHING) {
            breathRemaining = 10
            while (breathRemaining > 0) {
                delay(1_000L)
                breathRemaining--
            }
            frictionStep = SheetFrictionStep.REASON
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (waitTimerActive) {
                waitTimerActive = false
                waitRemainingSec = waitMinutes * 60
            }
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Sliding segmented control: [Take a Break] [Turn Off]
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.bg,
                border = BorderStroke(1.dp, palette.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    listOf(
                        SheetTab.TAKE_BREAK to "Take a Break",
                        SheetTab.TURN_OFF to "Turn Off"
                    ).forEach { (tab, label) ->
                        val active = selectedTab == tab
                        val bg by animateColorAsState(
                            targetValue = if (active) palette.surfaceAlt else palette.bg,
                            animationSpec = tween(200),
                            label = "seg_${tab.name}"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (active) palette.onSurface else palette.muted,
                            animationSpec = tween(200),
                            label = "seg_fg_${tab.name}"
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .clickable {
                                    if (!waitTimerActive) {
                                        selectedTab = tab
                                        frictionStep = SheetFrictionStep.NONE
                                    }
                                }
                                .padding(vertical = 11.dp)
                                .testTag("sheet_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = fg
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            when {
                // Break friction: 10s quiet breath
                frictionStep == SheetFrictionStep.BREATHING -> {
                    Text(
                        text = "Take 10 quiet seconds first",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.onSurface
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    BreathCircle(totalSeconds = 10, remainingSeconds = breathRemaining, size = 180.dp)
                    Spacer(modifier = Modifier.height(14.dp))
                    TextButton(onClick = { frictionStep = SheetFrictionStep.NONE }) {
                        Text("Never mind, keep Feed Guard on", color = palette.primary)
                    }
                }

                // Break friction: Reason check-in
                frictionStep == SheetFrictionStep.REASON -> {
                    Text(
                        text = "Why do you want this ${chosenMinutes}m break?",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Logged locally for your Insights patterns.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf("Bored", "Taking a break", "Looking for something specific", "Habit").forEach { reason ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    vm.takeFeedGuardBreak(chosenMinutes, reason)
                                    onDismiss()
                                },
                                label = { Text(reason) },
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(onClick = { frictionStep = SheetFrictionStep.NONE }) {
                        Text("Cancel", color = palette.muted)
                    }
                }

                // TAB 1: TAKE A BREAK
                selectedTab == SheetTab.TAKE_BREAK -> {
                    if (activeBreak != null) {
                        StillwaterCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = palette.surfaceAlt,
                            borderColor = palette.primary.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Feed Guard is currently PAUSED",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.primary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                ReelLoanBar(
                                    grantedSeconds = activeBreak.grantedSeconds,
                                    usedSeconds = activeBreak.usedSeconds,
                                    isRunningOnFeed = true,
                                    endAtMs = activeBreak.endAtMs
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        vm.endActiveBreakEarly()
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("sheet_end_pause_early")
                                ) {
                                    Text("End Pause & Resume Feed Guard Now")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = palette.primary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "${state.remainingBreakMinutes}m left today",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (state.hasBreakCreditsToday) {
                                palette.accent.copy(alpha = 0.16f)
                            } else {
                                palette.danger.copy(alpha = 0.16f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (state.hasBreakCreditsToday) palette.accent.copy(alpha = 0.4f) else palette.danger.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.testTag("sheet_break_credits_badge")
                        ) {
                            val pips = buildString {
                                repeat(state.creditsRemainingToday) { append("● ") }
                                repeat(state.maxDailyBreakCredits - state.creditsRemainingToday) { append("○ ") }
                            }.trim()
                            Text(
                                text = "$pips  ${state.creditsRemainingToday}/${state.maxDailyBreakCredits} credits",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (state.hasBreakCreditsToday) palette.onSurface else palette.danger,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        if (state.totalDebtMinutes > 0) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = palette.warning.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "You owe ${state.totalDebtMinutes} min",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.warning,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "$chosenMinutes min",
                        style = TabularTimerStyle.copy(fontSize = 46.sp, fontWeight = FontWeight.Bold),
                        color = palette.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Opens Instagram Reels & YouTube Shorts, then auto-resumes at 0",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Chips: 1m / 5m / 10m / Custom
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(1, 5, 10).forEach { min ->
                            FilterChip(
                                selected = chosenMinutes == min,
                                onClick = { chosenMinutes = min },
                                label = { Text("${min}m") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("break_chip_${min}m")
                            )
                        }
                        FilterChip(
                            selected = chosenMinutes !in listOf(1, 5, 10),
                            onClick = {
                                customMinInput = chosenMinutes.toString()
                                showCustomDialog = true
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(if (chosenMinutes !in listOf(1, 5, 10)) "${chosenMinutes}m" else "Custom")
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("break_chip_custom")
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    if (breakBlockedReason != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.warning.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Text(
                                    text = breakBlockedReason,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.warning,
                                    textAlign = TextAlign.Center
                                )
                                if (state.settings.dailyBreakAllowanceMinutes < chosenMinutes ||
                                    state.remainingBreakMinutes < chosenMinutes
                                ) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (state.remainingBreakMinutes in 1 until chosenMinutes) {
                                            TextButton(
                                                onClick = { chosenMinutes = state.remainingBreakMinutes }
                                            ) {
                                                Text("Use ${state.remainingBreakMinutes}m left", color = palette.primary)
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                val target = (state.settings.dailyBreakAllowanceMinutes + chosenMinutes).coerceIn(30, 180)
                                                vm.setDailyBreakAllowance(target)
                                            }
                                        ) {
                                            Text("Raise daily limit", color = palette.primary)
                                        }
                                        if (!state.settings.borrowFromTomorrowEnabled && state.settings.dailyBreakAllowanceMinutes > 0) {
                                            TextButton(
                                                onClick = { vm.setBorrowFromTomorrow(true) }
                                            ) {
                                                Text("Allow borrow", color = palette.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    CreamPrimaryButton(
                        text = if (state.settings.breakFrictionEnabled) {
                            "Pause for $chosenMinutes ${if (chosenMinutes == 1) "Minute" else "Minutes"} (10s check-in)"
                        } else {
                            "Pause for $chosenMinutes ${if (chosenMinutes == 1) "Minute" else "Minutes"}"
                        },
                        enabled = breakBlockedReason == null,
                        onClick = {
                            if (state.settings.breakFrictionEnabled) {
                                frictionStep = SheetFrictionStep.BREATHING
                            } else {
                                vm.takeFeedGuardBreak(chosenMinutes, "Taking a break")
                                onDismiss()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pause_feed_guard_cta")
                    )
                }

                // TAB 2: TURN OFF
                selectedTab == SheetTab.TURN_OFF -> {
                    Text(
                        text = "For your safety, choose how you want to turn off Feed Guard completely.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    if (lockedByCommitOrLockdown) {
                        StillwaterCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = palette.danger.copy(alpha = 0.12f),
                            borderColor = palette.danger.copy(alpha = 0.35f)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.danger)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Turn Off is locked while an active Commit or Lockdown is running.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.onSurface
                                )
                            }
                        }
                    } else if (waitTimerActive) {
                        // Live Turn-Off Countdown
                        val mm = waitRemainingSec / 60
                        val ss = waitRemainingSec % 60
                        StillwaterCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = palette.surfaceAlt
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Rounded.HourglassTop,
                                    contentDescription = null,
                                    tint = palette.warning,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = String.format("%02d:%02d", mm, ss),
                                    style = TabularTimerStyle.copy(fontSize = 44.sp, fontWeight = FontWeight.Bold),
                                    color = palette.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Stay on this screen. Leaving Stillwater or closing this sheet resets the timer.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                CreamPrimaryButton(
                                    text = "Keep Protection On",
                                    onClick = {
                                        waitTimerActive = false
                                        waitRemainingSec = waitMinutes * 60
                                        onDismiss()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else {
                        if (waitResetNotice != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.warning.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = waitResetNotice.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.warning,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // Option 1: Keyholder · Instant
                        StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.primary)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Keyholder · Instant",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.onSurface
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                if (state.keyholder != null) {
                                    Text(
                                        text = "Ask ${state.keyholder.contactName} for today's 6-digit unlock code.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedTextField(
                                        value = keyholderCode,
                                        onValueChange = { keyholderCode = it.take(6); keyholderError = null },
                                        label = { Text("6-digit code") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (keyholderError != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(keyholderError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = palette.danger)
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            if (vm.tryTurnOffFeedGuardWithKeyholder(keyholderCode)) {
                                                onDismiss()
                                            } else {
                                                keyholderError = "Code didn't match. Check with ${state.keyholder.contactName}."
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Turn off with Keyholder code")
                                    }
                                } else {
                                    Text(
                                        text = "You don't have a Keyholder yet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onDismiss(); onOpenKeyholder() },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Add contact")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        "Be my Stillwater Keyholder! I'm setting up a shared unlock code so I pause before turning off distraction blocks."
                                                    )
                                                }
                                                runCatching { context.startActivity(Intent.createChooser(share, "Share Keyholder invite")) }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Share invite")
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Option 2: N minutes wait to turn off · Without a Keyholder
                        StillwaterCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = palette.surfaceAlt,
                            onClick = { showWaitConfirmDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = palette.warning)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$waitMinutes minutes wait to turn off",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.onSurface
                                    )
                                    Text(
                                        text = "Without a Keyholder · Escalates 5 → 10 → 15..30 min",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Custom Break Minutes Dialog
    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text("Custom break length") },
            text = {
                OutlinedTextField(
                    value = customMinInput,
                    onValueChange = { customMinInput = it.filter(Char::isDigit).take(3) },
                    label = { Text("Minutes (1 – 180)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val v = customMinInput.toIntOrNull()?.coerceIn(1, 180) ?: 5
                    chosenMinutes = v
                    showCustomDialog = false
                }) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Escalating Wait Confirmation Dialog
    if (showWaitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showWaitConfirmDialog = false },
            icon = { Icon(Icons.Rounded.Shield, contentDescription = null, tint = palette.warning) },
            title = { Text("Wait $waitMinutes minutes to turn off?") },
            text = {
                Text(
                    "Each unkeyed turn-off increases the wait time (5 → 10 → 15 → 20 → 25 → 30 min) and resets back to 5 min after 7 days without turning off.\n\n" +
                        "Leaving the app or closing this popup will immediately reset the timer."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showWaitConfirmDialog = false
                    waitRemainingSec = waitMinutes * 60
                    waitTimerActive = true
                }) { Text("OK, start $waitMinutes minutes timer") }
            },
            dismissButton = {
                TextButton(onClick = { showWaitConfirmDialog = false }) { Text("Go back") }
            }
        )
    }
}
