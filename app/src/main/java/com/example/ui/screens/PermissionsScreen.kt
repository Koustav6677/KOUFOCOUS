package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.service.PermissionHealth
import com.example.service.PermissionHealthChecker
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.HonestyNoticeCard
import com.example.ui.components.SentinelBackdrop
import com.example.ui.components.StaggeredItem
import com.example.ui.components.StateChip
import com.example.ui.components.StillwaterCard
import com.example.ui.theme.StillwaterTokens

private data class PermissionCardModel(
    val id: String,
    val title: String,
    val required: Boolean,
    val granted: Boolean,
    val purpose: String,
    val oemHelp: String,
    val icon: ImageVector,
    val onOpen: () -> Unit
)

@Composable
fun PermissionsScreen(
    health: PermissionHealth,
    checker: PermissionHealthChecker,
    onRefresh: () -> Unit,
    onFinish: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefresh() }

    val cards = listOf(
        PermissionCardModel(
            id = "accessibility",
            title = "Accessibility service",
            required = true,
            granted = health.accessibilitySettingEnabled,
            purpose = "Detects Shorts, Reels, TikTok feeds, Clean Net URLs, and Tamper Guard locally on-device.",
            oemHelp = "Android 13+ sideload tip: Open App Info → ⋮ (top right) → Allow restricted settings first, then return to Settings → Accessibility → Installed apps → KouFocus Feed Guard.",
            icon = Icons.Rounded.AccessibilityNew,
            onOpen = { checker.safeStart(checker.accessibilityIntent()) }
        ),
        PermissionCardModel(
            id = "usage",
            title = "Usage access",
            required = true,
            granted = health.usageAccessGranted,
            purpose = "Reads local foreground app totals for Daily Caps, Today screen time, and Insights.",
            oemHelp = "Go to Settings → Privacy or Special App Access → Usage access → KouFocus → Allow.",
            icon = Icons.Rounded.QueryStats,
            onOpen = { checker.safeStart(checker.usageAccessIntent()) }
        ),
        PermissionCardModel(
            id = "overlay",
            title = "Display over other apps",
            required = true,
            granted = health.overlayGranted,
            purpose = "Shows the floating break countdown pill and fast block screen (falls back to an Activity if off).",
            oemHelp = "Samsung/Xiaomi/Pixel: Settings → Apps → Special access → Appear on top / Display pop-up windows → KouFocus.",
            icon = Icons.Rounded.Layers,
            onOpen = { checker.safeStart(checker.overlayIntent()) }
        ),
        PermissionCardModel(
            id = "notification_access",
            title = "Notification access",
            required = false,
            granted = health.notificationListenerGranted,
            purpose = "Powers Quiet Alerts so chosen apps stay silent during Study Mode and Koustav Strict Mode.",
            oemHelp = "Settings → Notifications → Notification read, reply & control / Device & app notifications → KouFocus.",
            icon = Icons.Rounded.NotificationsOff,
            onOpen = { checker.safeStart(checker.notificationListenerIntent()) }
        ),
        PermissionCardModel(
            id = "device_admin",
            title = "Device admin",
            required = false,
            granted = health.deviceAdminGranted,
            purpose = "Adds a calm confirmation warning before KouFocus can be uninstalled during a Commit or Lockdown.",
            oemHelp = "Settings → Security → Device admin apps → KouFocus Tamper Guard → Activate.",
            icon = Icons.Rounded.AdminPanelSettings,
            onOpen = { checker.safeStart(checker.deviceAdminIntent()) }
        ),
        PermissionCardModel(
            id = "battery",
            title = "Ignore battery optimisation",
            required = false,
            granted = health.batteryOptimizationIgnored,
            purpose = "Prevents OEM battery savers from killing your exact break timers or Feed Guard in the background.",
            oemHelp = "Pixel/Xiaomi/Oppo/Vivo: Set App battery usage to Unrestricted and enable Auto-start if available.",
            icon = Icons.Rounded.BatterySaver,
            onOpen = { checker.safeStart(checker.batteryOptimizationIntent()) }
        ),
        PermissionCardModel(
            id = "post_notifications",
            title = "Post notifications",
            required = false,
            granted = health.postNotificationsGranted,
            purpose = "Delivers 80% Daily Cap warnings, Deep Session completion notes, and service health alerts.",
            oemHelp = "Tap Grant below, or open App Info → Notifications → Allow.",
            icon = Icons.Rounded.NotificationsActive,
            onOpen = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    checker.safeStart(checker.appDetailsIntent())
                }
            }
        )
    )

    SentinelBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                text = "Local Permissions",
                style = MaterialTheme.typography.headlineLarge,
                color = palette.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Everything stays strictly on your phone. Grant what you want now — you can always revisit in Fix-It.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (!health.accessibilitySettingEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item(key = "restricted_settings_guide") {
                    RestrictedSettingsUnlockCard(
                        onOpenAppInfo = { checker.safeStart(checker.appDetailsIntent()) },
                        onOpenAccessibility = { checker.safeStart(checker.accessibilityIntent()) }
                    )
                }
            }
            itemsIndexed(cards) { idx, item ->
                StaggeredItem(index = idx) {
                    PermissionItemCard(item = item, onOpenAppInfo = { checker.safeStart(checker.appDetailsIntent()) })
                }
            }
            item {
                HonestyNoticeCard()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            CreamPrimaryButton(
                text = "Allow all to finish (${health.totalGrantedCount}/7)",
                onClick = onFinish,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("permissions_finish_button")
            )
        }
    }
    }
}

@Composable
private fun RestrictedSettingsUnlockCard(
    onOpenAppInfo: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    val palette = StillwaterTokens.palette
    StillwaterCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("restricted_settings_unlock_card"),
        containerColor = palette.surfaceAlt,
        borderColor = palette.warning.copy(alpha = 0.5f)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Seeing \"Restricted setting\" in Accessibility?",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.warning
            )
            Text(
                text = "Android 13–16 shows this once for every app installed outside Google Play. KouFocus is 100% local with backups & insecure HTTP disabled—it cannot bypass this OS check automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "1. Tap \"Open App Info\" below.",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSurface
                )
                Text(
                    text = "2. Tap ⋮ (top-right corner) → Allow restricted settings.",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSurface
                )
                Text(
                    text = "3. Return here, tap \"Open Accessibility\", and turn on KouFocus Feed Guard.",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSurface
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onOpenAppInfo,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("restricted_open_app_info_button")
                ) {
                    Text("Open App Info")
                }
                OutlinedButton(
                    onClick = onOpenAccessibility,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("restricted_open_accessibility_button")
                ) {
                    Text("Open Accessibility")
                }
            }
        }
    }
}

@Composable
private fun PermissionItemCard(
    item: PermissionCardModel,
    onOpenAppInfo: () -> Unit
) {
    val palette = StillwaterTokens.palette
    var helpExpanded by remember { mutableStateOf(false) }

    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (item.granted) Icons.Rounded.CheckCircle else item.icon,
                    contentDescription = item.title,
                    tint = if (item.granted) palette.success else palette.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.onSurface
                        )
                        if (item.required) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Required",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.accent
                            )
                        }
                    }
                }
                StateChip(
                    active = item.granted,
                    activeLabel = "Granted",
                    inactiveLabel = "Off"
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.purpose,
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { helpExpanded = !helpExpanded }
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        text = "Can't find it?",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.muted
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = "Toggle OEM help",
                        tint = palette.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                OutlinedButton(
                    onClick = item.onOpen,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("permission_open_${item.id}")
                ) {
                    Text(if (item.granted) "Review" else "Enable")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                }
            }
            AnimatedVisibility(visible = helpExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .background(palette.surfaceAlt, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = item.oemHelp,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSurface
                    )
                    if (item.id == "accessibility") {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenAppInfo,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Open Stillwater App Info")
                        }
                    }
                }
            }
        }
    }
}
