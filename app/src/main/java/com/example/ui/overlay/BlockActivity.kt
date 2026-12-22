package com.example.ui.overlay

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.StillwaterApp
import com.example.data.db.TaskItem
import com.example.data.prefs.UserSettings
import com.example.service.BlockScreenMode
import com.example.service.RuntimeEngineState
import com.example.service.UsageMonitorService
import com.example.ui.components.BreathCircle
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.theme.StillwaterTheme
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.TaglineSerifItalicStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class BlockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        renderIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderIntent(intent)
    }

    private fun renderIntent(intent: Intent) {
        val container = StillwaterApp.from(this)
        val modeName = intent.getStringExtra(EXTRA_MODE) ?: BlockScreenMode.FEED_GUARD.name
        val mode = runCatching { BlockScreenMode.valueOf(modeName) }.getOrDefault(BlockScreenMode.FEED_GUARD)
        val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val surface = intent.getStringExtra(EXTRA_SURFACE).orEmpty()
        val headline = intent.getStringExtra(EXTRA_HEADLINE) ?: "Back to what you meant to do."
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE) ?: "Only this part is locked. Your chats stay open."
        val todayCount = intent.getIntExtra(EXTRA_TODAY_COUNT, 0)
        val canBorrow = intent.getBooleanExtra(EXTRA_CAN_BORROW, false)
        val borrowReason = intent.getStringExtra(EXTRA_BORROW_REASON).orEmpty()
        val countdown = intent.getIntExtra(EXTRA_COUNTDOWN_SEC, 5)
        val strict = intent.getBooleanExtra(EXTRA_STRICT, false)
        val lockSessionId = intent.getLongExtra(EXTRA_LOCK_SESSION_ID, 0L)

        setContent {
            val settings by container.settingsStore.settingsFlow.collectAsState(initial = UserSettings())
            val allTasks by container.repository.tasks.collectAsState(initial = emptyList())
            val todayKey = remember(settings.newDayHour) {
                container.repository.currentDateKey(settings.newDayHour)
            }
            val todayTasks = remember(allTasks, todayKey) {
                allTasks.filter { it.dateKey == todayKey }
            }
            StillwaterTheme(themeId = settings.themeId, userReduceMotion = settings.reduceMotion) {
                BlockOverlayContent(
                    mode = mode,
                    surface = surface,
                    headline = headline,
                    subtitle = subtitle,
                    todayBlockCount = todayCount,
                    canTakeBreak = canBorrow,
                    breakDisabledReason = borrowReason,
                    breakFrictionEnabled = settings.breakFrictionEnabled,
                    countdownSeconds = countdown,
                    strict = strict,
                    todayTasks = todayTasks,
                    onToggleTask = { task ->
                        container.appScope.launch {
                            container.repository.upsertTask(task.copy(completed = !task.completed))
                        }
                    },
                    onReturnToApp = {
                        // Dismiss overlay only so the user returns right back to their chats/safe screen inside the app!
                        finish()
                    },
                    onCloseApp = {
                        goHome()
                        finish()
                    },
                    onOpenDialer = {
                        val dial = Intent(Intent.ACTION_DIAL).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        runCatching { startActivity(dial) }
                        finish()
                    },
                    onContinueAfterBreath = {
                        RuntimeEngineState.markBreathGateCleared(pkg)
                        finish()
                    },
                    onGrantBreak = { minutes, reason ->
                        container.appScope.launch {
                            val (allowed, denyReason) = container.repository.canTakeBreak(minutes)
                            if (!allowed) {
                                RuntimeEngineState.emitShieldToast(denyReason)
                                return@launch
                            }
                            val (loan, snap) = container.repository.startBreakSession(minutes, pkg, reason)
                            com.example.service.BreakExpiryScheduler.schedule(
                                this@BlockActivity,
                                loan.id,
                                loan.endAtMs,
                                pkg
                            )
                            RuntimeEngineState.updateOnShortVideoFeed(true, pkg)
                            UsageMonitorService.start(this@BlockActivity)
                            container.overlayController.showOrUpdateLoanPill(
                                grantedSeconds = loan.grantedSeconds,
                                usedSeconds = 0,
                                isOnFeed = true,
                                packageName = pkg,
                                endAtMs = loan.endAtMs
                            )
                            RuntimeEngineState.emitShieldToast(
                                "Pause started: $minutes min non-stop · ${snap.creditsRemaining}/${snap.maxDailyCredits} credits left today"
                            )
                            finish()
                        }
                    },
                    onUseEmergencyPass = {
                        if (lockSessionId > 0L) {
                            container.appScope.launch {
                                container.repository.endLockSession(lockSessionId)
                            }
                        }
                        finish()
                    }
                )
            }
        }
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(home) }
    }

    companion object {
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_PACKAGE = "extra_package"
        const val EXTRA_SURFACE = "extra_surface"
        const val EXTRA_HEADLINE = "extra_headline"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_TODAY_COUNT = "extra_today_count"
        const val EXTRA_CAN_BORROW = "extra_can_borrow"
        const val EXTRA_BORROW_REASON = "extra_borrow_reason"
        const val EXTRA_COUNTDOWN_SEC = "extra_countdown_sec"
        const val EXTRA_STRICT = "extra_strict"
        const val EXTRA_LOCK_SESSION_ID = "extra_lock_session_id"
    }
}

private enum class BreakFrictionStep { IDLE, BREATHING, PICK_REASON }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockOverlayContent(
    mode: BlockScreenMode,
    surface: String,
    headline: String,
    subtitle: String,
    todayBlockCount: Int,
    canTakeBreak: Boolean,
    breakDisabledReason: String,
    breakFrictionEnabled: Boolean,
    countdownSeconds: Int,
    strict: Boolean,
    todayTasks: List<TaskItem>,
    onToggleTask: (TaskItem) -> Unit,
    onReturnToApp: () -> Unit,
    onCloseApp: () -> Unit,
    onOpenDialer: () -> Unit,
    onContinueAfterBreath: () -> Unit,
    onGrantBreak: (Int, String) -> Unit,
    onUseEmergencyPass: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val reduceMotion = StillwaterTokens.reduceMotion
    val scope = rememberCoroutineScope()

    BackHandler(enabled = true) {
        if (mode == BlockScreenMode.FEED_GUARD) onReturnToApp() else onCloseApp()
    }

    val words = remember(headline) { headline.split(" ") }
    var visibleWords by remember(headline) { mutableIntStateOf(if (reduceMotion) words.size else 0) }
    var buttonsVisible by remember { mutableStateOf(reduceMotion) }

    LaunchedEffect(headline, reduceMotion) {
        if (reduceMotion) {
            visibleWords = words.size
            buttonsVisible = true
        } else {
            for (i in 1..words.size) {
                visibleWords = i
                delay(80L)
            }
            delay(100L)
            buttonsVisible = true
        }
    }

    val shakeOffset = remember { Animatable(0f) }
    var rejectionNote by remember { mutableStateOf<String?>(null) }

    fun triggerGentleShake(message: String) {
        rejectionNote = message
        if (!reduceMotion) {
            scope.launch {
                shakeOffset.snapTo(0f)
                listOf(-14f, 14f, -10f, 10f, -5f, 0f).forEach { target ->
                    shakeOffset.animateTo(target, tween(45))
                }
            }
        }
    }

    var breakStep by remember { mutableStateOf(BreakFrictionStep.IDLE) }
    var requestedBreakMinutes by remember { mutableIntStateOf(5) }
    var breakBreathRemaining by remember { mutableIntStateOf(10) }

    var gateRemaining by remember(mode, countdownSeconds) {
        mutableIntStateOf(
            when (mode) {
                BlockScreenMode.BREATH_GATE -> countdownSeconds.coerceIn(3, 30)
                BlockScreenMode.SCROLL_BUDGET -> countdownSeconds.coerceAtLeast(10)
                else -> 0
            }
        )
    }

    var emergencyCountdown by remember { mutableIntStateOf(-1) }

    LaunchedEffect(breakStep) {
        if (breakStep == BreakFrictionStep.BREATHING) {
            breakBreathRemaining = 10
            while (breakBreathRemaining > 0) {
                delay(1_000L)
                breakBreathRemaining--
            }
            breakStep = BreakFrictionStep.PICK_REASON
        }
    }

    LaunchedEffect(mode, gateRemaining) {
        if ((mode == BlockScreenMode.BREATH_GATE || mode == BlockScreenMode.SCROLL_BUDGET) && gateRemaining > 0) {
            delay(1_000L)
            gateRemaining--
        }
    }

    LaunchedEffect(emergencyCountdown) {
        if (emergencyCountdown > 0) {
            delay(1_000L)
            emergencyCountdown--
        }
    }

    val gradientBrush = Brush.verticalGradient(
        colors = listOf(
            palette.bgGradientTop.copy(alpha = 0.98f),
            palette.bg.copy(alpha = 0.98f),
            palette.primary.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(gradientBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.hairline)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_koufocus_logo),
                        contentDescription = "KouFocus logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (todayBlockCount > 0) {
                            "KOUFOCUS · $todayBlockCount feeds stopped today"
                        } else {
                            "KOUFOCUS"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.onSurface
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                when {
                    breakStep == BreakFrictionStep.BREATHING -> {
                        Text(
                            text = "Take 10 quiet seconds first",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        BreathCircle(totalSeconds = 10, remainingSeconds = breakBreathRemaining)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "A brief pause separates habit from choice.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted,
                            textAlign = TextAlign.Center
                        )
                    }

                    breakStep == BreakFrictionStep.PICK_REASON -> {
                        Text(
                            text = "Why do you want a break right now?",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No judgment — helps Insights spot patterns.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        val reasons = listOf(
                            "Bored",
                            "Taking a break",
                            "Looking for something specific",
                            "Habit"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            reasons.forEach { reason ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onGrantBreak(requestedBreakMinutes, reason) },
                                    label = {
                                        Text(
                                            text = reason,
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(vertical = 6.dp)
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("loan_reason_${reason.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }

                    mode == BlockScreenMode.BREATH_GATE || mode == BlockScreenMode.SCROLL_BUDGET -> {
                        Text(
                            text = words.take(visibleWords).joinToString(" "),
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        BreathCircle(
                            totalSeconds = if (mode == BlockScreenMode.SCROLL_BUDGET) countdownSeconds.coerceAtLeast(10) else countdownSeconds.coerceIn(3, 30),
                            remainingSeconds = gateRemaining
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted,
                            textAlign = TextAlign.Center
                        )
                    }

                    else -> {
                        Text(
                            text = words.take(visibleWords).joinToString(" "),
                            style = TaglineSerifItalicStyle.copy(fontSize = MaterialTheme.typography.displayMedium.fontSize, lineHeight = MaterialTheme.typography.displayMedium.lineHeight),
                            color = palette.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        if (rejectionNote != null) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.warning.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = rejectionNote.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Live To-Do Progress Card (shows what is completed vs what is still not completed!)
                if (todayTasks.isNotEmpty() && breakStep == BreakFrictionStep.IDLE) {
                    Spacer(modifier = Modifier.height(18.dp))
                    TodayTodoOverlayCard(
                        tasks = todayTasks,
                        onToggleTask = onToggleTask
                    )
                }
            }

            AnimatedVisibility(
                visible = buttonsVisible,
                enter = fadeIn(tween(240)) + slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it / 2 }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when {
                        breakStep != BreakFrictionStep.IDLE -> {
                            OutlinedButton(
                                onClick = {
                                    breakStep = BreakFrictionStep.IDLE
                                    onCloseApp()
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("block_never_mind_button")
                            ) {
                                Text("Never mind, close feed")
                            }
                        }

                        mode == BlockScreenMode.BREATH_GATE -> {
                            CreamPrimaryButton(
                                text = "Close app",
                                onClick = onCloseApp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("breath_never_mind_button")
                            )
                            OutlinedButton(
                                onClick = {
                                    if (gateRemaining == 0) onContinueAfterBreath()
                                    else triggerGentleShake("Finish the ${gateRemaining}s pause first.")
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("breath_continue_button")
                            ) {
                                Text(if (gateRemaining == 0) "Continue to app" else "Wait ${gateRemaining}s…")
                            }
                        }

                        mode == BlockScreenMode.SCROLL_BUDGET -> {
                            CreamPrimaryButton(
                                text = "Go Home (other apps stay usable)",
                                onClick = onCloseApp,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (gateRemaining == 0) {
                                TextButton(onClick = onContinueAfterBreath) {
                                    Text("Return to app", color = palette.primary)
                                }
                            } else {
                                Text(
                                    text = "Break ends in ${gateRemaining}s",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.muted
                                )
                            }
                        }

                        mode == BlockScreenMode.FEED_GUARD -> {
                            CreamPrimaryButton(
                                text = "Return to app (Chats stay open)",
                                onClick = onReturnToApp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("block_return_to_app_button")
                            )

                            if (!strict) {
                                if (canTakeBreak) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        listOf(5, 10).forEach { mins ->
                                            OutlinedButton(
                                                onClick = {
                                                    requestedBreakMinutes = mins
                                                    if (breakFrictionEnabled) {
                                                        breakStep = BreakFrictionStep.BREATHING
                                                    } else {
                                                        onGrantBreak(mins, "Taking a break")
                                                    }
                                                },
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(52.dp)
                                                    .testTag("block_borrow_loan_${mins}m_button")
                                            ) {
                                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Pause ${mins}m")
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            triggerGentleShake(
                                                breakDisabledReason.ifBlank { "Breaks are paused right now." }
                                            )
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("block_borrow_loan_button")
                                    ) {
                                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(breakDisabledReason.ifBlank { "Pause unavailable" })
                                    }
                                }
                            } else {
                                Text(
                                    text = "Strict Lock ON · ${surface.ifBlank { "This part" }} is strictly blocked",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.primary
                                )
                            }

                            TextButton(
                                onClick = onCloseApp,
                                modifier = Modifier.testTag("block_close_app_button")
                            ) {
                                Text("Go to Home screen", color = palette.muted)
                            }
                        }

                        mode == BlockScreenMode.KOUSTAV_STRICT -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.danger.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = palette.danger,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "VOICE CALLS ONLY · Messages & all apps locked",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.onSurface
                                    )
                                }
                            }
                            CreamPrimaryButton(
                                text = "Open Phone Dialer (Voice Calls)",
                                leadingIcon = Icons.Rounded.Call,
                                onClick = onOpenDialer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("koustav_strict_open_dialer_button")
                            )
                            OutlinedButton(
                                onClick = onCloseApp,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("block_close_app_button")
                            ) {
                                Text("Go to Home screen")
                            }
                        }

                        else -> {
                            CreamPrimaryButton(
                                text = "Close app",
                                leadingIcon = Icons.Rounded.Close,
                                onClick = onCloseApp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("block_close_app_button")
                            )

                            if ((mode == BlockScreenMode.SHUTTER || mode == BlockScreenMode.DAILY_CAP) && !strict) {
                                if (emergencyCountdown < 0) {
                                    TextButton(
                                        onClick = { emergencyCountdown = 20 },
                                        modifier = Modifier.testTag("shutter_emergency_pass_button")
                                    ) {
                                        Text("Use emergency pass (20s wait)", color = palette.muted)
                                    }
                                } else if (emergencyCountdown > 0) {
                                    Text(
                                        text = "Confirming emergency pass in ${emergencyCountdown}s…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.warning
                                    )
                                } else {
                                    OutlinedButton(
                                        onClick = onUseEmergencyPass,
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text("Confirm emergency pass")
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
private fun TodayTodoOverlayCard(
    tasks: List<TaskItem>,
    onToggleTask: (TaskItem) -> Unit
) {
    val palette = StillwaterTokens.palette
    val doneCount = tasks.count { it.completed }
    val pendingCount = tasks.size - doneCount
    val displayTasks = remember(tasks) {
        (tasks.filter { !it.completed } + tasks.filter { it.completed }).take(4)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, palette.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overlay_todo_reminder_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Today's To-Do",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSurface
                )
                Text(
                    text = "$doneCount done · $pendingCount left",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (pendingCount == 0) palette.success else palette.primary
                )
            }
            displayTasks.forEach { task ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleTask(task) }
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (task.completed) "Completed" else "Not completed",
                        tint = if (task.completed) palette.success else palette.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodySmall.copy(
                            textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (task.completed) palette.muted else palette.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (task.completed) "Done" else "Left",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (task.completed) palette.success else palette.warning
                    )
                }
            }
            if (tasks.size > 4) {
                Text(
                    text = "+${tasks.size - 4} more task(s) in Study → To-do",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted
                )
            }
        }
    }
}
