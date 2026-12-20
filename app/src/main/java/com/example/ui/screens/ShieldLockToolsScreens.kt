package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.Routine
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.BreathCircle
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.HonestyNoticeCard
import com.example.ui.components.StateChip
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.TabularTimerStyle
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private fun formatMinOfDay(min: Int): String {
    val h24 = (min / 60) % 24
    val m = min % 60
    val ampm = if (h24 < 12) "AM" else "PM"
    val h12 = when {
        h24 == 0 -> 12
        h24 > 12 -> h24 - 12
        else -> h24
    }
    return String.format("%d:%02d %s", h12, m, ampm)
}

private fun formatEpochTime(epochMs: Long): String {
    val fmt = DateTimeFormatter.ofPattern("h:mm a").withZone(ZoneId.systemDefault())
    return fmt.format(Instant.ofEpochMilli(epochMs))
}

// ==================== 1. SCHEDULE BLOCKER (24H TIMELINE + ONCE & REPEAT + PRESETS) ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoutinesScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit,
    onOpenLockPhone: () -> Unit = {}
) {
    val palette = StillwaterTokens.palette
    var showEditor by remember { mutableStateOf(false) }
    var editorTab by remember { mutableIntStateOf(0) } // 0 = Once, 1 = Repeat

    // Once editor state
    var onceStartInMin by remember { mutableIntStateOf(10) }
    var onceLockForMin by remember { mutableIntStateOf(60) }

    // Repeat editor state
    var repeatName by remember { mutableStateOf("Evening Calm") }
    var repeatStartMin by remember { mutableIntStateOf(22 * 60) }
    var repeatEndMin by remember { mutableIntStateOf(7 * 60) }
    var repeatDaysMask by remember { mutableIntStateOf(0b1111111) }
    var repeatFeedGuard by remember { mutableStateOf(true) }
    var repeatPhoneLock by remember { mutableStateOf(false) }

    val enabledSchedules = remember(state.routines) { state.routines.filter { it.enabled } }
    val now = LocalDateTime.now()
    val nowMinute = now.hour * 60 + now.minute

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Schedule Blocker") },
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
            // Today summary + 24-hour timeline bar with "now" marker
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Today · ${enabledSchedules.size} on", style = MaterialTheme.typography.labelLarge, color = palette.primary)
                            StateChip(active = enabledSchedules.isNotEmpty(), activeLabel = "Scheduled", inactiveLabel = "Idle")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (enabledSchedules.isNotEmpty()) "Automatic focus windows are armed" else "No schedules active yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.onSurface
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        // 24-hour timeline Canvas
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                        ) {
                            val barY = size.height * 0.35f
                            val barH = 12.dp.toPx()
                            drawRoundRect(
                                color = palette.bg,
                                topLeft = Offset(0f, barY),
                                size = Size(size.width, barH),
                                cornerRadius = CornerRadius(999f, 999f)
                            )
                            enabledSchedules.forEach { r ->
                                if (!r.isOnce) {
                                    val sFrac = (r.startMinuteOfDay / 1440f).coerceIn(0f, 1f)
                                    val eFrac = (r.endMinuteOfDay / 1440f).coerceIn(0f, 1f)
                                    if (sFrac <= eFrac) {
                                        drawRoundRect(
                                            color = palette.primary.copy(alpha = 0.72f),
                                            topLeft = Offset(size.width * sFrac, barY),
                                            size = Size((size.width * (eFrac - sFrac)).coerceAtLeast(6f), barH),
                                            cornerRadius = CornerRadius(999f, 999f)
                                        )
                                    } else {
                                        drawRoundRect(
                                            color = palette.primary.copy(alpha = 0.72f),
                                            topLeft = Offset(size.width * sFrac, barY),
                                            size = Size(size.width * (1f - sFrac), barH),
                                            cornerRadius = CornerRadius(999f, 999f)
                                        )
                                        drawRoundRect(
                                            color = palette.primary.copy(alpha = 0.72f),
                                            topLeft = Offset(0f, barY),
                                            size = Size(size.width * eFrac, barH),
                                            cornerRadius = CornerRadius(999f, 999f)
                                        )
                                    }
                                }
                            }
                            // "Now" marker line
                            val nowX = (nowMinute / 1440f).coerceIn(0f, 1f) * size.width
                            drawLine(
                                color = palette.accent,
                                start = Offset(nowX, 2.dp.toPx()),
                                end = Offset(nowX, size.height - 2.dp.toPx()),
                                strokeWidth = 2.5.dp.toPx()
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("12a", "6a", "12p", "6p", "12a").forEach {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val nextLabel = enabledSchedules.firstOrNull()?.let { r ->
                            if (r.isOnce) "Next: ${r.name} at ${formatEpochTime(r.onceStartMs)}"
                            else "Next: ${r.name} · ${formatMinOfDay(r.startMinuteOfDay)} – ${formatMinOfDay(r.endMinuteOfDay)}"
                        } ?: "Next: Tap + New schedule to add a window"
                        Text(nextLabel, style = MaterialTheme.typography.bodySmall, color = palette.muted)
                    }
                }
            }

            // Shortcut to Lock My Phone · Schedule
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenLockPhone) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Lock My Phone · Schedule", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                            Text("Seal your whole phone on a repeating night window", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.muted)
                    }
                }
            }

            // + New schedule button
            item {
                CreamPrimaryButton(
                    text = "+ New schedule",
                    onClick = { showEditor = true },
                    modifier = Modifier.fillMaxWidth().testTag("new_schedule_button")
                )
            }

            // Ready-made presets with quick "+" buttons
            item {
                Text("Ready-made schedules", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
            }
            item {
                val presets = listOf(
                    Triple("Sleep", 23 * 60 to 7 * 60, 0b1111111),
                    Triple("Study (Sun–Thu)", 16 * 60 to 18 * 60, 0b0011111),
                    Triple("Morning focus", 7 * 60 to 9 * 60, 0b0111110),
                    Triple("Family time", 20 * 60 to 21 * 60, 0b1111111)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (title, range, mask) ->
                        StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                    Text("${formatMinOfDay(range.first)} – ${formatMinOfDay(range.second)}", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                                IconButton(onClick = {
                                    vm.saveRoutine(
                                        Routine(
                                            name = title,
                                            isOnce = false,
                                            daysMask = mask,
                                            startMinuteOfDay = range.first,
                                            endMinuteOfDay = range.second,
                                            enabled = true,
                                            applyFeedGuard = true,
                                            applyQuietAlerts = true
                                        )
                                    )
                                }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add $title preset", tint = palette.primary)
                                }
                            }
                        }
                    }
                }
            }

            // Existing schedules list
            if (state.routines.isNotEmpty()) {
                item { Text("Your schedules", style = MaterialTheme.typography.titleMedium, color = palette.onSurface) }
                items(state.routines, key = { it.id }) { routine ->
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(routine.name, style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                Text(
                                    text = if (routine.isOnce) {
                                        "Once · ${formatEpochTime(routine.onceStartMs)} → ${formatEpochTime(routine.onceEndMs)}"
                                    } else {
                                        "Repeat · ${formatMinOfDay(routine.startMinuteOfDay)} – ${formatMinOfDay(routine.endMinuteOfDay)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                            Switch(
                                checked = routine.enabled,
                                onCheckedChange = { vm.saveRoutine(routine.copy(enabled = it)) }
                            )
                            IconButton(onClick = { vm.deleteRoutine(routine) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete schedule", tint = palette.muted)
                            }
                        }
                    }
                }
            }
        }
    }

    // New Schedule Editor Dialog (Once & Repeat tabs)
    if (showEditor) {
        val nowMs = System.currentTimeMillis()
        val onceStartMs = nowMs + onceStartInMin * 60_000L
        val onceEndMs = onceStartMs + onceLockForMin * 60_000L

        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text("New schedule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = editorTab == 0, onClick = { editorTab = 0 }, label = { Text("Once") })
                        FilterChip(selected = editorTab == 1, onClick = { editorTab = 1 }, label = { Text("Repeat") })
                    }

                    if (editorTab == 0) {
                        Text("Start in", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10, 30, 60, 120).forEach { m ->
                                FilterChip(
                                    selected = onceStartInMin == m,
                                    onClick = { onceStartInMin = m },
                                    label = { Text(if (m >= 60) "${m / 60}h" else "${m}m") }
                                )
                            }
                        }
                        Text("Lock for", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(30, 60, 180).forEach { m ->
                                FilterChip(
                                    selected = onceLockForMin == m,
                                    onClick = { onceLockForMin = m },
                                    label = { Text(if (m >= 60) "${m / 60}h" else "${m}m") }
                                )
                            }
                        }
                        Surface(shape = RoundedCornerShape(12.dp), color = palette.surfaceAlt, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Scheduled: ${formatEpochTime(onceStartMs)} → ${formatEpochTime(onceEndMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.primary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = repeatName,
                            onValueChange = { repeatName = it },
                            label = { Text("Schedule name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { repeatStartMin = (repeatStartMin + 60) % (24 * 60) }, modifier = Modifier.weight(1f)) {
                                Text("Start ${formatMinOfDay(repeatStartMin)}")
                            }
                            OutlinedButton(onClick = { repeatEndMin = (repeatEndMin + 60) % (24 * 60) }, modifier = Modifier.weight(1f)) {
                                Text("End ${formatMinOfDay(repeatEndMin)}")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("S", "M", "T", "W", "T", "F", "S").forEachIndexed { idx, letter ->
                                val bit = 1 shl idx
                                val on = (repeatDaysMask and bit) != 0
                                Surface(
                                    shape = CircleShape,
                                    color = if (on) palette.primary else palette.surfaceAlt,
                                    onClick = { repeatDaysMask = if (on) repeatDaysMask and bit.inv() else repeatDaysMask or bit },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(letter, style = MaterialTheme.typography.labelSmall, color = if (on) palette.ctaContent else palette.muted)
                                    }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = repeatFeedGuard, onCheckedChange = { repeatFeedGuard = it })
                            Text("Lock Feed Guard", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = repeatPhoneLock, onCheckedChange = { repeatPhoneLock = it })
                            Text("Lock whole phone", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (editorTab == 0) {
                        vm.saveRoutine(
                            Routine(
                                name = "One-time lock",
                                isOnce = true,
                                onceStartMs = onceStartMs,
                                onceEndMs = onceEndMs,
                                enabled = true,
                                applyFeedGuard = true,
                                applyPhoneLock = true
                            )
                        )
                    } else {
                        vm.saveRoutine(
                            Routine(
                                name = repeatName.ifBlank { "Focus Schedule" },
                                isOnce = false,
                                daysMask = repeatDaysMask.takeIf { it != 0 } ?: 0b1111111,
                                startMinuteOfDay = repeatStartMin,
                                endMinuteOfDay = repeatEndMin,
                                enabled = true,
                                applyFeedGuard = repeatFeedGuard,
                                applyPhoneLock = repeatPhoneLock
                            )
                        )
                    }
                    showEditor = false
                }) {
                    Text(if (editorTab == 0) "Schedule lock at ${formatEpochTime(onceStartMs)}" else "Save schedule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Cancel") }
            }
        )
    }
}

// ==================== 2. LOCK MY PHONE (SLIDER + TICKS + SLIDE-TO-LOCK) ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SealedHourScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit,
    onOpenKeyholder: () -> Unit = {},
    onOpenSchedules: () -> Unit = {}
) {
    val palette = StillwaterTokens.palette
    val presetTicks = listOf(15, 60, 180, 360, 720) // 15m, 1h, 3h, 6h, 12h
    var durationMinutes by remember { mutableIntStateOf(60) }
    var strict by remember { mutableStateOf(true) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var khUnlockCode by remember { mutableStateOf("") }

    val unlockAtText = remember(durationMinutes) {
        formatEpochTime(System.currentTimeMillis() + durationMinutes * 60_000L)
    }
    val durationDisplay = formatDurationLabel(durationMinutes.toLong())

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Lock My Phone") },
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
            // Active lock banner if currently locked
            state.activePhoneLock?.let { lock ->
                val minsLeft = ((lock.endAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1)
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.primary.copy(alpha = 0.14f), borderColor = palette.primary) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Phone is locked · ${formatDurationLabel(minsLeft)} remaining", style = MaterialTheme.typography.titleMedium, color = palette.primary)
                            Text("Unlocks at ${formatEpochTime(lock.endAtMs)} · Phone calls, WhatsApp & Instagram chat allowances stay active.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            if (state.keyholder != null) {
                                OutlinedTextField(
                                    value = khUnlockCode,
                                    onValueChange = { khUnlockCode = it.take(6) },
                                    label = { Text("Keyholder emergency code") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(onClick = { vm.endLockMyPhoneWithKeyholder(khUnlockCode) }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Unlock with Keyholder")
                                }
                            }
                        }
                    }
                }
            }

            // Huge duration text + Unlock at + Slider with ticks + preset chips + Custom timing mode
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = durationDisplay,
                            style = TabularTimerStyle.copy(fontSize = 54.sp, fontWeight = FontWeight.Bold),
                            color = palette.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Unlock at $unlockAtText",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.primary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Slider(
                            value = durationMinutes.toFloat().coerceIn(15f, 720f),
                            onValueChange = { durationMinutes = (it / 15f).roundToInt() * 15 },
                            valueRange = 15f..720f,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("15m", "1h", "3h", "6h", "12h").forEach { tick ->
                                Text(tick, style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(60 to "1h", 120 to "2h", 360 to "6h", 720 to "12h").forEach { (mins, label) ->
                                FilterChip(
                                    selected = durationMinutes == mins,
                                    onClick = { durationMinutes = mins },
                                    label = { Text(label) }
                                )
                            }
                            FilterChip(
                                selected = durationMinutes !in listOf(60, 120, 360, 720),
                                onClick = { showCustomDialog = true },
                                label = { Text("Custom Time") },
                                modifier = Modifier.testTag("lock_phone_custom_time")
                            )
                        }
                    }
                }
            }

            // Emergency Calls, WhatsApp & Instagram Chat-Only allowances
            item {
                EmergencyChatAllowancesCard(state = state, vm = vm)
            }

            // Info rows: Emergency unlock, Schedule, Strict
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenKeyholder)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.muted, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Emergency unlock", style = MaterialTheme.typography.bodyLarge, color = palette.onSurface, modifier = Modifier.weight(1f))
                            Text(
                                text = state.keyholder?.contactName ?: "Add Keyholder",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.muted
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSchedules)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = palette.muted, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Schedule", style = MaterialTheme.typography.bodyLarge, color = palette.onSurface, modifier = Modifier.weight(1f))
                            Text(
                                text = if (state.settings.sealedRegularEnabled) "On" else "Off",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.muted
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Strict mode", style = MaterialTheme.typography.bodyLarge, color = palette.onSurface)
                                Text("No early unlock without Keyholder", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                            Switch(checked = strict, onCheckedChange = { strict = it })
                        }
                    }
                }
            }

            // Interactive "Slide to lock for X" bar
            item {
                SlideToLockBar(
                    label = "Slide to lock for $durationDisplay",
                    onConfirmed = { vm.startLockMyPhone(durationMinutes, strict) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Back at $unlockAtText · Calls & chosen chats still work",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }

    if (showCustomDialog) {
        CustomTimingDialog(
            title = "Custom Lock My Phone time",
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

@Composable
private fun SlideToLockBar(
    label: String,
    onConfirmed: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var trackWidthPx by remember { mutableIntStateOf(1) }
    var dragPx by remember { mutableFloatStateOf(0f) }
    val thumbPx = 148f
    val maxDrag = (trackWidthPx - thumbPx).coerceAtLeast(1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(palette.surfaceAlt)
            .onSizeChanged { trackWidthPx = it.width }
            .pointerInput(maxDrag) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragPx >= maxDrag * 0.78f) {
                            onConfirmed()
                        }
                        dragPx = 0f
                    },
                    onHorizontalDrag = { _, delta ->
                        dragPx = (dragPx + delta).coerceIn(0f, maxDrag)
                    }
                )
            }
            .clickable { onConfirmed() }
            .testTag("slide_to_lock_bar"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSurface.copy(alpha = (1f - (dragPx / maxDrag) * 0.7f).coerceIn(0.3f, 1f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(5.dp)
                .offset { IntOffset(dragPx.roundToInt(), 0) }
                .size(50.dp)
                .clip(CircleShape)
                .background(palette.ctaBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = "Slide to lock", tint = palette.ctaContent, modifier = Modifier.size(22.dp))
        }
    }
}

// ==================== 3. MAKE A COMMIT (PLEDGE: 2h, 6h, 12h, DAYS & CUSTOM) ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PledgeScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    // Stored in minutes so 2h, 6h, 12h (half-day), days (1d..90d), AND custom Days/Hours/Minutes all work!
    val commitPresets = listOf(
        120L to "2h",
        360L to "6h",
        720L to "12h (Half-day)",
        1440L to "1d",
        3L * 1440L to "3d",
        7L * 1440L to "7d",
        14L * 1440L to "14d",
        30L * 1440L to "30d",
        90L * 1440L to "90d"
    )
    var durationMinutes by remember { mutableStateOf(720L) } // Default 12h half-day
    var showCustomDialog by remember { mutableStateOf(false) }
    var selectedProtections by remember { mutableStateOf(setOf("FEED_GUARD", "TAMPER_GUARD")) }
    val durationLabel = formatDurationLabel(durationMinutes)

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Make a Commit") },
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
            state.activePledge?.let { pledge ->
                val remMin = ((pledge.endAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1)
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.primary.copy(alpha = 0.14f), borderColor = palette.primary) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(pledge.title, style = MaterialTheme.typography.titleLarge, color = palette.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("${formatDurationLabel(remMin)} remaining · Locked protections cannot be turned off early.", style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                        }
                    }
                }
            }

            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Commit duration", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            StateChip(active = true, activeLabel = durationLabel, inactiveLabel = durationLabel)
                        }
                        Text(
                            text = "Pick half-day / hourly sessions (2h, 6h, 12h), multi-day commits, or set any custom time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            commitPresets.forEach { (mins, label) ->
                                FilterChip(
                                    selected = durationMinutes == mins,
                                    onClick = { durationMinutes = mins },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("commit_preset_${mins}m")
                                )
                            }
                            FilterChip(
                                selected = commitPresets.none { it.first == durationMinutes },
                                onClick = { showCustomDialog = true },
                                label = { Text("Custom Time") },
                                modifier = Modifier.testTag("commit_custom_time")
                            )
                        }
                        Text("Protections to lock", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        listOf(
                            "FEED_GUARD" to "Feed Guard (Reels & Shorts strictly locked; chats open)",
                            "TAMPER_GUARD" to "Tamper Guard",
                            "CLEAN_NET" to "Clean Net",
                            "BARE_MODE" to "Monk Mode"
                        ).forEach { (key, label) ->
                            val checked = key in selectedProtections
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedProtections = if (checked) selectedProtections - key else selectedProtections + key
                                }
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.onSurface)
                            }
                        }
                        CreamPrimaryButton(
                            text = "Lock $durationLabel Commit",
                            onClick = { vm.startPledgeMinutes("$durationLabel KouFocus Commit", durationMinutes, selectedProtections) },
                            modifier = Modifier.fillMaxWidth().testTag("commit_start_button")
                        )
                    }
                }
            }

            item {
                EmergencyChatAllowancesCard(state = state, vm = vm)
            }
            item { HonestyNoticeCard() }
        }
    }

    if (showCustomDialog) {
        CustomTimingDialog(
            title = "Custom Commit timing",
            showDays = true,
            initialTotalMinutes = durationMinutes,
            maxMinutes = 90L * 24L * 60L,
            onDismiss = { showCustomDialog = false },
            onConfirm = { totalMin ->
                durationMinutes = totalMin.coerceIn(15L, 90L * 24L * 60L)
                showCustomDialog = false
            }
        )
    }
}

// ==================== 4. MONK MODE (BARE MODE) ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BareModeScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var showCustomDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Monk Mode") },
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
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Monk Mode", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                Text("Keep only essential tools open; everything else stays quiet.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                            Switch(checked = state.settings.bareModeEnabled, onCheckedChange = vm::setBareMode)
                        }
                        Text("Timed Monk Mode", style = MaterialTheme.typography.labelLarge, color = palette.muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30 to "30m", 60 to "1h", 120 to "2h", 360 to "6h", 720 to "12h").forEach { (m, l) ->
                                OutlinedButton(onClick = { vm.startMonkModeTimed(m) }, shape = RoundedCornerShape(12.dp)) {
                                    Text(l)
                                }
                            }
                            OutlinedButton(
                                onClick = { showCustomDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("monk_mode_custom_time")
                            ) {
                                Text("Custom Time")
                            }
                        }
                    }
                }
            }
            item {
                EmergencyChatAllowancesCard(state = state, vm = vm)
            }
            item { Text("Allowed essential apps", style = MaterialTheme.typography.titleMedium, color = palette.onSurface) }
            items(state.protectedApps, key = { it.packageName }) { app ->
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(app.displayName, style = MaterialTheme.typography.titleSmall, color = palette.onSurface, modifier = Modifier.weight(1f))
                        Switch(checked = app.bareModeAllowed, onCheckedChange = { vm.toggleBareModeAllowed(app, it) })
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        CustomTimingDialog(
            title = "Custom Monk Mode duration",
            showDays = false,
            initialTotalMinutes = 90L,
            maxMinutes = 24L * 60L,
            onDismiss = { showCustomDialog = false },
            onConfirm = { totalMin ->
                vm.startMonkModeTimed(totalMin.toInt().coerceIn(5, 24 * 60))
                showCustomDialog = false
            }
        )
    }
}

// ==================== 5. LOCKDOWN ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LockdownScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var durationMinutes by remember { mutableIntStateOf(60) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var codeInput by remember { mutableStateOf("") }
    var phraseInput by remember { mutableStateOf("") }
    val targetPhrase = "I am choosing to end my KouFocus Lockdown early."

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Lockdown") },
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
            state.activeLockdown?.let { lock ->
                val minsLeft = ((lock.endAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1)
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.danger.copy(alpha = 0.14f), borderColor = palette.danger) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Lockdown active · ${formatDurationLabel(minsLeft)} left", style = MaterialTheme.typography.titleLarge, color = palette.danger)
                            Text("Phone calls, emergency, KouFocus & your allowed chats stay open.", style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                            if (state.keyholder != null) {
                                OutlinedTextField(
                                    value = codeInput,
                                    onValueChange = { codeInput = it.take(6) },
                                    label = { Text("Keyholder 6-digit code") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(onClick = { vm.tryUnlockLockdownWithKeyholderCode(codeInput) }) { Text("Unlock with Keyholder") }
                            } else {
                                Text("Type exact phrase to escape:", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                                Text("\"$targetPhrase\"", style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                                OutlinedTextField(
                                    value = phraseInput,
                                    onValueChange = { phraseInput = it },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    enabled = phraseInput.trim() == targetPhrase,
                                    onClick = vm::unlockLockdownViaPhraseEscape
                                ) { Text("End Lockdown") }
                            }
                        }
                    }
                }
            }

            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Start phone-wide Lockdown", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        val lockdownPresets = listOf(30, 60, 120, 360, 720)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            lockdownPresets.forEach { m ->
                                FilterChip(
                                    selected = durationMinutes == m,
                                    onClick = { durationMinutes = m },
                                    label = { Text(if (m >= 60) "${m / 60}h" else "${m}m") }
                                )
                            }
                            FilterChip(
                                selected = durationMinutes !in lockdownPresets,
                                onClick = { showCustomDialog = true },
                                label = { Text("Custom Time") },
                                modifier = Modifier.testTag("lockdown_custom_time")
                            )
                        }
                        CreamPrimaryButton(
                            text = "Start Lockdown (${formatDurationLabel(durationMinutes.toLong())})",
                            onClick = { vm.startLockdown(durationMinutes) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            item {
                EmergencyChatAllowancesCard(state = state, vm = vm)
            }
            item { HonestyNoticeCard() }
        }
    }

    if (showCustomDialog) {
        CustomTimingDialog(
            title = "Custom Lockdown timing",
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

@Composable
private fun EmergencyChatAllowancesCard(
    state: StillwaterUiState,
    vm: StillwaterViewModel
) {
    val palette = StillwaterTokens.palette
    StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Emergency & Chat Allowances While Locked",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.primary
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Call, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Phone Call Mode & Emergency", style = MaterialTheme.typography.bodyMedium, color = palette.onSurface)
                    Text("Dialer, incoming calls & emergency numbers never lock.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                }
                StateChip(active = true, activeLabel = "Always on", inactiveLabel = "Always on")
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("WhatsApp (Emergency & Chatting)", style = MaterialTheme.typography.bodyMedium, color = palette.onSurface)
                    Text("Keep WhatsApp open for important or emergency chats.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                }
                Switch(
                    checked = state.settings.allowWhatsAppDuringLock,
                    onCheckedChange = vm::setAllowWhatsAppDuringLock,
                    modifier = Modifier.testTag("allow_whatsapp_during_lock_switch")
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Instagram Chat Only (No Reels)", style = MaterialTheme.typography.bodyMedium, color = palette.onSurface)
                    Text("Chat & DMs stay usable while Reels stays strictly blocked.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                }
                Switch(
                    checked = state.settings.allowInstagramChatDuringLock,
                    onCheckedChange = vm::setAllowInstagramChatDuringLock,
                    modifier = Modifier.testTag("allow_instagram_chat_during_lock_switch")
                )
            }
        }
    }
}

@Composable
internal fun CustomTimingDialog(
    title: String,
    showDays: Boolean,
    initialTotalMinutes: Long,
    maxMinutes: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initDays = if (showDays) (initialTotalMinutes / (24L * 60L)).toInt() else 0
    val remAfterDays = if (showDays) initialTotalMinutes % (24L * 60L) else initialTotalMinutes
    val initHours = (remAfterDays / 60L).toInt()
    val initMins = (remAfterDays % 60L).toInt()

    var daysText by remember { mutableStateOf(initDays.toString()) }
    var hoursText by remember { mutableStateOf(initHours.toString()) }
    var minsText by remember { mutableStateOf(initMins.toString()) }

    val computedMinutes = ((if (showDays) (daysText.toLongOrNull() ?: 0L) * 24L * 60L else 0L) +
        (hoursText.toLongOrNull() ?: 0L) * 60L +
        (minsText.toLongOrNull() ?: 0L)).coerceIn(5L, maxMinutes)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Set any exact duration (total: ${formatDurationLabel(computedMinutes)}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = StillwaterTokens.palette.muted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (showDays) {
                        OutlinedTextField(
                            value = daysText,
                            onValueChange = { daysText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Days") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hours") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minsText,
                        onValueChange = { minsText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(computedMinutes) }) {
                Text("Apply ${formatDurationLabel(computedMinutes)}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

internal fun formatDurationLabel(totalMinutes: Long): String {
    val safe = totalMinutes.coerceAtLeast(1L)
    val d = safe / (24L * 60L)
    val rem = safe % (24L * 60L)
    val h = rem / 60L
    val m = rem % 60L
    return buildList {
        if (d > 0) add("${d}d")
        if (h > 0) add("${h}h")
        if (m > 0 || isEmpty()) add("${m}m")
    }.joinToString(" ")
}

// ==================== 6. CLEAN NET (4 LAYERS + URGE SOS) ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CleanNetScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val context = LocalContext.current
    var newKeyword by remember { mutableStateOf("") }
    var newDomain by remember { mutableStateOf("") }
    var showUrgeSosDialog by remember { mutableStateOf(false) }
    var sosBreathRemaining by remember { mutableIntStateOf(120) }

    LaunchedEffect(showUrgeSosDialog) {
        if (showUrgeSosDialog) {
            sosBreathRemaining = 120
            while (showUrgeSosDialog && sosBreathRemaining > 0) {
                delay(1_000L)
                sosBreathRemaining--
            }
        }
    }

    val layersOn = state.settings.cleanNetLayersCount

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Clean Net") },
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
            // Header: "Your shield is on/off · X of 4 layers on" + 4-segment bar + Turn on protection
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PublicOff, contentDescription = null, tint = if (state.settings.cleanNetEnabled) palette.primary else palette.muted, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.settings.cleanNetEnabled) "Your shield is on" else "Your shield is off",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = palette.onSurface
                                )
                                Text("$layersOn of 4 layers on", style = MaterialTheme.typography.bodySmall, color = palette.primary)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in 1..4) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (i <= layersOn) palette.primary else palette.bg)
                                )
                            }
                        }
                        CreamPrimaryButton(
                            text = if (state.settings.cleanNetEnabled) "Pause Clean Net" else "Turn on protection",
                            onClick = {
                                vm.saveCleanNet(
                                    enabled = !state.settings.cleanNetEnabled,
                                    keywords = state.settings.cleanNetKeywords,
                                    domains = state.settings.cleanNetDomains
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Urge SOS Card
            item {
                StillwaterCard(
                    modifier = Modifier.fillMaxWidth().testTag("urge_sos_card"),
                    containerColor = palette.primary.copy(alpha = 0.12f),
                    borderColor = palette.primary.copy(alpha = 0.45f),
                    onClick = { showUrgeSosDialog = true }
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SelfImprovement, contentDescription = null, tint = palette.primary, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Need help with an urge?", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            Text("2-minute guided breathing + instant phone lock", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Text("SOS", style = MaterialTheme.typography.labelLarge, color = palette.primary)
                    }
                }
            }

            // Layer 1: DNS Protection
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("1. DNS Protection", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                Text("Use Private DNS: family.adguard-dns.com", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                            Checkbox(
                                checked = state.settings.cleanNetDnsConfirmed,
                                onCheckedChange = {
                                    vm.saveCleanNet(
                                        state.settings.cleanNetEnabled,
                                        state.settings.cleanNetKeywords,
                                        state.settings.cleanNetDomains,
                                        dnsConfirmed = it
                                    )
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Private DNS", "family.adguard-dns.com"))
                                    vm.showSnack("Copied family.adguard-dns.com")
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy DNS")
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Private DNS settings") }
                        }
                    }
                }
            }

            // Layer 2: Custom websites
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("2. Custom websites", style = MaterialTheme.typography.titleMedium, color = palette.onSurface, modifier = Modifier.weight(1f))
                            Switch(
                                checked = state.settings.cleanNetCustomWebsitesEnabled,
                                onCheckedChange = {
                                    vm.saveCleanNet(state.settings.cleanNetEnabled, state.settings.cleanNetKeywords, state.settings.cleanNetDomains, domainsEnabled = it)
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newDomain,
                                onValueChange = { newDomain = it },
                                label = { Text("Add domain") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                if (newDomain.isNotBlank()) {
                                    vm.saveCleanNet(state.settings.cleanNetEnabled, state.settings.cleanNetKeywords, (state.settings.cleanNetDomains + newDomain.trim()).distinct())
                                    newDomain = ""
                                }
                            }) { Text("Add") }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.settings.cleanNetDomains.forEach { d ->
                                InputChip(
                                    selected = false,
                                    onClick = { vm.saveCleanNet(state.settings.cleanNetEnabled, state.settings.cleanNetKeywords, state.settings.cleanNetDomains - d) },
                                    label = { Text(d) },
                                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp)) }
                                )
                            }
                        }
                    }
                }
            }

            // Layer 3: Keyword blocking across 6 browsers
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("3. Keyword blocking", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                Text("Active in Chrome, Samsung Internet, Firefox, Brave, Edge & Opera", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                            Switch(
                                checked = state.settings.cleanNetKeywordsEnabled,
                                onCheckedChange = {
                                    vm.saveCleanNet(state.settings.cleanNetEnabled, state.settings.cleanNetKeywords, state.settings.cleanNetDomains, keywordsEnabled = it)
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newKeyword,
                                onValueChange = { newKeyword = it },
                                label = { Text("Add keyword") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                if (newKeyword.isNotBlank()) {
                                    vm.saveCleanNet(state.settings.cleanNetEnabled, (state.settings.cleanNetKeywords + newKeyword.trim()).distinct(), state.settings.cleanNetDomains)
                                    newKeyword = ""
                                }
                            }) { Text("Add") }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.settings.cleanNetKeywords.forEach { kw ->
                                InputChip(
                                    selected = false,
                                    onClick = { vm.saveCleanNet(state.settings.cleanNetEnabled, state.settings.cleanNetKeywords - kw, state.settings.cleanNetDomains) },
                                    label = { Text(kw) },
                                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp)) }
                                )
                            }
                        }
                    }
                }
            }

            // Layer 4: Uninstall protection (Tamper Guard)
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("4. Uninstall protection", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            Text("Tamper Guard blocks Stillwater uninstall & settings screens while Clean Net is on.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Switch(checked = state.settings.tamperGuardEnabled, onCheckedChange = vm::setTamperGuard)
                    }
                }
            }
        }
    }

    // Urge SOS Modal: 2-minute guided breathing + instant Lock My Phone buttons
    if (showUrgeSosDialog) {
        AlertDialog(
            onDismissRequest = { showUrgeSosDialog = false },
            title = { Text("Ride out the wave") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BreathCircle(totalSeconds = 120, remainingSeconds = sosBreathRemaining, size = 160.dp)
                    Text(
                        text = "Urges peak and fade within minutes. Lock your phone now so you don't have to fight with willpower alone:",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15 to "Lock 15m", 30 to "Lock 30m", 60 to "Lock 1h").forEach { (m, l) ->
                            Button(
                                onClick = {
                                    vm.startLockMyPhone(m, strict = true)
                                    showUrgeSosDialog = false
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) { Text(l) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUrgeSosDialog = false }) { Text("I feel steadier") }
            }
        )
    }
}

// ==================== 7. WEBSITE BLOCKER ====================
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WebsiteBlockerScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var newSite by remember { mutableStateOf("") }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Website Blocker") },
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
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Website Blocker", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            Text("Blocks chosen URLs across Chrome, Samsung Internet, Firefox, Brave, Edge & Opera.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Switch(
                            checked = state.settings.websiteBlockerEnabled,
                            onCheckedChange = { vm.saveWebsiteBlocker(it, state.settings.websiteBlockerDomains) }
                        )
                    }
                }
            }
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newSite,
                                onValueChange = { newSite = it },
                                label = { Text("Domain or URL path") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                if (newSite.isNotBlank()) {
                                    vm.saveWebsiteBlocker(true, (state.settings.websiteBlockerDomains + newSite.trim()).distinct())
                                    newSite = ""
                                }
                            }) { Text("Add") }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.settings.websiteBlockerDomains.forEach { d ->
                                InputChip(
                                    selected = false,
                                    onClick = { vm.saveWebsiteBlocker(state.settings.websiteBlockerEnabled, state.settings.websiteBlockerDomains - d) },
                                    label = { Text(d) },
                                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 8. TAMPER GUARD ====================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TamperGuardScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    Scaffold(
        containerColor = palette.bg,
        topBar = {
            TopAppBar(
                title = { Text("Tamper Guard") },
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
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tamper Guard", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            Text("Bounces out of Stillwater uninstall, force-stop & Accessibility settings while locked.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Switch(checked = state.settings.tamperGuardEnabled, onCheckedChange = vm::setTamperGuard)
                    }
                }
            }
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Device Admin protection", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                            Text(if (state.health.deviceAdminEnabled) "Active — prevents one-tap uninstall" else "Optional — adds uninstall friction", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        if (!state.health.deviceAdminEnabled) {
                            OutlinedButton(onClick = { vm.container.permissions.requestDeviceAdmin() }) { Text("Enable") }
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = "Enabled", tint = palette.primary)
                        }
                    }
                }
            }
            item { HonestyNoticeCard() }
        }
    }
}
