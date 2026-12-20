package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.BreathCircle
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.RulerScrubber
import com.example.ui.components.StateChip
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ==================== 1. APP BLOCK (SHUTTERS) ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShuttersScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }
    var durationMinutes by remember { mutableIntStateOf(60) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var strict by remember { mutableStateOf(false) }
    val shutterPresets = listOf(15, 30, 60, 120, 360, 720)

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("App Block") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg, titleContentColor = palette.onSurface, navigationIconContentColor = palette.onSurface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.activeShutters.isNotEmpty()) {
                item { Text("Active blocks", style = MaterialTheme.typography.titleMedium, color = palette.onSurface) }
                items(state.activeShutters, key = { it.id }) { session ->
                    val minsLeft = ((session.endAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1)
                    StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${session.note.ifBlank { "Blocked apps" }} · ${formatDurationLabel(minsLeft)} left",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.onSurface
                                )
                                Text(
                                    text = if (session.strict) "Strict — cannot be cancelled early" else "Flexible — 20s emergency pass available",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                            if (!session.strict) {
                                TextButton(onClick = { vm.cancelShutter(session) }) { Text("End") }
                            }
                        }
                    }
                }
            }

            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Block duration", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            StateChip(
                                active = true,
                                activeLabel = formatDurationLabel(durationMinutes.toLong()),
                                inactiveLabel = ""
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            shutterPresets.forEach { mins ->
                                FilterChip(
                                    selected = durationMinutes == mins,
                                    onClick = { durationMinutes = mins },
                                    label = { Text(if (mins >= 60) "${mins / 60}h" else "${mins}m") }
                                )
                            }
                            FilterChip(
                                selected = durationMinutes !in shutterPresets,
                                onClick = { showCustomDialog = true },
                                label = { Text("Custom Time") },
                                modifier = Modifier.testTag("shutter_custom_time")
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Strict mode", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                Text("No cancel button or emergency pass until timer finishes.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                            Switch(checked = strict, onCheckedChange = { strict = it })
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        CreamPrimaryButton(
                            text = "Block ${selectedPackages.size} selected app(s) (${formatDurationLabel(durationMinutes.toLong())})",
                            enabled = selectedPackages.isNotEmpty(),
                            onClick = {
                                vm.startShutter(selectedPackages.toList(), durationMinutes, strict)
                                selectedPackages = emptySet()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("start_shutter_button")
                        )
                    }
                }
            }

            item { Text("Choose apps to block", style = MaterialTheme.typography.titleMedium, color = palette.onSurface) }
            items(state.protectedApps, key = { it.packageName }) { app ->
                val checked = app.packageName in selectedPackages
                StillwaterCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        selectedPackages = if (checked) selectedPackages - app.packageName else selectedPackages + app.packageName
                    }
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.displayName, style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                            Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        CustomTimingDialog(
            title = "Custom App Block timing",
            showDays = false,
            initialTotalMinutes = durationMinutes.toLong(),
            maxMinutes = 24L * 60L,
            onDismiss = { showCustomDialog = false },
            onConfirm = { totalMin ->
                durationMinutes = totalMin.toInt().coerceIn(5, 24 * 60)
                showCustomDialog = false
            }
        )
    }
}

// ==================== 2. APP LIMITS (6-STEP WIZARD + MANAGER) ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DailyCapsScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val usageByPkg = remember(state.todayUsage) { state.todayUsage.associateBy { it.packageName } }
    var showWizard by remember { mutableStateOf(false) }

    // 6-step wizard state
    var wizardStep by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedPkgs by remember { mutableStateOf(setOf<String>()) }
    var limitMinutes by remember { mutableIntStateOf(30) }
    var warnAt80 by remember { mutableStateOf(true) }
    var behaviorAtLimit by remember { mutableStateOf("BLOCK") }
    var allowEmergencyBreak by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text(if (showWizard) "New App Limit · Step $wizardStep/6" else "App Limits") },
                navigationIcon = {
                    IconButton(onClick = { if (showWizard) showWizard = false else onBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg, titleContentColor = palette.onSurface, navigationIconContentColor = palette.onSurface)
            )
        }
    ) { padding ->
        if (showWizard) {
            val allCandidateApps = remember(state.protectedApps, state.installedApps) {
                val map = linkedMapOf<String, String>()
                state.protectedApps.forEach { map[it.packageName] = it.displayName }
                state.installedApps.forEach { map.putIfAbsent(it.packageName, it.label) }
                map.entries.map { it.key to it.value }.sortedBy { it.second }
            }
            val filtered = remember(allCandidateApps, searchQuery) {
                if (searchQuery.isBlank()) allCandidateApps
                else allCandidateApps.filter { it.second.contains(searchQuery, ignoreCase = true) }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    LinearProgressIndicator(
                        progress = { wizardStep / 6f },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        color = palette.primary,
                        trackColor = palette.surfaceAlt
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    when (wizardStep) {
                        1 -> {
                            Text("1. Choose apps to limit", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                placeholder = { Text("Search apps...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("${selectedPkgs.size} selected", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                items(filtered, key = { it.first }) { (pkg, name) ->
                                    val sel = pkg in selectedPkgs
                                    StillwaterCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { selectedPkgs = if (sel) selectedPkgs - pkg else selectedPkgs + pkg }
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = sel, onCheckedChange = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(name, style = MaterialTheme.typography.bodyLarge, color = palette.onSurface, modifier = Modifier.weight(1f))
                                            val mins = usageByPkg[pkg]?.totalMinutes ?: 0
                                            if (mins > 0) Text("${mins}m today", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            Text("2. Set daily minutes", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                            Spacer(modifier = Modifier.height(18.dp))
                            RulerScrubber(
                                value = limitMinutes,
                                minValue = 5,
                                maxValue = 180,
                                step = 5,
                                unitLabel = "min / day",
                                onValueChange = { limitMinutes = it }
                            )
                        }
                        3 -> {
                            Text("3. Gentle 80% warning", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                            Spacer(modifier = Modifier.height(12.dp))
                            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Notify at 80% used", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                        Text("Get a calm heads-up at ${(limitMinutes * 0.8f).toInt()} min before the app closes.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    }
                                    Switch(checked = warnAt80, onCheckedChange = { warnAt80 = it })
                                }
                            }
                        }
                        4 -> {
                            Text("4. Behaviour at 100% limit", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                            Spacer(modifier = Modifier.height(12.dp))
                            listOf(
                                "BLOCK" to "Block app until your new day starts",
                                "WARN_ONLY" to "Show gentle reminder only (no hard block)"
                            ).forEach { (code, desc) ->
                                StillwaterCard(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                    borderColor = if (behaviorAtLimit == code) palette.primary else palette.hairline,
                                    onClick = { behaviorAtLimit = code }
                                ) {
                                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(desc, style = MaterialTheme.typography.bodyLarge, color = palette.onSurface, modifier = Modifier.weight(1f))
                                        StateChip(active = behaviorAtLimit == code, activeLabel = "Selected", inactiveLabel = "")
                                    }
                                }
                            }
                        }
                        5 -> {
                            Text("5. Emergency breaks", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                            Spacer(modifier = Modifier.height(12.dp))
                            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Allow 20s emergency pass", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                        Text("If off, the app stays strictly locked until tomorrow.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    }
                                    Switch(checked = allowEmergencyBreak, onCheckedChange = { allowEmergencyBreak = it })
                                }
                            }
                        }
                        6 -> {
                            Text("6. Review & activate", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                            Spacer(modifier = Modifier.height(14.dp))
                            StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Apps: ${selectedPkgs.size} selected", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                    Text("Daily limit: $limitMinutes min / day", style = MaterialTheme.typography.bodyMedium, color = palette.primary)
                                    Text("80% warning: ${if (warnAt80) "On" else "Off"}", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    Text("At limit: ${if (behaviorAtLimit == "BLOCK") "Block until new day" else "Remind only"}", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    Text("Emergency break: ${if (allowEmergencyBreak) "Allowed (20s wait)" else "Disabled"}", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (wizardStep > 1) {
                        OutlinedButton(
                            onClick = { wizardStep-- },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(52.dp)
                        ) { Text("Back") }
                    }
                    CreamPrimaryButton(
                        text = if (wizardStep < 6) "Continue" else "Activate App Limit",
                        enabled = wizardStep != 1 || selectedPkgs.isNotEmpty(),
                        onClick = {
                            if (wizardStep < 6) {
                                wizardStep++
                            } else {
                                vm.applyAppLimitsWizard(selectedPkgs, limitMinutes, warnAt80, behaviorAtLimit, allowEmergencyBreak)
                                showWizard = false
                                wizardStep = 1
                                selectedPkgs = emptySet()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    val totalMin = state.todayScreenTimeMinutes
                    val capMin = state.settings.dailyScreenTimeCapMinutes.coerceAtLeast(30)
                    val ratio = (totalMin.toFloat() / capMin.toFloat()).coerceIn(0f, 1f)
                    StillwaterCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = palette.surfaceAlt,
                        borderColor = palette.primary.copy(alpha = 0.35f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Daily Screen Time Guard", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                    Text(
                                        text = "${totalMin / 60}h ${totalMin % 60}m used today of ${capMin / 60}h ${capMin % 60}m limit",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (totalMin >= capMin && state.settings.dailyScreenTimeCapEnabled) palette.danger else palette.muted
                                    )
                                }
                                Switch(
                                    checked = state.settings.dailyScreenTimeCapEnabled,
                                    onCheckedChange = { vm.setDailyScreenTimeCap(enabled = it) },
                                    modifier = Modifier.testTag("screen_time_guard_switch")
                                )
                            }
                            if (state.settings.dailyScreenTimeCapEnabled) {
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                    color = if (totalMin >= capMin) palette.danger else palette.primary,
                                    trackColor = palette.surface
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(60, 120, 180, 240, 300).forEach { mins ->
                                        FilterChip(
                                            selected = capMin == mins,
                                            onClick = { vm.setDailyScreenTimeCap(enabled = true, minutes = mins) },
                                            label = { Text("${mins / 60}h/day") }
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Pause non-essential apps over limit", style = MaterialTheme.typography.bodyMedium)
                                        Text("Keeps Calls, WhatsApp, Clock & Notes open.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    }
                                    Switch(
                                        checked = state.settings.dailyScreenTimeLockOverCap,
                                        onCheckedChange = { vm.setDailyScreenTimeCap(lockOverCap = it) }
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    CreamPrimaryButton(
                        text = "+ Set up new App Limit (6-step wizard)",
                        onClick = { wizardStep = 1; showWizard = true },
                        modifier = Modifier.fillMaxWidth().testTag("open_app_limits_wizard")
                    )
                }
                items(state.protectedApps, key = { it.packageName }) { app ->
                    val usedMin = usageByPkg[app.packageName]?.totalMinutes ?: 0
                    val cap = app.dailyCapMinutes
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.displayName, style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                    Text(
                                        text = if (cap > 0) "$usedMin / $cap min used today" else "No daily limit",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (cap > 0 && usedMin >= cap) palette.danger else palette.muted
                                    )
                                }
                                StateChip(active = cap > 0, activeLabel = "${cap}m", inactiveLabel = "Off")
                            }
                            if (cap > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { (usedMin.toFloat() / cap.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                    color = if (usedMin >= cap) palette.danger else palette.primary,
                                    trackColor = palette.surfaceAlt
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0, 15, 30, 60, 90).forEach { m ->
                                    FilterChip(
                                        selected = cap == m,
                                        onClick = { vm.setDailyCap(app, m) },
                                        label = { Text(if (m == 0) "Off" else "${m}m") }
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

// ==================== 3. 5 SECOND PAUSE (3-STEP WIZARD + SETTINGS + 60s TURN-OFF BREATH) ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BreathGateScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val usageByPkg = remember(state.todayUsage) { state.todayUsage.associateBy { it.packageName } }
    val opensByPkg = remember(state.pauseStatsToday) { state.pauseStatsToday.associate { it.pkg to it.opens } }

    var showWizard by remember { mutableStateOf(!state.settings.pauseWizardCompleted) }
    var wizardStep by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedPkgs by remember {
        mutableStateOf(state.protectedApps.filter { it.breathGateEnabled }.map { it.packageName }.toSet())
    }
    var draftSeconds by remember(state.settings.breathGateSeconds) { mutableIntStateOf(state.settings.breathGateSeconds) }
    var draftReminder by remember(state.settings.pauseReminderSentence) { mutableStateOf(state.settings.pauseReminderSentence) }

    // 60-second "Take a 1-Minute Breath" reflection dialog when turning OFF
    var showTurnOffBreathDialog by remember { mutableStateOf(false) }
    var turnOffCountdown by remember { mutableIntStateOf(60) }

    LaunchedEffect(showTurnOffBreathDialog) {
        if (showTurnOffBreathDialog) {
            turnOffCountdown = 60
            while (showTurnOffBreathDialog && turnOffCountdown > 0) {
                delay(1_000L)
                turnOffCountdown--
            }
        }
    }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text(if (showWizard) "5 Second Pause · Step $wizardStep/3" else "5 Second Pause") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg, titleContentColor = palette.onSurface, navigationIconContentColor = palette.onSurface)
            )
        }
    ) { padding ->
        if (showWizard) {
            val categorized = remember(state.protectedApps, state.installedApps, searchQuery) {
                val all = linkedMapOf<String, String>()
                state.protectedApps.forEach { all[it.packageName] = it.displayName }
                state.installedApps.forEach { all.putIfAbsent(it.packageName, it.label) }
                val filtered = all.entries.filter {
                    searchQuery.isBlank() || it.value.contains(searchQuery, ignoreCase = true)
                }
                fun cat(pkg: String, name: String): String {
                    val low = (pkg + name).lowercase()
                    return when {
                        listOf("instagram", "facebook", "tiktok", "musically", "trill", "twitter", "reddit", "snapchat", "threads").any { low.contains(it) } -> "Social Media"
                        listOf("whatsapp", "telegram", "discord", "messaging", "messenger", "signal", "slack").any { low.contains(it) } -> "Communication"
                        listOf("youtube", "netflix", "twitch", "spotify", "prime", "disney", "game").any { low.contains(it) } -> "Entertainment"
                        else -> "Other"
                    }
                }
                filtered.groupBy { cat(it.key, it.value) }
            }

            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    LinearProgressIndicator(
                        progress = { wizardStep / 3f },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        color = palette.primary,
                        trackColor = palette.surfaceAlt
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    when (wizardStep) {
                        1 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("1. Choose apps (${selectedPkgs.size} selected)", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                TextButton(onClick = {
                                    val allKeys = categorized.values.flatten().map { it.key }.toSet()
                                    selectedPkgs = if (selectedPkgs.containsAll(allKeys)) emptySet() else selectedPkgs + allKeys
                                }) { Text("Select all") }
                            }
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                placeholder = { Text("Search apps...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                listOf("Social Media", "Communication", "Entertainment", "Other").forEach { groupName ->
                                    val itemsInGroup = categorized[groupName].orEmpty()
                                    if (itemsInGroup.isNotEmpty()) {
                                        item(key = "cat_$groupName") {
                                            Text(groupName, style = MaterialTheme.typography.labelLarge, color = palette.primary, modifier = Modifier.padding(top = 6.dp))
                                        }
                                        items(itemsInGroup, key = { it.key }) { (pkg, label) ->
                                            val sel = pkg in selectedPkgs
                                            StillwaterCard(
                                                modifier = Modifier.fillMaxWidth(),
                                                onClick = { selectedPkgs = if (sel) selectedPkgs - pkg else selectedPkgs + pkg }
                                            ) {
                                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Checkbox(checked = sel, onCheckedChange = null)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.onSurface, modifier = Modifier.weight(1f))
                                                    val mins = usageByPkg[pkg]?.totalMinutes ?: 0
                                                    Text("${mins}m", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            Text("2. Pause settings", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Starting pause length", style = MaterialTheme.typography.labelLarge, color = palette.muted)
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3, 5, 10, 20, 30).forEach { s ->
                                    FilterChip(
                                        selected = draftSeconds == s,
                                        onClick = { draftSeconds = s },
                                        label = { Text("${s}s") }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Each repeat open on the same day adds +2 seconds (up to 30s), resetting cleanly tomorrow.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.primary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            OutlinedTextField(
                                value = draftReminder,
                                onValueChange = { draftReminder = it },
                                label = { Text("Reminder sentence") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        3 -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.primary, modifier = Modifier.size(56.dp))
                                Spacer(modifier = Modifier.height(14.dp))
                                Text("Ready to pause impulses", style = MaterialTheme.typography.headlineSmall, color = palette.onSurface)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${selectedPkgs.size} apps · starts at ${draftSeconds}s · \"$draftReminder\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.muted
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (wizardStep > 1) {
                        OutlinedButton(onClick = { wizardStep-- }, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(52.dp)) {
                            Text("Back")
                        }
                    }
                    CreamPrimaryButton(
                        text = if (wizardStep < 3) "Next" else "Enable 5 Second Pause",
                        onClick = {
                            if (wizardStep < 3) wizardStep++
                            else {
                                vm.completePauseWizard(selectedPkgs, draftSeconds, draftReminder)
                                showWizard = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("5 Second Pause", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                Text(
                                    text = "Base ${state.settings.breathGateSeconds}s · escalates +2s per repeat open (max 30s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                            Switch(
                                checked = state.settings.breathGateEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        vm.setBreathGateGlobal(true, state.settings.breathGateSeconds)
                                    } else {
                                        showTurnOffBreathDialog = true
                                    }
                                },
                                modifier = Modifier.testTag("five_second_pause_switch")
                            )
                        }
                    }
                }

                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Pause length", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3, 5, 10, 20, 30).forEach { s ->
                                    FilterChip(
                                        selected = state.settings.breathGateSeconds == s,
                                        onClick = { vm.setBreathGateGlobal(state.settings.breathGateEnabled, s) },
                                        label = { Text("${s}s") }
                                    )
                                }
                            }
                            Text(
                                text = "Repeat opens escalate automatically: opening the same app again today adds +2s (capped at 30s).",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                            OutlinedTextField(
                                value = draftReminder,
                                onValueChange = { draftReminder = it },
                                label = { Text("Reminder sentence") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { vm.setPauseReminderSentence(draftReminder) },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Save sentence") }
                                OutlinedButton(
                                    onClick = { wizardStep = 1; showWizard = true },
                                    shape = RoundedCornerShape(12.dp)
                                ) { Text("Setup wizard") }
                            }
                        }
                    }
                }

                item { Text("Paused apps", style = MaterialTheme.typography.titleMedium, color = palette.onSurface) }
                items(state.protectedApps, key = { it.packageName }) { app ->
                    val opens = opensByPkg[app.packageName] ?: 0
                    val nextSec = (state.settings.breathGateSeconds + opens * 2).coerceIn(3, 30)
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.displayName, style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                Text(
                                    text = if (opens > 0) "$opens open(s) today · next pause ${nextSec}s" else "Next pause ${state.settings.breathGateSeconds}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                            Switch(
                                checked = app.breathGateEnabled,
                                onCheckedChange = { vm.toggleAppBreathGate(app, it) }
                            )
                        }
                    }
                }
            }
        }
    }

    // 60-second "Take a 1-Minute Breath" reflection dialog when turning OFF 5 Second Pause
    if (showTurnOffBreathDialog) {
        AlertDialog(
            onDismissRequest = { showTurnOffBreathDialog = false },
            icon = { Icon(Icons.Rounded.SelfImprovement, contentDescription = null, tint = palette.primary) },
            title = { Text("Take a 1-Minute Breath") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    BreathCircle(totalSeconds = 60, remainingSeconds = turnOffCountdown, size = 156.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Before turning off 5 Second Pause, take one slow minute to decide if you really want automatic opens back.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                }
            },
            confirmButton = {
                CreamPrimaryButton(
                    text = "Keep 5s Pause Active",
                    onClick = { showTurnOffBreathDialog = false }
                )
            },
            dismissButton = {
                TextButton(
                    enabled = turnOffCountdown == 0,
                    onClick = {
                        vm.setBreathGateGlobal(false, state.settings.breathGateSeconds)
                        showTurnOffBreathDialog = false
                    }
                ) {
                    Text(
                        text = if (turnOffCountdown > 0) "Turn Off (${turnOffCountdown}s)" else "Turn Off",
                        color = if (turnOffCountdown == 0) palette.danger else palette.muted
                    )
                }
            }
        )
    }
}

// ==================== 4. SCROLL LIMIT ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScrollBudgetScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var advancedExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Scroll Limit") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg, titleContentColor = palette.onSurface, navigationIconContentColor = palette.onSurface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header card: "Scroll Limit is ON/OFF" + rules explanation
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.SwipeVertical, contentDescription = null, tint = palette.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.settings.scrollBudgetEnabled) "Scroll Limit is ON" else "Scroll Limit is OFF",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.onSurface
                                )
                                Text(
                                    text = "Breaks endless scrolling without locking your whole phone.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                            Switch(
                                checked = state.settings.scrollBudgetEnabled,
                                onCheckedChange = {
                                    vm.setScrollLimitGlobal(
                                        it,
                                        state.settings.scrollBudgetMinutes,
                                        state.settings.scrollBreakSeconds,
                                        state.settings.scrollResetSeconds
                                    )
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "• Only scrolling counts (reading/watching without scrolling adds at most 10s).\n" +
                                "• Reaching your limit starts a ${state.settings.scrollBreakSeconds}s break on that app only — other apps stay usable.\n" +
                                "• Leaving and returning won't skip the break. ${state.settings.scrollResetSeconds}s without scrolling resets the timer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                    }
                }
            }

            // "Break after" segmented 3 min / 5 min / 10 min
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Break after", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.bg,
                            border = BorderStroke(1.dp, palette.hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(4.dp)) {
                                listOf(3, 5, 10).forEach { mins ->
                                    val active = state.settings.scrollBudgetMinutes == mins
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) palette.primary else palette.bg)
                                            .clickable {
                                                vm.setScrollLimitGlobal(
                                                    state.settings.scrollBudgetEnabled,
                                                    mins,
                                                    state.settings.scrollBreakSeconds,
                                                    state.settings.scrollResetSeconds
                                                )
                                            }
                                            .padding(vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "$mins min",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (active) palette.ctaContent else palette.muted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Per-app rows with time pill + switch
            item { Text("Apps watched by Scroll Limit", style = MaterialTheme.typography.titleMedium, color = palette.onSurface) }
            items(state.protectedApps, key = { it.packageName }) { app ->
                val appMins = app.scrollBudgetMinutes.takeIf { it > 0 } ?: state.settings.scrollBudgetMinutes
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.displayName, style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                            Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = palette.surfaceAlt
                        ) {
                            Text(
                                text = "${appMins}m",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = app.scrollLimitEnabled,
                            onCheckedChange = { vm.toggleAppScrollLimit(app, it, appMins) }
                        )
                    }
                }
            }

            // Advanced section: custom 1-30m, break length, reset time
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { advancedExpanded = !advancedExpanded },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Advanced timing", style = MaterialTheme.typography.titleMedium, color = palette.onSurface, modifier = Modifier.weight(1f))
                            Icon(if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = palette.muted)
                        }
                        AnimatedVisibility(visible = advancedExpanded) {
                            Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Custom scroll limit: ${state.settings.scrollBudgetMinutes} min (1–30m)", style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                                Slider(
                                    value = state.settings.scrollBudgetMinutes.toFloat(),
                                    onValueChange = {
                                        vm.setScrollLimitGlobal(state.settings.scrollBudgetEnabled, it.roundToInt(), state.settings.scrollBreakSeconds, state.settings.scrollResetSeconds)
                                    },
                                    valueRange = 1f..30f
                                )
                                Text("Break length: ${state.settings.scrollBreakSeconds}s (10–120s)", style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                                Slider(
                                    value = state.settings.scrollBreakSeconds.toFloat(),
                                    onValueChange = {
                                        vm.setScrollLimitGlobal(state.settings.scrollBudgetEnabled, state.settings.scrollBudgetMinutes, it.roundToInt(), state.settings.scrollResetSeconds)
                                    },
                                    valueRange = 10f..120f
                                )
                                Text("Idle reset time: ${state.settings.scrollResetSeconds}s (30–180s)", style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                                Slider(
                                    value = state.settings.scrollResetSeconds.toFloat(),
                                    onValueChange = {
                                        vm.setScrollLimitGlobal(state.settings.scrollBudgetEnabled, state.settings.scrollBudgetMinutes, state.settings.scrollBreakSeconds, it.roundToInt())
                                    },
                                    valueRange = 30f..180f
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 5. NOTIFICATION BLOCKER (QUIET ALERTS) ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuietAlertsScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Notification Blocker") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg, titleContentColor = palette.onSurface, navigationIconContentColor = palette.onSurface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notification Blocker", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            Text("Quiet distracting alerts from chosen apps or during Study Mode.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Switch(checked = state.settings.quietAlertsEnabled, onCheckedChange = vm::setQuietAlerts)
                    }
                }
            }
            if (!state.health.notificationListenerEnabled) {
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.warning.copy(alpha = 0.14f)) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Enable Notification Access in system settings to cancel alerts automatically.", style = MaterialTheme.typography.bodySmall, color = palette.onSurface, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.container.permissions.openNotificationListenerSettings() }) { Text("Enable") }
                        }
                    }
                }
            }
            items(state.protectedApps, key = { it.packageName }) { app ->
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(app.displayName, style = MaterialTheme.typography.titleSmall, color = palette.onSurface, modifier = Modifier.weight(1f))
                        Switch(checked = app.quietAlertsEnabled, onCheckedChange = { vm.toggleAppQuietAlert(app, it) })
                    }
                }
            }
        }
    }
}
