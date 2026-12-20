package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.example.data.StillwaterRepository
import com.example.data.db.StillwaterDatabase
import com.example.data.prefs.SettingsStore
import com.example.domain.WrenCoachClient
import com.example.service.BlockOverlayController
import com.example.service.PermissionHealthChecker
import com.example.service.ScheduleManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: StillwaterDatabase by lazy { StillwaterDatabase.build(appContext) }
    val settingsStore: SettingsStore by lazy { SettingsStore(appContext) }
    val repository: StillwaterRepository by lazy { StillwaterRepository(database, settingsStore) }
    val permissions: PermissionHealthChecker by lazy { PermissionHealthChecker(appContext) }
    val overlayController: BlockOverlayController by lazy { BlockOverlayController(appContext, repository) }
    val scheduleManager: ScheduleManager by lazy { ScheduleManager(appContext) }
    val coachClient: WrenCoachClient by lazy { WrenCoachClient() }
}

class StillwaterApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannels()
        container.appScope.launch {
            container.repository.seedDefaultsIfEmpty()
            container.repository.evaluateDailyStreak()
            container.scheduleManager.ensureScheduled()
            container.scheduleManager.rescheduleClassReminders(container.repository)
        }
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val monitor = NotificationChannel(
            CHANNEL_MONITOR,
            getString(R.string.channel_monitor_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_monitor_desc)
            setShowBadge(false)
        }
        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            getString(R.string.channel_alerts_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.channel_alerts_desc)
        }
        val classReminders = NotificationChannel(
            CHANNEL_CLASS_REMINDERS,
            getString(R.string.channel_class_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_class_desc)
            enableVibration(true)
            setShowBadge(true)
        }
        nm.createNotificationChannel(monitor)
        nm.createNotificationChannel(alerts)
        nm.createNotificationChannel(classReminders)
    }

    companion object {
        const val CHANNEL_MONITOR = "stillwater_monitor"
        const val CHANNEL_ALERTS = "stillwater_alerts"
        const val CHANNEL_CLASS_REMINDERS = "koufocus_class_reminders"

        fun from(context: Context): AppContainer {
            return (context.applicationContext as StillwaterApp).container
        }
    }
}
