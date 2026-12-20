package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PhoneLocked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.prefs.BreakCountingMode
import com.example.domain.KeyholderCrypto
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.CalendarHeatMap
import com.example.ui.components.CountUpNumber
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.HonestyNoticeCard
import com.example.ui.components.RulerScrubber
import com.example.ui.components.SentinelBackdrop
import com.example.ui.components.SparkleBadgeIcon
import com.example.ui.components.StateChip
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterThemeId
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.TabularTimerStyle
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private data class BadgeSpec(val name: String, val desc: String, val unlocked: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeScreen(
    state: StillwaterUiState,
    onOpenSettings: () -> Unit,
    onOpenKeyholder: () -> Unit,
    onOpenFixIt: () -> Unit,
    onOpenCoach: () -> Unit,
    onOpenTutorial: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenLockPhone: () -> Unit = {},
    onOpenTodo: () -> Unit = {},
    onOpenJeeDashboard: () -> Unit = {}
) {
    val palette = StillwaterTokens.palette
    val context = LocalContext.current
    val s = state.settings
    val totalFocusMins = state.studySessions.sumOf { it.completedMinutes }
    val estimatedMinutesReclaimed = state.totalBlockCount * 5 + totalFocusMins
    var showWhatsNew by remember { mutableStateOf(false) }

    val fmt = remember { DateTimeFormatter.ISO_LOCAL_DATE }
    val today = remember { LocalDate.now() }
    val yearHeatData = remember(state.studySessions, state.recentBlocks) {
        (27L downTo 0L).map { offset ->
            val key = today.minusDays(offset).format(fmt)
            val focus = state.studySessions.filter { it.dateKey == key }.sumOf { it.completedMinutes } / 60f
            val blocks = state.recentBlocks.count { it.dateKey == key } / 8f
            (focus + blocks).coerceIn(0f, 1f)
        }
    }

    val badges = listOf(
        BadgeSpec("First Day", "Started KouFocus", s.streakDays >= 1),
        BadgeSpec("3-day streak", "3 calm days in a row", s.streakDays >= 3),
        BadgeSpec("100 feeds stopped", "100 short-video traps skipped", state.totalBlockCount >= 100),
        BadgeSpec("10 study hours", "600+ min in Study Mode", totalFocusMins >= 600),
        BadgeSpec("First Commit", "Committed to a goal", state.pledges.isNotEmpty()),
        BadgeSpec("Break-free Week", "7-day streak with 0 breaks", s.streakDays >= 7 && state.reelLoans.isEmpty()),
        BadgeSpec("Night Owl Tamed", "Schedule or Lock My Phone active", state.routines.isNotEmpty() || s.sealedRegularEnabled),
        BadgeSpec("Clean Week", "Clean Net enabled for 7d+", s.cleanNetEnabled && s.streakDays >= 7)
    )

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("You", style = MaterialTheme.typography.headlineLarge, color = palette.onSurface)
                StateChip(
                    active = true,
                    activeLabel = "Day ${s.journeyDayNumber}",
                    inactiveLabel = "Day 1",
                    activeColor = palette.primary
                )
            }
        }

        // Local Profile + Streak + Fun Level & XP Bar
        item {
            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_koufocus_logo),
                            contentDescription = "KouFocus logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.userName.ifBlank { "Personal Local Profile" },
                                style = MaterialTheme.typography.headlineSmall,
                                color = palette.onSurface
                            )
                            Text("100% local • No account • Unlimited", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        SparkleBadgeIcon(unlocked = s.streakDays > 0, tint = palette.warning, size = 44.dp) {
                            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = "Streak", tint = palette.warning, modifier = Modifier.size(28.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Level & XP Progress
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Level ${s.level} Sentinel",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.primary
                        )
                        Text(
                            text = "${s.xpInCurrentLevel} / 250 XP",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = palette.muted
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (s.xpInCurrentLevel / 250f).coerceIn(0f, 1f) },
                        color = palette.primary,
                        trackColor = palette.surfaceAlt,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StillwaterCard(containerColor = palette.surfaceAlt, modifier = Modifier.weight(1f)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                CountUpNumber(target = state.totalBlockCount, color = palette.primary)
                                Text("Feeds stopped", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                        }
                        StillwaterCard(containerColor = palette.surfaceAlt, modifier = Modifier.weight(1f)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                CountUpNumber(target = estimatedMinutesReclaimed, suffix = "m", color = palette.success)
                                Text("Time won back", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                        }
                    }
                }
            }
        }

        // Quick Shortcuts: Lock My Phone, To-do, Keyholder
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                YouShortcutCard(
                    title = "Lock Phone",
                    icon = Icons.Rounded.PhoneLocked,
                    onClick = onOpenLockPhone,
                    tag = "you_shortcut_lock_phone",
                    modifier = Modifier.weight(1f)
                )
                YouShortcutCard(
                    title = "To-do",
                    icon = Icons.Rounded.Checklist,
                    onClick = onOpenTodo,
                    tag = "you_shortcut_todo",
                    modifier = Modifier.weight(1f)
                )
                YouShortcutCard(
                    title = "Keyholder",
                    icon = Icons.Rounded.Key,
                    onClick = onOpenKeyholder,
                    tag = "you_shortcut_keyholder",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Your Year heat map
        item {
            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Your year", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        Text("Streak: ${s.streakDays}d", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    CalendarHeatMap(dayIntensities = yearHeatData)
                }
            }
        }

        // 8 Badges Grid
        item {
            Text("Badges (${badges.count { it.unlocked }}/8)", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 2,
                modifier = Modifier.fillMaxWidth()
            ) {
                badges.forEach { badge ->
                    StillwaterCard(
                        containerColor = if (badge.unlocked) palette.surface else palette.surfaceAlt.copy(alpha = 0.6f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                            SparkleBadgeIcon(
                                unlocked = badge.unlocked,
                                tint = if (badge.unlocked) palette.accent else palette.muted,
                                size = 34.dp
                            ) {
                                Icon(
                                    Icons.Rounded.EmojiEvents,
                                    contentDescription = badge.name,
                                    tint = if (badge.unlocked) palette.accent else palette.muted.copy(alpha = 0.5f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(badge.name, style = MaterialTheme.typography.labelLarge, color = if (badge.unlocked) palette.onSurface else palette.muted)
                                Text(badge.desc, style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                        }
                    }
                }
            }
        }

        // Menu items
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MeMenuRow("Settings & Appearance", "Sentinel & 5 themes, break allowance, Gemini key", Icons.Rounded.Settings, onOpenSettings, "me_settings")
                MeMenuRow("Keyholder", state.keyholder?.let { "Set: ${it.contactName}" } ?: "Offline 6-digit HMAC unlock codes", Icons.Rounded.Key, onOpenKeyholder, "me_keyholder")
                MeMenuRow("Quick Fix & OEM Health", if (state.health.issues.isEmpty()) "All 7 checks healthy" else "${state.health.issues.size} item(s) to check", Icons.Rounded.Build, onOpenFixIt, "me_fixit")
                MeMenuRow(
                    title = "JEE 2025 Study Planner",
                    subtitle = "${state.jeePlanItems.count { it.kind == "REVISION_MODULE" }} modules · ${state.jeePlanItems.count { it.kind == "MOCK_TEST" }} mocks",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = onOpenJeeDashboard,
                    tag = "me_jee_planner"
                )
                MeMenuRow("Wren Coach (Optional)", if (s.geminiApiKey.isBlank()) "Add a key to enable the coach" else "Ready for calm check-ins", Icons.Rounded.AutoAwesome, onOpenCoach, "me_coach")
                MeMenuRow("App Tutorial", "How Feed Guard, Breaks & 5 Second Pause work", Icons.AutoMirrored.Rounded.MenuBook, onOpenTutorial, "me_tutorial")
                MeMenuRow("What's new", "Koustav Strict Mode, fixed Shorts/Reels engine & 16 free tools", Icons.Rounded.NewReleases, { showWhatsNew = true }, "me_whats_new")
                MeMenuRow("Report an issue", "Draft a local email with diagnostic details", Icons.Rounded.BugReport, {
                    val body = buildString {
                        appendLine("KouFocus local diagnostic report")
                        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                        appendLine("Android API: ${Build.VERSION.SDK_INT}")
                        appendLine("Permissions: ${state.health.totalGrantedCount}/7")
                        appendLine("Active protections: ${state.activeProtectionsCount}/16")
                        appendLine()
                        appendLine("Describe what happened:")
                    }
                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:")
                        putExtra(Intent.EXTRA_SUBJECT, "KouFocus issue report")
                        putExtra(Intent.EXTRA_TEXT, body)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        // No mail app installed on device
                    }
                }, "me_report_issue")
                MeMenuRow("About KouFocus", "100% local principles & honest limits", Icons.Rounded.Info, onOpenAbout, "me_about")
            }
        }
    }

    if (showWhatsNew) {
        AlertDialog(
            onDismissRequest = { showWhatsNew = false },
            title = { Text("What's new in KouFocus") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• Koustav Strict Mode (1h, 2h, 3h + custom timing): total phone lock where ONLY voice calls work and all messages, apps & alerts stay sealed.", style = MaterialTheme.typography.bodySmall)
                    Text("• Upgraded real-time YouTube Shorts & Instagram Reels blocker with 1-tap tab interception, modern Shorts layout detection, and an active foreground watchdog.", style = MaterialTheme.typography.bodySmall)
                    Text("• Built for Google Pixel 10a (Android 15/16) with Background Activity Launch overlay safety net and Pixel Quick Fix guide.", style = MaterialTheme.typography.bodySmall)
                    Text("• Live To-Do progress reminder while scrolling and on pause/block overlays.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showWhatsNew = false }) { Text("Got it") }
            }
        )
    }
}

@Composable
private fun YouShortcutCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val palette = StillwaterTokens.palette
    StillwaterCard(onClick = onClick, modifier = modifier.testTag(tag)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp)
        ) {
            Icon(icon, contentDescription = title, tint = palette.primary, modifier = Modifier.size(22.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = palette.onSurface)
        }
    }
}

@Composable
private fun MeMenuRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit, tag: String) {
    val palette = StillwaterTokens.palette
    StillwaterCard(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.muted)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(state: StillwaterUiState, vm: StillwaterViewModel, onBack: () -> Unit) {
    val palette = StillwaterTokens.palette
    val s = state.settings
    var nameDraft by remember(s.userName) { mutableStateOf(s.userName) }
    var keyDraft by remember(s.geminiApiKey) { mutableStateOf(s.geminiApiKey) }

    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Settings", style = MaterialTheme.typography.headlineSmall) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Appearance / Sentinel + Follow System + Paper + Ocean + Ember + Midnight + Material You
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Appearance", style = MaterialTheme.typography.titleLarge)
                            Spacer(modifier = Modifier.height(8.dp))
                            val themes = StillwaterThemeId.entries.filter {
                                it != StillwaterThemeId.DYNAMIC || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            }
                            themes.forEach { t ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { vm.setTheme(t) }
                                        .padding(vertical = 6.dp)
                                        .testTag("theme_option_${t.name.lowercase()}")
                                ) {
                                    RadioButton(selected = s.themeId == t, onClick = { vm.setTheme(t) })
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(t.displayName, style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                        Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    }
                                }
                            }
                        }
                    }
                }

                // Daily Break Allowance defaults
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Daily Break Allowance", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Today: ${state.remainingBreakMinutes} min left of ${s.dailyBreakAllowanceMinutes} min/day.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = s.breakCountingMode == BreakCountingMode.WALL_CLOCK,
                                    onClick = { vm.setBreakCountingMode(BreakCountingMode.WALL_CLOCK) },
                                    label = { Text("Wall-clock") }
                                )
                                FilterChip(
                                    selected = s.breakCountingMode == BreakCountingMode.ONLY_WATCHING,
                                    onClick = { vm.setBreakCountingMode(BreakCountingMode.ONLY_WATCHING) },
                                    label = { Text("Only while watching") }
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Borrow from tomorrow", style = MaterialTheme.typography.bodyMedium)
                                    Text("Allow extra break minutes deducted tomorrow.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                                Switch(
                                    checked = s.borrowFromTomorrowEnabled,
                                    onCheckedChange = vm::setBorrowFromTomorrow
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("10s breathing check-in", style = MaterialTheme.typography.bodyMedium)
                                    Text("Calm 10-second pause + reason before a break starts.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                                Switch(
                                    checked = s.breakFrictionEnabled,
                                    onCheckedChange = vm::setBreakFriction
                                )
                            }
                        }
                    }
                }

                // Motion & Profile
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Reduce motion", style = MaterialTheme.typography.titleMedium)
                                    Text("Also follows Android's system Remove Animations setting.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                                Switch(checked = s.reduceMotion, onCheckedChange = vm::setReduceMotion, modifier = Modifier.testTag("settings_reduce_motion"))
                            }
                            OutlinedTextField(
                                value = nameDraft,
                                onValueChange = { nameDraft = it },
                                label = { Text("Your name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            CreamPrimaryButton(
                                text = "Save name",
                                onClick = { vm.setUserName(nameDraft); vm.showSnack("Profile name saved") }
                            )
                        }
                    }
                }

                // Daily goal & New-day hour
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Study goal & Day boundary", style = MaterialTheme.typography.titleMedium)
                            RulerScrubber(
                                value = s.dailyGoalHours,
                                minValue = 1,
                                maxValue = 12,
                                step = 1,
                                unitLabel = "h daily goal",
                                onValueChange = vm::setDailyGoalHours
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("New day starts at", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { vm.setNewDayHour((s.newDayHour + 1) % 7) }) {
                                    Text("${String.format("%02d:00", s.newDayHour)}")
                                }
                            }
                        }
                    }
                }

                // Emergency Chat Allowances & To-Do Scroll Reminder
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Lock Allowances & To-Do Reminders", style = MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("WhatsApp during locks", style = MaterialTheme.typography.bodyMedium)
                                    Text("Keep WhatsApp open for emergency & important chats.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                                Switch(checked = s.allowWhatsAppDuringLock, onCheckedChange = vm::setAllowWhatsAppDuringLock)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Instagram chat only during locks", style = MaterialTheme.typography.bodyMedium)
                                    Text("Allow DMs while Reels stays strictly blocked.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                                Switch(checked = s.allowInstagramChatDuringLock, onCheckedChange = vm::setAllowInstagramChatDuringLock)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("To-Do reminder while scrolling", style = MaterialTheme.typography.bodyMedium)
                                    Text("Reminds you of completed vs remaining tasks every ${s.todoScrollReminderIntervalMin}m.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                                Switch(checked = s.todoScrollReminderEnabled, onCheckedChange = { vm.setTodoScrollReminder(it) })
                            }
                        }
                    }
                }

                // Optional Gemini API key for Wren Coach
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Wren Coach (Optional Gemini API key)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "KouFocus makes zero network calls unless you paste your own Gemini API key here. Stored only on your phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                            OutlinedTextField(
                                value = keyDraft,
                                onValueChange = { keyDraft = it },
                                placeholder = { Text("Paste Gemini API key (optional)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("settings_gemini_key_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { vm.setGeminiApiKey(keyDraft) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).testTag("settings_gemini_key_save")
                                ) { Text("Save key") }
                                OutlinedButton(
                                    onClick = { keyDraft = ""; vm.setGeminiApiKey("") },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Clear") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyholderScreen(state: StillwaterUiState, vm: StillwaterViewModel, onBack: () -> Unit) {
    val palette = StillwaterTokens.palette
    val clipboard = LocalClipboardManager.current
    var contactName by remember(state.keyholder) { mutableStateOf(state.keyholder?.contactName ?: "") }
    var secret by remember(state.keyholder) { mutableStateOf(state.keyholder?.sharedSecret ?: KeyholderCrypto.generateSharedSecret()) }

    var friendSecret by remember { mutableStateOf("") }
    var nowTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowTick++
        }
    }
    val liveCode = remember(friendSecret, nowTick) {
        if (friendSecret.isNotBlank()) KeyholderCrypto.currentCode(friendSecret) else null
    }
    val secsLeft = remember(nowTick) { KeyholderCrypto.remainingSecondsInWindow() }

    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Keyholder", style = MaterialTheme.typography.headlineSmall) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Your Keyholder", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Share this secret once with a trusted person. When you're in Lockdown or want to skip a Turn-Off wait, they generate a 6-digit HMAC code valid for 10 minutes in Stillwater — zero server needed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                            OutlinedTextField(
                                value = contactName,
                                onValueChange = { contactName = it },
                                label = { Text("Keyholder name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = secret,
                                onValueChange = { secret = it.uppercase() },
                                label = { Text("Shared secret") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(secret))
                                        vm.showSnack("Copied shared secret")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                CreamPrimaryButton(
                                    text = "Save",
                                    onClick = { vm.saveKeyholder(contactName, secret) },
                                    modifier = Modifier.weight(1f).testTag("keyholder_save")
                                )
                            }
                        }
                    }
                }

                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Generate a 10-minute code for someone", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = friendSecret,
                                onValueChange = { friendSecret = it.uppercase() },
                                placeholder = { Text("Paste their shared secret") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (liveCode != null) {
                                Text(
                                    text = liveCode.chunked(3).joinToString(" "),
                                    style = TabularTimerStyle.copy(fontSize = MaterialTheme.typography.displayMedium.fontSize),
                                    color = palette.primary
                                )
                                Text("Valid for ${secsLeft / 60}m ${secsLeft % 60}s", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FixItScreen(state: StillwaterUiState, vm: StillwaterViewModel, onBack: () -> Unit) {
    val palette = StillwaterTokens.palette
    val checker = vm.container.permissions
    val health = state.health

    val oems = listOf(
        "Google Pixel (Pixel 10a / 9a / 8 / Android 15–16)" to "1. Tap 'Open KouFocus App Info' below → tap ⋮ (top-right) or scroll down → Allow restricted settings (required once for sideloaded APKs).\n2. Settings → Accessibility → KouFocus Feed Guard → toggle Use service ON.\n3. Enable 'Display over other apps' (required on Android 15/16 so lock screens appear immediately over YouTube/Instagram).\n4. Enable 'Notification Access' (silences all messages during Koustav Strict Mode) and App battery usage → Unrestricted.",
        "Xiaomi / Redmi / Poco (MIUI / HyperOS)" to "1. Security app → Permissions → Autostart → enable KouFocus.\n2. App Info → Battery saver → No restrictions.\n3. Open Recents → long-press KouFocus → tap the Lock icon.\n4. Android 13+: App Info → ⋮ → Allow restricted settings, then re-toggle Accessibility.",
        "Oppo / Realme / OnePlus (ColorOS / OxygenOS)" to "1. App Info → Battery usage → Allow foreground & background activity + Auto-launch.\n2. Lock KouFocus in Recents.\n3. Re-toggle Accessibility after system updates.",
        "Vivo (Funtouch / OriginOS)" to "1. iManager → App Manager → Autostart → enable KouFocus.\n2. Battery → High background power consumption → enable KouFocus.\n3. Lock in Recents.",
        "Samsung (One UI)" to "1. Settings → Battery → Background usage limits → Never sleeping apps → add KouFocus.\n2. App Info → Battery → Unrestricted.\n3. Re-toggle Installed apps → KouFocus Feed Guard in Accessibility.",
        "Huawei (EMUI)" to "1. Settings → Battery → App launch → KouFocus → switch to Manage manually (enable Auto-launch, Secondary launch, Run in background).\n2. Lock KouFocus in Recents."
    )

    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Quick Fix & Health", style = MaterialTheme.typography.headlineSmall) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    val allGood = health.issues.isEmpty()
                    StillwaterCard(
                        containerColor = if (allGood) palette.success.copy(alpha = 0.14f) else palette.warning.copy(alpha = 0.15f)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (allGood) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (allGood) palette.success else palette.warning
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (allGood) "All 7 checks healthy" else "${health.issues.size} item(s) need attention",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                            health.issues.forEach { issue ->
                                Text("• $issue", style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                            }
                            OutlinedButton(onClick = vm::refreshHealth, shape = RoundedCornerShape(12.dp)) {
                                Text("Re-run health check")
                            }
                        }
                    }
                }

                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Quick fixes", style = MaterialTheme.typography.titleMedium)
                            FixRow("Accessibility (live: ${if (health.accessibilityServiceConnected) "Connected" else "Disconnected"})", health.accessibilityReady) {
                                checker.safeStart(checker.accessibilityIntent())
                            }
                            FixRow("Usage Access", health.usageAccessGranted) { checker.safeStart(checker.usageAccessIntent()) }
                            FixRow("Display over other apps", health.overlayGranted) { checker.safeStart(checker.overlayIntent()) }
                            FixRow("Ignore Battery Optimisation", health.batteryOptimizationIgnored) { checker.safeStart(checker.batteryOptimizationIntent()) }
                            FixRow("Notification Access", health.notificationListenerGranted) { checker.safeStart(checker.notificationListenerIntent()) }
                            FixRow("Device Admin", health.deviceAdminGranted) { checker.safeStart(checker.deviceAdminIntent()) }
                            OutlinedButton(
                                onClick = { checker.safeStart(checker.appDetailsIntent()) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Open KouFocus App Info (Allow restricted settings)") }
                        }
                    }
                }

                item { Text("OEM survival guides", style = MaterialTheme.typography.titleMedium, color = palette.onSurface) }
                items(oems) { (brand, steps) ->
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(brand, style = MaterialTheme.typography.titleSmall, color = palette.primary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(steps, style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                        }
                    }
                }

                item { HonestyNoticeCard() }
            }
        }
    }
}

@Composable
private fun FixRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        StateChip(active = ok, activeLabel = "OK", inactiveLabel = "Fix")
        Spacer(modifier = Modifier.width(6.dp))
        OutlinedButton(onClick = onFix, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            Text("Open")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrenCoachScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val messages by vm.coachMessages.collectAsState()
    val loading by vm.coachLoading.collectAsState()
    var input by remember { mutableStateOf("") }
    val hasKey = state.settings.geminiApiKey.isNotBlank()

    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Wren Coach", style = MaterialTheme.typography.headlineSmall) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding())
                    .imePadding()
            ) {
                if (!hasKey) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(28.dp)) {
                        StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_wren_mascot_1797237761745),
                                    contentDescription = "Wren bird",
                                    modifier = Modifier.size(72.dp).clip(CircleShape)
                                )
                                Text(
                                    text = stringResource(R.string.coach_missing_key),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = palette.onSurface
                                )
                                Text(
                                    text = "Wren Coach is completely optional. Paste your own Gemini API key in Settings to chat for gentle encouragement and study plans. Wren never changes your settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                                CreamPrimaryButton(
                                    text = "Open Settings",
                                    onClick = onOpenSettings,
                                    modifier = Modifier.testTag("coach_open_settings")
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(messages) { m ->
                            val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (m.isUser) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (m.isUser) palette.primary else palette.surface,
                                    modifier = Modifier.fillMaxWidth(0.84f)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text(
                                            text = m.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (m.isUser) Color(0xFF0A0F0D) else palette.onSurface
                                        )
                                        if (!m.isUser && m.citations.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            m.citations.take(4).forEach { cite ->
                                                TextButton(
                                                    onClick = { runCatching { uriHandler.openUri(cite.url) } },
                                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "Source: ${cite.title}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (loading) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Wren is thinking…", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(14.dp)
                    ) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            placeholder = { Text("Ask Wren for a calm study plan…") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (input.isNotBlank()) {
                                    vm.askWrenCoach(input)
                                    input = ""
                                }
                            },
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(palette.primary)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color(0xFF0A0F0D))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TutorialAboutScreen(isTutorial: Boolean, onBack: () -> Unit) {
    val palette = StillwaterTokens.palette
    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(if (isTutorial) "App Tutorial" else "About KouFocus", style = MaterialTheme.typography.headlineSmall) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (isTutorial) {
                    item {
                        StillwaterCard {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                                Text("1. Feed Guard (Part-Only Lock)", style = MaterialTheme.typography.titleMedium)
                                Text("Strictly locks only the selected short-video parts (YouTube Shorts, Instagram Reels, Facebook Reels, TikTok For You) while keeping chats, DMs, and normal videos open.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                Text("2. Hourly & Custom Commit / Phone Locks", style = MaterialTheme.typography.titleMedium)
                                Text("Set 2h, 6h, 12h (half-day), multi-day, or exact Custom Time across Commit, Lock My Phone, Monk Mode, App Block & Lockdown. Phone calls, WhatsApp, and Instagram chats (no Reels) stay reachable.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                Text("3. Live To-Do Reminders", style = MaterialTheme.typography.titleMedium)
                                Text("Add today's tasks in Study → To-do. KouFocus reminds you what you have completed and what is left while scrolling and inside every pause or block screen.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                Text("4. 5 Second Pause & Scroll Limit", style = MaterialTheme.typography.titleMedium)
                                Text("5 Second Pause adds a breathing pause before opening chosen apps and grows by +2s on repeat reopens. Scroll Limit tracks active scrolling only and enforces a non-skippable 30s rest break.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                        }
                    }
                } else {
                    item {
                        StillwaterCard {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_koufocus_logo),
                                        contentDescription = "KouFocus logo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text("KOUFOCUS v2.1", style = MaterialTheme.typography.headlineMedium)
                                        Text(stringResource(R.string.tagline), style = MaterialTheme.typography.titleSmall, color = palette.primary)
                                    }
                                }
                                Text(
                                    text = "Built for one person, sideloaded locally, with zero accounts, zero Firebase, zero analytics, zero ads, and zero paywalls. Every one of the 15 protection tools is free and unlimited.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.onSurface
                                )
                            }
                        }
                    }
                    item { HonestyNoticeCard() }
                }
            }
        }
    }
}
