package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AppBlocking
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneLocked
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.StillwaterUiState
import com.example.ui.components.StaggeredItem
import com.example.ui.components.StateChip
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens

private data class ProtectionToolEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val active: Boolean
)

private data class ProtectionSection(
    val title: String,
    val tools: List<ProtectionToolEntry>
)

@Composable
fun ShieldHubScreen(
    state: StillwaterUiState,
    onOpenTool: (String) -> Unit,
    onOpenStudy: () -> Unit,
    onOpenFixIt: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var filterActiveOnly by remember { mutableStateOf(false) }
    var permissionsExpanded by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val sections = remember(state) {
        listOf(
            ProtectionSection(
                title = "Total control",
                tools = listOf(
                    ProtectionToolEntry(
                        id = "koustav_strict",
                        title = "Koustav Strict Mode",
                        subtitle = if (state.activeKoustavStrict != null) {
                            "LOCKED · Voice calls only (all messages & apps sealed)"
                        } else {
                            "1h, 2h, 3h or custom · Voice calls ONLY, zero messages"
                        },
                        icon = Icons.Rounded.GppGood,
                        active = state.activeKoustavStrict != null
                    )
                )
            ),
            ProtectionSection(
                title = "Commit to a goal",
                tools = listOf(
                    ProtectionToolEntry(
                        id = "pledge",
                        title = "Make a Commit",
                        subtitle = if (state.activePledge != null) "Active commit locked" else "Lock your chosen protections for 2h–90 days",
                        icon = Icons.Rounded.VerifiedUser,
                        active = state.activePledge != null
                    )
                )
            ),
            ProtectionSection(
                title = "Focus and phone",
                tools = listOf(
                    ProtectionToolEntry(
                        id = "routines",
                        title = "Schedule Blocker",
                        subtitle = "${state.routines.count { it.enabled }} active schedule(s) on your 24h timeline",
                        icon = Icons.Rounded.CalendarMonth,
                        active = state.routines.any { it.enabled }
                    ),
                    ProtectionToolEntry(
                        id = "sealed_hour",
                        title = "Lock My Phone",
                        subtitle = "Seal your phone for 15m–12h · calls always work",
                        icon = Icons.Rounded.PhoneLocked,
                        active = state.activePhoneLock != null || state.settings.sealedRegularEnabled
                    ),
                    ProtectionToolEntry(
                        id = "bare_mode",
                        title = "Monk Mode",
                        subtitle = "Keep only calls, messages, maps & notes reachable",
                        icon = Icons.Rounded.Smartphone,
                        active = state.settings.bareModeEnabled || state.activeMonkSession != null
                    ),
                    ProtectionToolEntry(
                        id = "lockdown",
                        title = "Lockdown",
                        subtitle = "Strict phone-wide seal with Keyholder or mindful escape",
                        icon = Icons.Rounded.Lock,
                        active = state.activeLockdown != null
                    )
                )
            ),
            ProtectionSection(
                title = "Apps and scrolling",
                tools = listOf(
                    ProtectionToolEntry(
                        id = "feed_guard",
                        title = "Feed Guard",
                        subtitle = "Stop Shorts, Reels & TikTok · ${state.remainingBreakMinutes}m break left",
                        icon = Icons.Rounded.FilterList,
                        active = state.settings.feedGuardEnabled
                    ),
                    ProtectionToolEntry(
                        id = "shutters",
                        title = "App Block",
                        subtitle = "Block selected apps for a chosen window",
                        icon = Icons.Rounded.AppBlocking,
                        active = state.activeShutters.isNotEmpty() || state.protectedApps.any { it.shutterBlocked && it.shutterUntilMs > now }
                    ),
                    ProtectionToolEntry(
                        id = "daily_caps",
                        title = "App Limits",
                        subtitle = "${state.protectedApps.count { it.dailyCapMinutes > 0 }} apps with daily minute caps",
                        icon = Icons.Rounded.Timelapse,
                        active = state.protectedApps.any { it.dailyCapMinutes > 0 }
                    ),
                    ProtectionToolEntry(
                        id = "breath_gate",
                        title = "5 Second Pause",
                        subtitle = "Escalating breath pause before opening chosen apps",
                        icon = Icons.Rounded.HourglassEmpty,
                        active = state.settings.breathGateEnabled && state.protectedApps.any { it.breathGateEnabled }
                    ),
                    ProtectionToolEntry(
                        id = "quiet_alerts",
                        title = "Notification Blocker",
                        subtitle = "Quiet noisy app alerts automatically",
                        icon = Icons.Rounded.NotificationsOff,
                        active = state.settings.quietAlertsEnabled
                    )
                )
            ),
            ProtectionSection(
                title = "Study and scroll",
                tools = listOf(
                    ProtectionToolEntry(
                        id = "study_mode",
                        title = "Study Mode",
                        subtitle = "Timed deep focus sessions with distraction lock",
                        icon = Icons.Rounded.School,
                        active = state.settings.activeDeepSession?.isRunning == true
                    ),
                    ProtectionToolEntry(
                        id = "scroll_budget",
                        title = "Scroll Limit",
                        subtitle = "30s rest after ${state.settings.scrollBudgetMinutes} min of continuous scrolling",
                        icon = Icons.Rounded.SwipeVertical,
                        active = state.settings.scrollBudgetEnabled
                    )
                )
            ),
            ProtectionSection(
                title = "Content and device safety",
                tools = listOf(
                    ProtectionToolEntry(
                        id = "clean_net",
                        title = "Clean Net",
                        subtitle = "${state.settings.cleanNetLayersCount} of 4 layers on · includes Urge SOS",
                        icon = Icons.Rounded.PublicOff,
                        active = state.settings.cleanNetEnabled
                    ),
                    ProtectionToolEntry(
                        id = "website_blocker",
                        title = "Website Blocker",
                        subtitle = "Block distracting domains across 6 browsers",
                        icon = Icons.Rounded.Language,
                        active = state.settings.websiteBlockerEnabled
                    ),
                    ProtectionToolEntry(
                        id = "tamper_guard",
                        title = "Tamper Guard",
                        subtitle = "Guard uninstall & accessibility screens while locked",
                        icon = Icons.Rounded.AdminPanelSettings,
                        active = state.settings.tamperGuardEnabled
                    )
                )
            )
        )
    }

    val activeCount = state.activeProtectionsCount

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("protection_hub_screen"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header card: "Your Protection · N/15 Active" + segmented progress
        item {
            StillwaterCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = palette.surfaceAlt,
                borderColor = palette.primary.copy(alpha = 0.30f)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.18f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GppGood,
                                contentDescription = "Protection shield",
                                tint = palette.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Your Protection",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.onSurface
                            )
                            Text(
                                text = "$activeCount/16 Active · All tools free & local",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    // 16-segment progress bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        for (i in 1..16) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (i <= activeCount) palette.primary
                                        else palette.bg
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Filter tabs: All / Active (n)
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    listOf(false to "All (16)", true to "Active ($activeCount)").forEach { (isActiveTab, label) ->
                        val selected = filterActiveOnly == isActiveTab
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.surfaceAlt else palette.surface)
                                .clickable { filterActiveOnly = isActiveTab }
                                .padding(vertical = 10.dp)
                                .testTag(if (isActiveTab) "filter_active" else "filter_all")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) palette.onSurface else palette.muted
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Permissions row ("n/7 granted")
        item {
            StillwaterCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { permissionsExpanded = !permissionsExpanded }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (state.health.accessibilityEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (state.health.accessibilityEnabled) palette.primary else palette.warning
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Permissions",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.onSurface
                            )
                            Text(
                                text = "${state.health.grantedCount}/${state.health.totalCount} granted",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                        }
                        Icon(
                            imageVector = if (permissionsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle permissions details",
                            tint = palette.muted
                        )
                    }
                    AnimatedVisibility(visible = permissionsExpanded) {
                        Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Accessibility, Usage Access, Overlay, Battery Exemption, Notifications, Notification Listener, and Device Admin keep Stillwater reliable.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.primary.copy(alpha = 0.16f),
                                onClick = onOpenFixIt
                            ) {
                                Text(
                                    text = "Open Quick Fix & Permissions →",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.primary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Grouped protection sections
        sections.forEachIndexed { sIdx, section ->
            val visibleTools = if (filterActiveOnly) section.tools.filter { it.active } else section.tools
            if (visibleTools.isNotEmpty()) {
                item(key = "sec_${section.title}") {
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.muted,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                    )
                }
                items(visibleTools.size, key = { visibleTools[it].id }) { tIdx ->
                    val tool = visibleTools[tIdx]
                    StaggeredItem(index = sIdx + tIdx) {
                        StillwaterCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("protection_tool_${tool.id}"),
                            onClick = {
                                if (tool.id == "study_mode") onOpenStudy() else onOpenTool(tool.id)
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (tool.active) palette.primary.copy(alpha = 0.16f)
                                            else palette.surfaceAlt
                                        )
                                ) {
                                    Icon(
                                        imageVector = tool.icon,
                                        contentDescription = tool.title,
                                        tint = if (tool.active) palette.primary else palette.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tool.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.onSurface
                                    )
                                    Text(
                                        text = tool.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                StateChip(active = tool.active)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = palette.muted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
