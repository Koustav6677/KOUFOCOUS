package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.AppIconBadge
import com.example.ui.components.ReelLoanBar
import com.example.ui.components.RippleOrb
import com.example.ui.components.SparkleBadgeIcon
import com.example.ui.components.StaggeredItem
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.TaglineSerifItalicStyle

private data class ReduceUsageTile(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val isActive: Boolean
)

@Composable
fun TodayScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onOpenMenu: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProtectionHub: () -> Unit,
    onOpenFixIt: () -> Unit,
    onOpenTool: (String) -> Unit,
    onOpenStudy: () -> Unit,
    onOpenClasses: () -> Unit = onOpenStudy,
    onOpenJeePlan: () -> Unit = onOpenStudy,
    onOpenTutorial: () -> Unit,
    onOpenKeyholder: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var showFeedGuardSheet by remember { mutableStateOf(false) }

    val screenMin = state.todayScreenTimeMinutes
    val screenH = screenMin / 60
    val screenM = screenMin % 60
    val capMin = state.settings.dailyScreenTimeCapMinutes.coerceAtLeast(30)
    val capH = capMin / 60
    val capM = capMin % 60
    val capLabel = if (capM == 0) "${capH}h" else "${capH}h ${capM}m"
    val phoneFreeH = state.phoneFreeTodayMinutes / 60
    val phoneFreeM = state.phoneFreeTodayMinutes % 60
    val isProtectionOn = state.settings.masterProtectionEnabled
    val hasUnreadAlert = !state.health.accessibilityEnabled

    val reduceUsageTiles = remember(state) {
        listOf(
            ReduceUsageTile(
                id = "koustav_strict",
                title = "Koustav Strict",
                subtitle = "1h/2h/3h/Custom · Voice calls only",
                icon = Icons.Rounded.GppGood,
                isActive = state.activeKoustavStrict != null
            ),
            ReduceUsageTile(
                id = "feed_guard",
                title = "Feed Guard",
                subtitle = "Stop Shorts, Reels & TikTok",
                icon = Icons.Rounded.FilterList,
                isActive = state.settings.feedGuardEnabled
            ),
            ReduceUsageTile(
                id = "study_mode",
                title = "Study Mode",
                subtitle = "Deep timer & distraction lock",
                icon = Icons.Rounded.School,
                isActive = state.settings.activeDeepSession?.isRunning == true
            ),
            ReduceUsageTile(
                id = "routines",
                title = "Schedule Blocker",
                subtitle = "Auto-block on your timeline",
                icon = Icons.Rounded.CalendarMonth,
                isActive = state.routines.any { it.enabled }
            ),
            ReduceUsageTile(
                id = "clean_net",
                title = "Clean Net",
                subtitle = "4-layer safe web & urge SOS",
                icon = Icons.Rounded.PublicOff,
                isActive = state.settings.cleanNetEnabled
            ),
            ReduceUsageTile(
                id = "breath_gate",
                title = "5 Second Pause",
                subtitle = "Breathe before opening apps",
                icon = Icons.Rounded.HourglassEmpty,
                isActive = state.settings.breathGateEnabled
            )
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Top bar: menu icon, two-tone Stillwater wordmark, streak flame + count, bell with unread dot, avatar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier.testTag("home_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Open menu",
                            tint = palette.onSurface
                        )
                    }
                    Image(
                        painter = painterResource(id = R.drawable.img_koufocus_logo),
                        contentDescription = "KouFocus logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, palette.primary.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .testTag("home_brand_logo")
                    )
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = palette.onSurface, fontWeight = FontWeight.ExtraBold)) {
                                append("KOU")
                            }
                            withStyle(SpanStyle(color = palette.primary, fontWeight = FontWeight.ExtraBold)) {
                                append("FOCUS")
                            }
                        },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Streak flame + count
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.hairline)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            SparkleBadgeIcon(
                                unlocked = state.settings.streakDays > 0,
                                tint = palette.warning,
                                size = 20.dp
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = "Streak",
                                    tint = palette.warning,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${state.settings.streakDays}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = palette.onSurface
                            )
                        }
                    }

                    // Bell with unread dot
                    Box {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("home_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = "Notifications",
                                tint = palette.onSurface
                            )
                        }
                        if (hasUnreadAlert) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 10.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(palette.danger)
                            )
                        }
                    }

                    // Avatar circle
                    val initial = state.settings.userName.firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.18f))
                            .clickable(onClick = onOpenMenu)
                            .testTag("home_avatar_button")
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.primary
                        )
                    }
                }
            }
        }

        // Disconnected Accessibility warning banner (if needed)
        if (!state.health.accessibilityEnabled) {
            item {
                StillwaterCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = palette.warning.copy(alpha = 0.12f),
                    borderColor = palette.warning.copy(alpha = 0.35f),
                    onClick = onOpenFixIt
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = palette.warning)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Accessibility Service is off",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.onSurface
                            )
                            Text(
                                text = "Tap Fix now so Feed Guard can block Shorts & Reels.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                        }
                        Text(
                            text = "Fix now",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.warning
                        )
                    }
                }
            }
        }

        // 2. Screen Time Guard + Phone-free / Journey stats card
        item {
            StaggeredItem(0) {
                val capRatio = if (capMin > 0) (screenMin.toFloat() / capMin.toFloat()).coerceIn(0f, 1f) else 0f
                val screenTone = when {
                    screenMin >= capMin && state.settings.dailyScreenTimeCapEnabled -> palette.danger
                    capRatio >= 0.8f && state.settings.dailyScreenTimeCapEnabled -> palette.warning
                    else -> palette.primary
                }
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Screen time today",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.muted
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${screenH}h ${screenM}m",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = screenTone
                                )
                                Text(
                                    text = if (state.settings.dailyScreenTimeCapEnabled) {
                                        if (screenMin < capMin) "Staying under $capLabel cap" else "Cap reached · non-essential paused"
                                    } else {
                                        "Phone-free: ${phoneFreeH}h ${phoneFreeM}m"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.muted
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(42.dp)
                                    .background(palette.hairline)
                            )
                            Spacer(modifier = Modifier.width(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Phone-free today",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.muted
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${phoneFreeH}h ${phoneFreeM}m",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = palette.onSurface
                                )
                                Text(
                                    text = "Your journey Day ${state.settings.journeyDayNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.primary
                                )
                            }
                        }

                        if (state.settings.dailyScreenTimeCapEnabled) {
                            LinearProgressIndicator(
                                progress = { capRatio },
                                color = screenTone,
                                trackColor = palette.surfaceAlt,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Timer, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                                Text("Max limit:", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                                listOf(60, 120, 180, 240).forEach { mins ->
                                    FilterChip(
                                        selected = state.settings.dailyScreenTimeCapEnabled && capMin == mins,
                                        onClick = { vm.setDailyScreenTimeCap(enabled = true, minutes = mins, lockOverCap = true) },
                                        label = { Text("${mins / 60}h") },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Koustav Strict Mode banner
        val activeKoustav = state.activeKoustavStrict
        if (activeKoustav != null) {
            item {
                val minsLeft = ((activeKoustav.endAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1)
                StillwaterCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_koustav_strict_banner"),
                    containerColor = palette.danger.copy(alpha = 0.14f),
                    borderColor = palette.danger.copy(alpha = 0.45f),
                    onClick = { onOpenTool("koustav_strict") }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.danger)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Koustav Strict Mode ACTIVE",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.onSurface
                            )
                            Text(
                                text = "$minsLeft min left · Voice calls ONLY (all messages & apps sealed)",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open Koustav Strict Mode",
                            tint = palette.danger
                        )
                    }
                }
            }
        }

        // Active Break banner if user is currently on a Feed Guard Break
        val activeBreak = state.activeReelLoan
        val isBreakLive = activeBreak != null && activeBreak.active
        if (activeBreak != null && activeBreak.active) {
            item {
                StillwaterCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = palette.surfaceAlt,
                    borderColor = palette.warning.copy(alpha = 0.4f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        ReelLoanBar(
                            grantedSeconds = activeBreak.grantedSeconds,
                            usedSeconds = activeBreak.usedSeconds,
                            isRunningOnFeed = state.liveLoanPill.isOnFeed ||
                                state.settings.breakCountingMode == com.example.data.prefs.BreakCountingMode.WALL_CLOCK
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Feed Guard paused · Reels & Shorts open until 0",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                            TextButton(onClick = vm::endActiveBreakEarly) {
                                Text("Resume now", color = palette.primary)
                            }
                        }
                    }
                }
            }
        }

        // Gentle Next Class Routine banner (no overlay — notification-only reminders)
        val todayDow = java.time.LocalDate.now().dayOfWeek.value
        val nowTime = java.time.LocalTime.now()
        val nowMinuteOfDay = nowTime.hour * 60 + nowTime.minute
        val nextClassToday = state.classSessions
            .filter { it.enabled && it.dayOfWeek == todayDow && it.startMinuteOfDay >= nowMinuteOfDay }
            .minByOrNull { it.startMinuteOfDay }
        if (nextClassToday != null) {
            item {
                val timeText = com.example.service.ClassReminderNotifier.formatMinuteOfDay(nextClassToday.startMinuteOfDay)
                val modeText = if (nextClassToday.mode == "OFFLINE") "Offline · at class" else "Online · from home"
                StillwaterCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_next_class_banner"),
                    containerColor = palette.surfaceAlt,
                    borderColor = palette.primary.copy(alpha = 0.28f),
                    onClick = onOpenClasses
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = palette.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Next class: ${nextClassToday.subject} at $timeText",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.onSurface
                            )
                            Text(
                                text = "$modeText · Gentle alert ${state.settings.classReminderMinutesBefore}m before",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open class routine",
                            tint = palette.muted
                        )
                    }
                }
            }
        }

        // JEE Jan 20 Exam Countdown, Google Search Audit & Smart Study Match card
        item {
            val todayDate = java.time.LocalDate.now()
            val targetJan20 = if (!todayDate.isAfter(java.time.LocalDate.of(todayDate.year, 1, 20))) {
                java.time.LocalDate.of(todayDate.year, 1, 20)
            } else {
                java.time.LocalDate.of(todayDate.year + 1, 1, 20)
            }
            val daysToJee = java.time.temporal.ChronoUnit.DAYS.between(todayDate, targetJan20).toInt().coerceAtLeast(0)
            StillwaterCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_jee_plan_banner"),
                containerColor = palette.surfaceAlt,
                borderColor = palette.primary.copy(alpha = 0.35f),
                onClick = onOpenJeePlan
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, tint = palette.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "JEE Jan 20 · $daysToJee days left",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onSurface
                        )
                        Text(
                            text = "Google Search study audit, missing topics & smart match",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open JEE Study Plan",
                        tint = palette.primary
                    )
                }
            }
        }

        // 3. Big Protection Orb + status text
        item {
            StaggeredItem(1) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    RippleOrb(
                        isActive = isProtectionOn && !isBreakLive,
                        activeCount = state.activeProtectionsCount,
                        lockedReason = if (state.activePledge != null) "Locked by Commit" else null,
                        onToggle = {
                            if (isProtectionOn) {
                                showFeedGuardSheet = true
                            } else {
                                vm.turnOnMasterProtection()
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = when {
                            isBreakLive -> "Feed Guard PAUSED"
                            isProtectionOn -> "Protection is ON"
                            else -> "Protection is OFF"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = when {
                            isBreakLive -> palette.warning
                            isProtectionOn -> palette.onSurface
                            else -> palette.muted
                        }
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = when {
                            isBreakLive -> "Break active — Shorts & Reels stay open until timer reaches 0"
                            isProtectionOn -> "We're keeping distractions away"
                            else -> "Tap to start blocking distractions"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // 4. Pill row: lock icon, protected app icons, "N/15 Protection ON", chevron -> Protection Hub
        item {
            StaggeredItem(2) {
                StillwaterCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_protection_pill"),
                    onClick = onOpenProtectionHub
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        // Protected app real icons
                        val lockedApps = state.protectedApps.filter { it.feedGuardEnabled }.take(4)
                        Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                            if (lockedApps.isEmpty()) {
                                AppIconBadge("com.instagram.android", "Instagram", size = 26.dp)
                                AppIconBadge("com.google.android.youtube", "YouTube", size = 26.dp)
                            } else {
                                lockedApps.forEach { app ->
                                    AppIconBadge(
                                        packageName = app.packageName,
                                        displayName = app.displayName,
                                        size = 26.dp
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "${state.activeProtectionsCount}/16 Protection ${if (isProtectionOn) "ON" else "OFF"}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open Protection Hub",
                            tint = palette.muted
                        )
                    }
                }
            }
        }

        // 5. Soft serif italic tagline
        item {
            Text(
                text = "Back to what you meant to do.",
                style = TaglineSerifItalicStyle,
                color = palette.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            )
        }

        // 6. "Reduce Usage" section header + 2x3 grid of tiles
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Reduce Usage",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSurface
                )
                TextButton(
                    onClick = onOpenProtectionHub,
                    modifier = Modifier.testTag("home_see_all_button")
                ) {
                    Text("See All", color = palette.primary)
                }
            }
        }

        // 2x3 Grid rendered cleanly inside LazyColumn rows
        val rows = reduceUsageTiles.chunked(2)
        items(rows.size) { rowIdx ->
            val pair = rows[rowIdx]
            StaggeredItem(index = 3 + rowIdx) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { tile ->
                        StillwaterCard(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_tile_${tile.id}"),
                            onClick = {
                                when (tile.id) {
                                    "study_mode" -> onOpenStudy()
                                    "tutorial" -> onOpenTutorial()
                                    else -> onOpenTool(tile.id)
                                }
                            }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (tile.isActive) palette.primary.copy(alpha = 0.18f)
                                                else palette.surfaceAlt
                                            )
                                    ) {
                                        Icon(
                                            imageVector = tile.icon,
                                            contentDescription = tile.title,
                                            tint = if (tile.isActive) palette.primary else palette.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (tile.isActive) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(palette.primary)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = tile.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = tile.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                    minLines = 2,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFeedGuardSheet) {
        FeedGuardControlSheet(
            state = state,
            vm = vm,
            onDismiss = { showFeedGuardSheet = false },
            onOpenKeyholder = onOpenKeyholder
        )
    }
}
