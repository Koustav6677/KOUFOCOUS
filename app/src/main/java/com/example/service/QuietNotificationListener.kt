package com.example.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.StillwaterApp
import com.example.data.db.ProtectedApp
import com.example.data.prefs.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Cancels notifications from muted packages while Quiet Alerts, Deep Session notification
 * blocking, or an active Routine with Quiet Alerts is enabled.
 */
class QuietNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var settings: UserSettings = UserSettings()
    @Volatile private var mutedPackages: Set<String> = emptySet()
    @Volatile private var koustavStrictEndsAtMs: Long = 0L

    override fun onListenerConnected() {
        super.onListenerConnected()
        val repo = StillwaterApp.from(this).repository
        scope.launch {
            repo.settings.settingsFlow.collectLatest { settings = it }
        }
        scope.launch {
            repo.protectedApps.collectLatest { apps: List<ProtectedApp> ->
                mutedPackages = apps.filter { it.quietAlertsEnabled }.map { it.packageName }.toSet()
            }
        }
        scope.launch {
            repo.lockSessions.collectLatest { sessions ->
                val now = System.currentTimeMillis()
                val activeStrict = sessions
                    .filter { it.active && it.type == "KOUSTAV_STRICT" && it.endAtMs > now }
                    .maxByOrNull { it.endAtMs }
                koustavStrictEndsAtMs = activeStrict?.endAtMs ?: 0L
                RuntimeEngineState.setKoustavStrictActive(activeStrict != null)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        // Koustav Strict Mode: ONLY voice calls are allowed — block ALL message & app notifications!
        val koustavStrictOn = koustavStrictEndsAtMs > System.currentTimeMillis() ||
            RuntimeEngineState.isKoustavStrictActive.value
        if (koustavStrictOn) {
            if (pkg !in RuntimeEngineState.VOICE_CALL_ONLY_PACKAGES) {
                runCatching { cancelNotification(sbn.key) }
            }
            return
        }

        if (pkg in RuntimeEngineState.EMERGENCY_AND_CALL_PACKAGES) return
        if (!settings.masterProtectionEnabled) return

        val deepBlocking = settings.activeDeepSession?.let {
            it.isRunning && !it.isPaused && it.blockNotifications
        } == true

        val shouldMute = (settings.quietAlertsEnabled && pkg in mutedPackages) ||
            (deepBlocking && pkg in mutedPackages)

        if (shouldMute) {
            runCatching { cancelNotification(sbn.key) }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
