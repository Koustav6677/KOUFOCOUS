package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.HonestyNoticeCard
import com.example.ui.components.SentinelBackdrop
import com.example.ui.components.StateChip
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.TabularTimerStyle
import kotlinx.coroutines.delay

/**
 * Koustav Strict Mode:
 * Total phone lock with 1 hour, 2 hour, 3 hour presets + Custom Timing Mode.
 * ONLY voice calls & emergency dialer are allowed.
 * ALL messages (SMS, WhatsApp, Instagram, Telegram, etc.), social apps, YouTube,
 * browsers, and non-call notifications are strictly blocked until the timer finishes.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KoustavStrictModeScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit,
    onOpenKeyholder: () -> Unit = {}
) {
    val palette = StillwaterTokens.palette
    val context = LocalContext.current
    val active = state.activeKoustavStrict

    var selectedMinutes by remember { mutableIntStateOf(60) } // default 1 hour
    var showCustomDialog by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var keyholderCode by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(active?.id) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val remainingSec = active?.let { ((it.endAtMs - nowMs) / 1_000L).coerceAtLeast(0L) } ?: 0L
    val remH = remainingSec / 3600L
    val remM = (remainingSec % 3600L) / 60L
    val remS = remainingSec % 60L

    val presets = listOf(
        60 to "1 Hour",
        120 to "2 Hours",
        180 to "3 Hours"
    )

    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Koustav Strict Mode", style = MaterialTheme.typography.headlineSmall) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("koustav_strict_back")) {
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
                    .padding(padding)
                    .testTag("koustav_strict_screen"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero status card
                item {
                    StillwaterCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (active != null) palette.danger.copy(alpha = 0.14f) else palette.surfaceAlt,
                        borderColor = if (active != null) palette.danger.copy(alpha = 0.45f) else palette.primary.copy(alpha = 0.35f)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active != null) palette.danger.copy(alpha = 0.20f)
                                            else palette.primary.copy(alpha = 0.18f)
                                        )
                                ) {
                                    Icon(
                                        imageVector = if (active != null) Icons.Rounded.Lock else Icons.Rounded.GppGood,
                                        contentDescription = "Koustav Strict Mode",
                                        tint = if (active != null) palette.danger else palette.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Koustav Strict Mode",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = palette.onSurface
                                    )
                                    Text(
                                        text = "Total phone lock · Voice calls ONLY",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (active != null) palette.danger else palette.primary
                                    )
                                }
                                StateChip(
                                    active = active != null,
                                    activeLabel = "LOCKED",
                                    inactiveLabel = "READY",
                                    activeColor = palette.danger
                                )
                            }

                            if (active != null && remainingSec > 0L) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = String.format("%02d:%02d:%02d", remH, remM, remS),
                                    style = TabularTimerStyle.copy(
                                        fontSize = MaterialTheme.typography.displayMedium.fontSize,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = palette.danger,
                                    modifier = Modifier.testTag("koustav_strict_countdown")
                                )
                                Text(
                                    text = "Remaining · Only voice calls can be made or answered. All messages, chats, notifications, and apps are sealed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.onSurface
                                )
                                OutlinedButton(
                                    onClick = {
                                        val dial = Intent(Intent.ACTION_DIAL).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        }
                                        runCatching { context.startActivity(dial) }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("koustav_strict_dialer_shortcut")
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Open Phone Dialer")
                                }
                            } else {
                                Text(
                                    text = "Hands total phone control to KouFocus for your chosen duration. Every messaging app (WhatsApp, SMS, Instagram), YouTube, browser, and alert is completely blocked — ONLY voice calls work.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                        }
                    }
                }

                // Duration picker (when not active)
                if (active == null || remainingSec == 0L) {
                    item {
                        StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Choose duration",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = palette.primary.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = formatDurationLabel(selectedMinutes.toLong()),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = palette.primary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    presets.forEach { (mins, label) ->
                                        val isSelected = selectedMinutes == mins
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { selectedMinutes = mins },
                                            label = {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    modifier = Modifier.padding(vertical = 6.dp)
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = palette.primary.copy(alpha = 0.22f),
                                                selectedLabelColor = palette.primary
                                            ),
                                            modifier = Modifier.testTag("koustav_strict_preset_${mins}m")
                                        )
                                    }
                                    FilterChip(
                                        selected = presets.none { it.first == selectedMinutes },
                                        onClick = { showCustomDialog = true },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Schedule,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = if (presets.none { it.first == selectedMinutes }) {
                                                    "Custom (${formatDurationLabel(selectedMinutes.toLong())})"
                                                } else {
                                                    "Custom timing"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                modifier = Modifier.padding(vertical = 6.dp)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = palette.primary.copy(alpha = 0.22f),
                                            selectedLabelColor = palette.primary
                                        ),
                                        modifier = Modifier.testTag("koustav_strict_custom_timing")
                                    )
                                }

                                if (!state.health.accessibilityEnabled) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = palette.warning.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = palette.warning)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Enable KouFocus Accessibility Service first in Quick Fix so Koustav Strict Mode can lock your apps.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.onSurface
                                            )
                                        }
                                    }
                                }

                                CreamPrimaryButton(
                                    text = "Start Koustav Strict Mode (${formatDurationLabel(selectedMinutes.toLong())})",
                                    leadingIcon = Icons.Rounded.Lock,
                                    onClick = { showConfirmDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("koustav_strict_start_button")
                                )
                            }
                        }
                    }
                } else {
                    // Keyholder emergency unlock card while locked
                    item {
                        StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "No self-cancel until timer ends",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.onSurface
                                    )
                                }
                                if (state.keyholder != null) {
                                    Text(
                                        text = "Only a 6-digit code from ${state.keyholder.contactName} can unlock early.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = keyholderCode,
                                            onValueChange = { keyholderCode = it.filter(Char::isDigit).take(6) },
                                            label = { Text("6-digit Keyholder code") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                val ok = vm.tryUnlockKoustavStrictWithKeyholder(keyholderCode)
                                                if (!ok) vm.showSnack("Invalid Keyholder code")
                                                else keyholderCode = ""
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Text("Unlock")
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "No Keyholder configured — Koustav Strict Mode stays locked until the countdown hits 00:00:00.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                    TextButton(onClick = onOpenKeyholder) {
                                        Text("Configure Keyholder (for future sessions)", color = palette.primary)
                                    }
                                }
                            }
                        }
                    }
                }

                // Clear rules breakdown
                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "What happens in Koustav Strict Mode",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.onSurface
                            )
                            StrictRuleRow(
                                icon = Icons.Rounded.Call,
                                iconTint = palette.success,
                                title = "Allowed: Voice calls ONLY",
                                subtitle = "Incoming & outgoing phone calls, emergency calls, and your Phone Dialer always stay reachable."
                            )
                            StrictRuleRow(
                                icon = Icons.Rounded.Block,
                                iconTint = palette.danger,
                                title = "Blocked: ALL messages & apps",
                                subtitle = "WhatsApp, SMS/Google Messages, Instagram, YouTube, Telegram, browsers, games, and Settings are strictly locked (overrides normal chat allowances)."
                            )
                            StrictRuleRow(
                                icon = Icons.Rounded.NotificationsOff,
                                iconTint = palette.warning,
                                title = "Silenced: All message notifications",
                                subtitle = "Non-call notifications are automatically dismissed while Koustav Strict Mode is active (requires Notification Access)."
                            )
                        }
                    }
                }

                item { HonestyNoticeCard() }
            }
        }
    }

    if (showCustomDialog) {
        CustomTimingDialog(
            title = "Custom Koustav Strict timing",
            showDays = false,
            initialTotalMinutes = selectedMinutes.toLong(),
            maxMinutes = 24L * 60L,
            onDismiss = { showCustomDialog = false },
            onConfirm = { mins ->
                selectedMinutes = mins.toInt().coerceIn(5, 24 * 60)
                showCustomDialog = false
            }
        )
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("Activate Koustav Strict Mode?") },
            text = {
                Text(
                    "Your phone will be locked for ${formatDurationLabel(selectedMinutes.toLong())}. " +
                        "ONLY voice calls will work. WhatsApp, SMS, Instagram, YouTube, and all other apps & message notifications will be blocked until the timer finishes."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        vm.startKoustavStrictMode(selectedMinutes)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger)
                ) {
                    Text("Lock Phone Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StrictRuleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String
) {
    val palette = StillwaterTokens.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.16f))
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )
        }
    }
}
