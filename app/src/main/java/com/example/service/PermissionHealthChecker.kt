package com.example.service

import android.Manifest
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

data class PermissionHealth(
    val accessibilitySettingEnabled: Boolean,
    val accessibilityServiceConnected: Boolean,
    val usageAccessGranted: Boolean,
    val overlayGranted: Boolean,
    val notificationListenerGranted: Boolean,
    val deviceAdminGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val postNotificationsGranted: Boolean
) {
    val accessibilityReady: Boolean get() = accessibilitySettingEnabled && accessibilityServiceConnected
    val accessibilityEnabled: Boolean get() = accessibilitySettingEnabled
    val notificationListenerEnabled: Boolean get() = notificationListenerGranted
    val deviceAdminEnabled: Boolean get() = deviceAdminGranted
    val requiredCountGranted: Int
        get() = listOf(accessibilitySettingEnabled, usageAccessGranted, overlayGranted).count { it }
    val totalGrantedCount: Int
        get() = listOf(
            accessibilitySettingEnabled,
            usageAccessGranted,
            overlayGranted,
            notificationListenerGranted,
            deviceAdminGranted,
            batteryOptimizationIgnored,
            postNotificationsGranted
        ).count { it }
    val grantedCount: Int get() = totalGrantedCount
    val totalCount: Int get() = 7

    val issues: List<String>
        get() = buildList {
            if (!accessibilitySettingEnabled) add("Accessibility service is turned off (required for Feed Guard).")
            else if (!accessibilityServiceConnected) add("Accessibility is enabled in Settings, but Android stopped the service—re-toggle it.")
            if (!usageAccessGranted) add("Usage access is missing (needed for Daily Caps and screen-time stats).")
            if (!overlayGranted) add("Display over other apps is off (using fallback Activity instead of floating loan pill).")
            if (!batteryOptimizationIgnored) add("Battery optimisation is still active—OEM killers may pause timers.")
            if (!notificationListenerGranted) add("Notification access is off (Quiet Alerts won't mute alerts).")
            if (!deviceAdminGranted) add("Device admin is off (Tamper Guard uninstall speed-bump is inactive).")
            if (!postNotificationsGranted) add("Notification permission is off (cap warnings & monitor alerts hidden).")
        }
}

class PermissionHealthChecker(private val context: Context) {

    fun checkHealth(): PermissionHealth {
        val accSetting = isAccessibilityEnabledInSettings()
        val accLive = RuntimeEngineState.isAccessibilityConnected.value
        return PermissionHealth(
            accessibilitySettingEnabled = accSetting,
            accessibilityServiceConnected = accLive,
            usageAccessGranted = hasUsageStatsPermission(),
            overlayGranted = Settings.canDrawOverlays(context),
            notificationListenerGranted = isNotificationListenerEnabled(),
            deviceAdminGranted = isDeviceAdminActive(),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(),
            postNotificationsGranted = hasPostNotificationsPermission()
        )
    }

    fun isAccessibilityEnabledInSettings(): Boolean {
        val expected = ComponentName(context, FeedGuardAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            val comp = splitter.next()
            if (comp.equals(expected, ignoreCase = true) ||
                comp.contains(FeedGuardAccessibilityService::class.java.simpleName)
            ) {
                return true
            }
        }
        return false
    }

    fun hasUsageStatsPermission(): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun isNotificationListenerEnabled(): Boolean {
        val listeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        return listeners.contains(context.packageName)
    }

    fun isDeviceAdminActive(): Boolean {
        return try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.isAdminActive(ComponentName(context, StillwaterDeviceAdminReceiver::class.java))
        } catch (_: Exception) {
            false
        }
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun hasPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    // Deep-link Intents
    fun accessibilityIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun usageAccessIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun overlayIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun notificationListenerIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun deviceAdminIntent(): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                ComponentName(context, StillwaterDeviceAdminReceiver::class.java)
            )
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Adds a calm warning before Stillwater can be removed during active pledges or lockdowns."
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun batteryOptimizationIntent(): Intent =
        Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appDetailsIntent(): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun privateDnsIntent(): Intent =
        Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun safeStart(intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openNotificationListenerSettings(): Boolean = safeStart(notificationListenerIntent())

    fun requestDeviceAdmin(): Boolean = safeStart(deviceAdminIntent())

    fun queryLaunchableApps(): List<InstalledAppInfo> {
        return try {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm).toString().ifBlank { pkg }
                    InstalledAppInfo(pkg, label)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
