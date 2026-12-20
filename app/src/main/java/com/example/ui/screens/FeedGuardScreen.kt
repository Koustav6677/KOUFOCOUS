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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ProtectedApp
import com.example.data.prefs.BreakCountingMode
import com.example.data.rules.AppPartCatalog
import com.example.data.rules.DetectionRulesLoader
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.AppIconBadge
import com.example.ui.components.CountUpNumber
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.HonestyNoticeCard
import com.example.ui.components.ReelLoanBar
import com.example.ui.components.SentinelBackdrop
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedGuardScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit,
    onOpenKeyholder: () -> Unit = {}
) {
    val palette = StillwaterTokens.palette
    val context = LocalContext.current

    var configExpanded by remember { mutableStateOf(true) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var showLimitDialog by remember { mutableStateOf(false) }
    var showInstalledPickerSheet by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<ProtectedApp?>(null) }
    var showControlSheet by remember { mutableStateOf(false) }
    var controlSheetInitialTab by remember { mutableIntStateOf(0) }

    var rulesDraft by remember(state.settings.customDetectionRulesJson) {
        mutableStateOf(
            state.settings.customDetectionRulesJson ?: DetectionRulesLoader.readAssetJson(context)
        )
    }

    val feedApps = remember(state.protectedApps) {
        val primaryPkgs = setOf(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill"
        )
        state.protectedApps.filter {
            it.packageName in primaryPkgs || it.feedGuardEnabled || it.surfacesCsv.isNotBlank()
        }
    }
    val protectedCount = feedApps.count { it.feedGuardEnabled }
    val timeWonBackMin = (state.todayBlockCount * 3).coerceAtLeast(0)
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault()) }

    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Feed Guard · Part Lock") },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("feed_guard_back")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = palette.onSurface,
                        navigationIconContentColor = palette.onSurface
                    )
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Active Break banner if paused
                state.activeReelLoan?.takeIf { it.active }?.let { activeBreak ->
                    item {
                        StillwaterCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = palette.surfaceAlt,
                            borderColor = palette.warning.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Feed Guard PAUSED (Break active)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.warning
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                ReelLoanBar(
                                    grantedSeconds = activeBreak.grantedSeconds,
                                    usedSeconds = activeBreak.usedSeconds,
                                    isRunningOnFeed = state.liveLoanPill.isOnFeed ||
                                        state.settings.breakCountingMode == BreakCountingMode.WALL_CLOCK
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = vm::endActiveBreakEarly,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("End Break & Resume Feed Guard")
                                }
                            }
                        }
                    }
                }

                // 0. Clear promise banner: Part-Only Lock (Chats stay open!)
                item {
                    StillwaterCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = palette.primary.copy(alpha = 0.11f),
                        borderColor = palette.primary.copy(alpha = 0.35f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.primary.copy(alpha = 0.2f))
                            ) {
                                Icon(
                                    Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lock only the part — never the full app",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.onSurface
                                )
                                Text(
                                    text = "Open Instagram, YouTube, WhatsApp or any app for important chats. Only the parts you choose (like Reels mode) are strictly locked.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                        }
                    }
                }

                // 1. Top stats card: "Feeds stopped today" | "Time won back"
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Feeds stopped today", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                                Spacer(modifier = Modifier.height(4.dp))
                                CountUpNumber(
                                    target = state.todayBlockCount,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.primary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(40.dp)
                                    .background(palette.hairline)
                            )
                            Spacer(modifier = Modifier.width(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Time won back", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                                Spacer(modifier = Modifier.height(4.dp))
                                CountUpNumber(
                                    target = timeWonBackMin,
                                    suffix = " min",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.onSurface
                                )
                            }
                        }
                    }
                }

                // 2. Master row ("N apps protected" + icons + switch)
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth(), containerColor = palette.surfaceAlt) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$protectedCount apps with part lock ON",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.onSurface
                                )
                                Text(
                                    text = if (state.settings.feedGuardEnabled) {
                                        "Chats & normal screens stay completely usable."
                                    } else {
                                        "Feed Guard is currently off"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                            Switch(
                                checked = state.settings.feedGuardEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        vm.setFeedGuardMaster(true)
                                    } else {
                                        controlSheetInitialTab = 1
                                        showControlSheet = true
                                    }
                                },
                                modifier = Modifier.testTag("feed_guard_master_switch")
                            )
                        }
                    }
                }

                // 3. Collapsible "Your configuration" — Real App Icons + Specific Part Locking
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { configExpanded = !configExpanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Apps & locked parts", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                    Text(
                                        text = "Tap any app to choose the exact part (e.g. Reels only) while keeping chats open",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                }
                                Icon(
                                    imageVector = if (configExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Toggle configuration",
                                    tint = palette.muted
                                )
                            }

                            AnimatedVisibility(visible = configExpanded) {
                                Column(
                                    modifier = Modifier.padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    feedApps.forEach { app ->
                                        val parts = AppPartCatalog.parsePartsCsv(app.surfacesCsv)
                                        val partsLabel = if (parts.isEmpty()) "Tap to pick a part" else parts.joinToString(", ")

                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = palette.surfaceAlt,
                                            border = BorderStroke(
                                                1.dp,
                                                if (app.feedGuardEnabled) palette.primary.copy(alpha = 0.35f) else palette.hairline
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { editingApp = app }
                                                .testTag("fg_configure_${app.packageName}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AppIconBadge(
                                                    packageName = app.packageName,
                                                    displayName = app.displayName,
                                                    size = 42.dp
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = app.displayName,
                                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                            color = palette.onSurface
                                                        )
                                                        if (app.feedGuardEnabled && app.strictPartLock) {
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Surface(
                                                                shape = RoundedCornerShape(999.dp),
                                                                color = palette.primary.copy(alpha = 0.16f)
                                                            ) {
                                                                Text(
                                                                    text = "Strict",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = palette.primary,
                                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = "Locked: $partsLabel",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = palette.primary
                                                    )
                                                    Text(
                                                        text = if (app.keepAppOpenForChat) "Chats & rest of app stay open · Tap to edit parts" else "Tap to edit locked parts",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.muted
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { editingApp = app },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Tune,
                                                        contentDescription = "Choose parts to lock in ${app.displayName}",
                                                        tint = palette.muted,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                Switch(
                                                    checked = app.feedGuardEnabled,
                                                    onCheckedChange = { vm.toggleAppFeedGuard(app, it) },
                                                    modifier = Modifier.testTag("fg_app_${app.packageName}")
                                                )
                                            }
                                        }
                                    }

                                    // Pick ANY installed app with real app icons!
                                    CreamPrimaryButton(
                                        text = "Pick any app from phone (with icons)",
                                        leadingIcon = Icons.Rounded.Apps,
                                        onClick = {
                                            vm.loadInstalledApps()
                                            showInstalledPickerSheet = true
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("fg_pick_any_app_button")
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Set Feed Limit (Daily Break Allowance — for non-strict apps)
                item {
                    StillwaterCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("set_feed_limit_card"),
                        onClick = { showLimitDialog = true }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(palette.primary.copy(alpha = 0.16f))
                                ) {
                                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = palette.primary)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Daily Break Allowance", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                    Text(
                                        text = "${state.remainingBreakMinutes} of ${state.settings.dailyBreakAllowanceMinutes}m left today · Pauses Shorts & Reels until 0",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = palette.primary.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${state.settings.dailyBreakAllowanceMinutes}m/day",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        controlSheetInitialTab = 0
                                        showControlSheet = true
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Take a Break")
                                }
                                OutlinedButton(
                                    onClick = { showLimitDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Edit limit")
                                }
                            }
                        }
                    }
                }

                // 5. Advanced: detection_rules.json & last 20 events
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { advancedExpanded = !advancedExpanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, tint = palette.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Advanced · Detection Rules & Log", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                    Text("Inspect or edit detection_rules.json + last 20 events", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                }
                                Icon(
                                    imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = palette.muted
                                )
                            }

                            AnimatedVisibility(visible = advancedExpanded) {
                                Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = vm::previewBlockScreen,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Preview Block Screen")
                                    }

                                    OutlinedTextField(
                                        value = rulesDraft,
                                        onValueChange = { rulesDraft = it },
                                        label = { Text("detection_rules.json") },
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        minLines = 6,
                                        maxLines = 12,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { vm.saveCustomRulesJson(rulesDraft) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Save JSON") }
                                        OutlinedButton(
                                            onClick = {
                                                vm.resetRulesToBundled()
                                                rulesDraft = DetectionRulesLoader.readAssetJson(context)
                                            },
                                            shape = RoundedCornerShape(12.dp)
                                        ) { Text("Reset") }
                                    }

                                    Text("Last 20 detection events", style = MaterialTheme.typography.labelLarge, color = palette.onSurface)
                                    if (state.last20Blocks.isEmpty()) {
                                        Text("No events logged yet.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    } else {
                                        state.last20Blocks.forEach { ev ->
                                            val ts = timeFormatter.format(Instant.ofEpochMilli(ev.timestampMs))
                                            Text(
                                                text = "$ts · ${ev.surface} · ${ev.ruleMatched} → ${ev.actionTaken}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                color = palette.muted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Bottom "Turn off Feed Guard" action
                if (state.settings.feedGuardEnabled) {
                    item {
                        OutlinedButton(
                            onClick = {
                                controlSheetInitialTab = 1
                                showControlSheet = true
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("turn_off_feed_guard_link")
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, tint = palette.danger, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Turn off Feed Guard", color = palette.danger)
                        }
                    }
                }

                item { HonestyNoticeCard() }
            }
        }
    }

    // Configure Specific Locked Parts Bottom Sheet (per app)
    editingApp?.let { targetApp ->
        ConfigureAppPartsSheet(
            app = targetApp,
            onDismiss = { editingApp = null },
            onSave = { parts, enabled, strictLock, keepOpenForChat ->
                vm.updateAppPartLock(
                    packageName = targetApp.packageName,
                    displayName = targetApp.displayName,
                    parts = parts,
                    enabled = enabled,
                    strictPartLock = strictLock,
                    keepAppOpenForChat = keepOpenForChat
                )
                editingApp = null
            }
        )
    }

    // Searchable Installed Apps Picker Sheet with Real App Icons
    if (showInstalledPickerSheet) {
        InstalledAppsPartPickerSheet(
            state = state,
            onDismiss = { showInstalledPickerSheet = false },
            onPickApp = { pkg, label ->
                showInstalledPickerSheet = false
                val existing = state.protectedApps.firstOrNull { it.packageName == pkg }
                val defaultParts = AppPartCatalog.knownPartsFor(pkg)
                    .filter { it.defaultEnabled }
                    .joinToString(", ") { it.name }
                    .ifBlank { "Reels" }
                editingApp = existing ?: ProtectedApp(
                    packageName = pkg,
                    displayName = label,
                    surfacesCsv = defaultParts,
                    feedGuardEnabled = true,
                    strictPartLock = false,
                    keepAppOpenForChat = true
                )
            }
        )
    }

    // Feed Guard Control Sheet (Take a Break / Turn Off)
    if (showControlSheet) {
        FeedGuardControlSheet(
            state = state,
            vm = vm,
            initialTab = controlSheetInitialTab,
            onDismiss = { showControlSheet = false },
            onOpenKeyholder = onOpenKeyholder
        )
    }

    // Set Feed Limit Dialog
    if (showLimitDialog) {
        var draftMin by remember(state.settings.dailyBreakAllowanceMinutes) {
            mutableIntStateOf(state.settings.dailyBreakAllowanceMinutes)
        }
        var customText by remember { mutableStateOf(draftMin.toString()) }
        var showCustomInput by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showLimitDialog = false },
            title = { Text("Set Feed Limit (Daily Break Allowance)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "${state.remainingBreakMinutes} of ${state.settings.dailyBreakAllowanceMinutes}m left today",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.primary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 5, 10, 15, 30).forEach { m ->
                            FilterChip(
                                selected = !showCustomInput && draftMin == m,
                                onClick = { showCustomInput = false; draftMin = m; customText = m.toString() },
                                label = { Text("${m}m") }
                            )
                        }
                        FilterChip(
                            selected = showCustomInput || draftMin !in listOf(0, 5, 10, 15, 30),
                            onClick = { showCustomInput = true },
                            label = { Text("Custom") }
                        )
                    }
                    if (showCustomInput) {
                        OutlinedTextField(
                            value = customText,
                            onValueChange = {
                                customText = it.filter(Char::isDigit).take(3)
                                customText.toIntOrNull()?.let { v -> draftMin = v.coerceIn(0, 180) }
                            },
                            label = { Text("Minutes per day (0–180)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text("Break countdown mode", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BreakCountingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.breakCountingMode == mode,
                                onClick = { vm.setBreakCountingMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Borrow from tomorrow", style = MaterialTheme.typography.bodyMedium)
                            Text("Deducts owed minutes from tomorrow's allowance", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Switch(
                            checked = state.settings.borrowFromTomorrowEnabled,
                            onCheckedChange = vm::setBorrowFromTomorrow
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("10s breath & reason check-in", style = MaterialTheme.typography.bodyMedium)
                            Text("Brief mindful pause before starting a break", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Switch(
                            checked = state.settings.breakFrictionEnabled,
                            onCheckedChange = vm::setBreakFriction
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.setDailyBreakAllowance(draftMin)
                    showLimitDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showLimitDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ConfigureAppPartsSheet(
    app: ProtectedApp,
    onDismiss: () -> Unit,
    onSave: (parts: List<String>, enabled: Boolean, strictLock: Boolean, keepAppOpenForChat: Boolean) -> Unit
) {
    val palette = StillwaterTokens.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val knownParts = remember(app.packageName) { AppPartCatalog.knownPartsFor(app.packageName) }

    val selectedParts = remember(app.packageName, app.surfacesCsv) {
        mutableStateListOf<String>().apply {
            val existing = AppPartCatalog.parsePartsCsv(app.surfacesCsv)
            if (existing.isNotEmpty()) addAll(existing)
            else knownParts.filter { it.defaultEnabled }.forEach { add(it.name) }
        }
    }
    var customPartInput by remember { mutableStateOf("") }
    var strictLock by remember(app.packageName, app.strictPartLock) { mutableStateOf(app.strictPartLock) }
    var keepAppOpenForChat by remember(app.packageName, app.keepAppOpenForChat) { mutableStateOf(app.keepAppOpenForChat) }

    fun togglePart(partName: String) {
        val idx = selectedParts.indexOfFirst { it.equals(partName, ignoreCase = true) }
        if (idx >= 0) selectedParts.removeAt(idx) else selectedParts.add(partName)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Header with real app icon
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    AppIconBadge(packageName = app.packageName, displayName = app.displayName, size = 48.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${app.displayName} · Choose Parts to Lock",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onSurface
                        )
                        Text(
                            text = "Only selected parts are locked. Chats, DMs & the rest of ${app.displayName} stay open.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.primary
                        )
                    }
                }
            }

            // Known structured parts (if popular app like Instagram, YouTube, Facebook, Snapchat, WhatsApp)
            if (knownParts.isNotEmpty()) {
                item {
                    Text("Built-in parts for ${app.displayName}", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                }
                items(knownParts) { option ->
                    val checked = selectedParts.any { it.equals(option.name, ignoreCase = true) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (checked) palette.primary.copy(alpha = 0.14f) else palette.surfaceAlt,
                        border = BorderStroke(1.dp, if (checked) palette.primary else palette.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { togglePart(option.name) }
                            .testTag("part_option_${option.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${option.name} mode",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.onSurface
                                )
                                Text(option.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                            Switch(checked = checked, onCheckedChange = { togglePart(option.name) })
                        }
                    }
                }
            }

            // Add ANY custom part/tab label inside this app
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (knownParts.isEmpty()) "Choose which specific part / tab to lock" else "Add another specific part / tab",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.onSurface
                    )
                    Text(
                        text = "Enter the tab name, button label, or section title shown in ${app.displayName} (e.g. Reels, Spotlight, Discover, Channels). Everything else stays open.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customPartInput,
                            onValueChange = { customPartInput = it },
                            placeholder = { Text("e.g. Reels, Spotlight, Live") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).testTag("custom_part_input")
                        )
                        Button(
                            onClick = {
                                val cleaned = customPartInput.trim()
                                if (cleaned.isNotBlank() && selectedParts.none { it.equals(cleaned, ignoreCase = true) }) {
                                    selectedParts.add(cleaned)
                                    customPartInput = ""
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(52.dp).testTag("custom_part_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add part")
                        }
                    }

                    // Quick suggestion chips
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppPartCatalog.genericQuickParts
                            .filter { suggestion -> knownParts.none { it.name.equals(suggestion, ignoreCase = true) } }
                            .forEach { suggestion ->
                                val active = selectedParts.any { it.equals(suggestion, ignoreCase = true) }
                                FilterChip(
                                    selected = active,
                                    onClick = { togglePart(suggestion) },
                                    leadingIcon = if (active) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    label = { Text(suggestion) }
                                )
                            }
                    }

                    // Show currently active custom parts as removable chips
                    if (selectedParts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Currently locked parts:", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            selectedParts.forEach { part ->
                                InputChip(
                                    selected = true,
                                    onClick = { togglePart(part) },
                                    label = { Text(part) },
                                    trailingIcon = {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove $part", modifier = Modifier.size(16.dp))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Strict Lock + Keep App Open for Chats toggles
            item {
                StillwaterCard(containerColor = palette.surfaceAlt) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Hide quick break on block popup", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                Text(
                                    text = "Hides the 'Take a 5 min Break' button on the block popup. Explicit pauses started from KouFocus Home still work.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                            Switch(
                                checked = strictLock,
                                onCheckedChange = { strictLock = it },
                                modifier = Modifier.testTag("part_strict_switch")
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Keep app open for chats", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                Text(
                                    text = "Never closes ${app.displayName} or kicks you to Home — only exits the locked part so you can keep chatting.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                            Switch(
                                checked = keepAppOpenForChat,
                                onCheckedChange = { keepAppOpenForChat = it },
                                modifier = Modifier.testTag("part_keep_chat_switch")
                            )
                        }
                    }
                }
            }

            // Save button
            item {
                CreamPrimaryButton(
                    text = if (selectedParts.isEmpty()) "Disable part lock for ${app.displayName}" else "Lock only ${selectedParts.joinToString(", ")}",
                    onClick = {
                        onSave(
                            selectedParts.toList(),
                            selectedParts.isNotEmpty(),
                            strictLock,
                            keepAppOpenForChat
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_app_parts_button")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstalledAppsPartPickerSheet(
    state: StillwaterUiState,
    onDismiss: () -> Unit,
    onPickApp: (packageName: String, displayName: String) -> Unit
) {
    val palette = StillwaterTokens.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    // Combine installed apps from device + popular well-known apps so even emulators show rich options
    val combinedApps = remember(state.installedApps, query) {
        val defaults = listOf(
            "com.instagram.android" to "Instagram",
            "com.google.android.youtube" to "YouTube",
            "com.facebook.katana" to "Facebook",
            "com.facebook.lite" to "Facebook Lite",
            "com.snapchat.android" to "Snapchat",
            "com.whatsapp" to "WhatsApp",
            "com.zhiliaoapp.musically" to "TikTok",
            "com.reddit.frontpage" to "Reddit",
            "com.twitter.android" to "X (Twitter)"
        )
        val merged = linkedMapOf<String, String>()
        state.installedApps.forEach { merged[it.packageName] = it.label }
        defaults.forEach { (pkg, label) -> merged.putIfAbsent(pkg, label) }
        merged.entries
            .map { it.key to it.value }
            .filter { (pkg, label) ->
                query.isBlank() ||
                    label.contains(query, ignoreCase = true) ||
                    pkg.contains(query, ignoreCase = true)
            }
            .sortedBy { it.second.lowercase() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Choose an app to lock a specific part", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
            Text(
                text = "Tap any app icon below. You'll pick only the distracting part to lock — the rest of the app stays open.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search installed apps…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("installed_app_search")
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(380.dp)
            ) {
                items(combinedApps, key = { it.first }) { (pkg, label) ->
                    val existing = state.protectedApps.firstOrNull { it.packageName == pkg }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surfaceAlt,
                        border = BorderStroke(1.dp, palette.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPickApp(pkg, label) }
                            .testTag("pick_app_$pkg")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            AppIconBadge(packageName = pkg, displayName = label, size = 40.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                Text(
                                    text = existing?.surfacesCsv?.takeIf { it.isNotBlank() && existing.feedGuardEnabled }
                                        ?.let { "Locked parts: $it" }
                                        ?: pkg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (existing?.feedGuardEnabled == true) palette.primary else palette.muted
                                )
                            }
                            Text(
                                text = "Choose part",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
