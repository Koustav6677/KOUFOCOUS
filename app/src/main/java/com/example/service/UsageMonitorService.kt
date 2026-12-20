package com.example.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.StillwaterApp
import com.example.data.StillwaterRepository
import com.example.data.db.UsageDaily
import com.example.data.prefs.BreakCountingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Low-priority ForegroundService (START_STICKY) that runs a 1-second precision loop while
 * time-based tools are active:
 * - Ticks active Feed Guard Breaks (either Wall-clock or Only-while-watching per settings).
 * - Auto-re-enables Feed Guard at 0 with "Feed Guard re-enabled" toast/notification & re-block.
 * - Ticks active Study Mode sessions persisted in DataStore.
 * - Polls UsageStatsManager every 15s for App Limits (80% warning, 100% enforcement).
 */
class UsageMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loopJob: Job? = null
    private lateinit var repository: StillwaterRepository
    private lateinit var overlayController: BlockOverlayController
    private lateinit var permissions: PermissionHealthChecker

    override fun onCreate() {
        super.onCreate()
        val container = StillwaterApp.from(this)
        repository = container.repository
        overlayController = container.overlayController
        permissions = container.permissions
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafe()
        if (loopJob == null || loopJob?.isActive != true) {
            loopJob = scope.launch { runMonitorLoop() }
        }
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, StillwaterApp.CHANNEL_MONITOR)
            .setContentTitle("KouFocus is keeping distractions away")
            .setContentText("Focus guard & gentle class reminders active.")
            .setSmallIcon(R.drawable.ic_stat_stillwater)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private suspend fun runMonitorLoop() {
        var tickCounter = 0
        while (scope.isActive) {
            try {
                tickCounter++
                handleBreakTick()
                handleDeepSessionTick()

                if (tickCounter % 15 == 1) {
                    pollUsageStatsAndCaps()
                }
                if (tickCounter % 30 == 2) {
                    StillwaterApp.from(this@UsageMonitorService)
                        .scheduleManager
                        .checkDueClassReminders(this@UsageMonitorService, repository)
                }
                if (tickCounter % 60 == 0) {
                    repository.evaluateDailyStreak()
                }
            } catch (_: Throwable) {
            }
            delay(1_000L)
        }
    }

    private suspend fun handleBreakTick() {
        val activeBreak = repository.db.reelLoanDao().getActiveLoanOnce()
        val settings = repository.settings.getSnapshot()
        if (activeBreak == null) {
            RuntimeEngineState.updateActiveBreak(null, settings.breakCountingMode)
            if (RuntimeEngineState.liveLoanPill.value.visible) {
                overlayController.hideLoanPill()
            }
            return
        }

        RuntimeEngineState.updateActiveBreak(activeBreak, settings.breakCountingMode)
        val onFeed = RuntimeEngineState.isOnShortVideoFeed.value
        val shouldTick = settings.breakCountingMode == BreakCountingMode.WALL_CLOCK || onFeed

        if (shouldTick) {
            val updated = repository.tickActiveBreak(deltaSeconds = 1)
            if (updated != null) {
                if (!updated.active || updated.usedSeconds >= updated.grantedSeconds) {
                    val wasOnFeed = RuntimeEngineState.isOnShortVideoFeed.value
                    val targetPkg = updated.packageName.ifBlank {
                        RuntimeEngineState.activeFeedPackage.value.ifBlank {
                            RuntimeEngineState.currentForegroundPackage.value
                        }
                    }
                    overlayController.hideLoanPill()
                    RuntimeEngineState.updateOnShortVideoFeed(false)
                    RuntimeEngineState.emitShieldToast("Feed Guard re-enabled")
                    RuntimeEngineState.notifyBreakExpired(targetPkg)

                    postGentleAlert(
                        id = 2002,
                        title = "Feed Guard re-enabled",
                        body = "Your pause time ended. Shorts & Reels are blocked again."
                    )

                    repository.logBlockEvent(
                        packageName = targetPkg,
                        surface = "break_ended",
                        ruleMatched = "break_timer_zero",
                        actionTaken = "FEED_GUARD_RESUMED"
                    )

                    if (wasOnFeed && !RuntimeEngineState.isAccessibilityConnected.value) {
                        overlayController.showBlockScreen(
                            mode = BlockScreenMode.FEED_GUARD,
                            packageName = targetPkg,
                            surface = "break_ended",
                            headline = "Time's up — Feed Guard is back ON.",
                            subtitle = "Your pause ended. Back to what you meant to do.",
                            canBorrowLoan = false,
                            borrowDisabledReason = "Pause just ended"
                        )
                    }
                } else {
                    overlayController.showOrUpdateLoanPill(
                        grantedSeconds = updated.grantedSeconds,
                        usedSeconds = updated.usedSeconds,
                        isOnFeed = onFeed || settings.breakCountingMode == BreakCountingMode.WALL_CLOCK,
                        packageName = updated.packageName
                    )
                }
            }
        } else {
            overlayController.showOrUpdateLoanPill(
                grantedSeconds = activeBreak.grantedSeconds,
                usedSeconds = activeBreak.usedSeconds,
                isOnFeed = false,
                packageName = activeBreak.packageName
            )
        }
    }

    private suspend fun handleDeepSessionTick() {
        val settings = repository.settings.getSnapshot()
        val session = settings.activeDeepSession ?: return
        if (!session.isRunning || session.isPaused) return

        val nextRemaining = (session.remainingSeconds - 1).coerceAtLeast(0)
        if (nextRemaining <= 0) {
            repository.recordStudySession(
                subjectId = session.subjectId,
                subjectName = session.subjectName,
                plannedMinutes = session.plannedMinutes,
                completedMinutes = session.plannedMinutes,
                startedAtMs = session.startedAtMs,
                taskId = session.taskId
            )
            repository.settings.saveActiveDeepSession(
                session.copy(remainingSeconds = 0, isRunning = false, isPaused = false)
            )
            postGentleAlert(
                id = 2001,
                title = "Study session complete",
                body = "${session.plannedMinutes} minutes of ${session.subjectName} logged."
            )
        } else {
            repository.settings.saveActiveDeepSession(session.copy(remainingSeconds = nextRemaining))
        }
    }

    private suspend fun pollUsageStatsAndCaps() {
        if (!permissions.hasUsageStatsPermission()) return
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val settings = repository.settings.getSnapshot()
        val dateKey = repository.currentDateKey(settings.newDayHour)

        val nowDate = LocalDate.now()
        val startOfDayMs = java.time.LocalDateTime.now().let { ldt ->
            val baseDate = if (ldt.hour < settings.newDayHour) nowDate.minusDays(1) else nowDate
            baseDate.atTime(settings.newDayHour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        val now = System.currentTimeMillis()
        val aggregated = computeTodayForegroundMs(usm, startOfDayMs, now)

        val protectedByPkg = repository.db.protectedAppDao().getAllOnce().associateBy { it.packageName }
        val pm = packageManager

        var totalDayMinutes = 0
        for ((pkg, totalMs) in aggregated) {
            if (pkg == packageName || RuntimeEngineState.isInfrastructurePackage(pkg)) continue
            val totalMinutes = (totalMs / 60_000L).toInt()
            if (totalMinutes <= 0) continue
            totalDayMinutes += totalMinutes

            val existing = repository.db.usageDailyDao().getOnce(dateKey, pkg)
            val appRule = protectedByPkg[pkg]
            val displayName = appRule?.displayName ?: runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)

            var warned80 = existing?.capWarned80 == true
            var reached100 = existing?.capReached100 == true

            if (appRule != null && appRule.dailyCapMinutes > 0) {
                val threshold80 = (appRule.dailyCapMinutes * 0.8f).toInt().coerceAtLeast(1)
                if (appRule.dailyCapWarn80 && !warned80 && totalMinutes >= threshold80 && totalMinutes < appRule.dailyCapMinutes) {
                    warned80 = true
                    postGentleAlert(
                        id = 3000 + pkg.hashCode().and(0xFF),
                        title = "80% of daily limit for $displayName",
                        body = "$totalMinutes of ${appRule.dailyCapMinutes} minutes used today."
                    )
                }
                if (totalMinutes >= appRule.dailyCapMinutes) {
                    reached100 = true
                }
            }

            repository.upsertUsageDaily(
                UsageDaily(
                    dateKey = dateKey,
                    packageName = pkg,
                    displayName = displayName,
                    totalMinutes = totalMinutes,
                    capWarned80 = warned80,
                    capReached100 = reached100
                )
            )
        }

        // Daily Screen Time Guard (keep total daily phone screen time low)
        if (settings.dailyScreenTimeCapEnabled && settings.dailyScreenTimeCapMinutes > 0) {
            val capMin = settings.dailyScreenTimeCapMinutes
            val exceeded = totalDayMinutes >= capMin
            RuntimeEngineState.setDailyScreenCapReached(dateKey, exceeded)

            val warn80Key = "${dateKey}_80"
            val reach100Key = "${dateKey}_100"
            val threshold80 = (capMin * 0.8f).toInt().coerceAtLeast(1)
            if (exceeded && settings.lastScreenTimeAlertKey != reach100Key) {
                repository.settings.setLastScreenTimeAlertKey(reach100Key)
                postGentleAlert(
                    id = 3901,
                    title = "Daily screen time cap reached (${totalDayMinutes}m)",
                    body = if (settings.dailyScreenTimeLockOverCap) {
                        "Keeping screen time low: non-essential apps are resting until tomorrow."
                    } else {
                        "You hit your ${capMin}m daily screen time limit. Put your phone down to protect your focus."
                    }
                )
            } else if (!exceeded && totalDayMinutes >= threshold80 && settings.lastScreenTimeAlertKey != warn80Key && settings.lastScreenTimeAlertKey != reach100Key) {
                repository.settings.setLastScreenTimeAlertKey(warn80Key)
                postGentleAlert(
                    id = 3900,
                    title = "Screen time at 80% (${totalDayMinutes}m / ${capMin}m)",
                    body = "Slow down now to keep today's screen time low."
                )
            }
        } else {
            RuntimeEngineState.setDailyScreenCapReached(dateKey, false)
        }
    }

    private fun computeTodayForegroundMs(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long
    ): Map<String, Long> {
        val durations = mutableMapOf<String, Long>()
        val openStarts = mutableMapOf<String, Long>()
        val ev = UsageEvents.Event()
        val events = runCatching { usm.queryEvents(startMs, endMs) }.getOrNull()
        if (events != null) {
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val pkg = ev.packageName ?: continue
                when (ev.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        if (!openStarts.containsKey(pkg)) {
                            openStarts[pkg] = ev.timeStamp
                        }
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        val started = openStarts.remove(pkg) ?: continue
                        val delta = (ev.timeStamp - started).coerceAtLeast(0L)
                        durations[pkg] = (durations[pkg] ?: 0L) + delta
                    }
                }
            }
            // Close any currently foregrounded app up to now
            openStarts.forEach { (pkg, started) ->
                val delta = (endMs - started).coerceIn(0L, 4L * 60L * 60L * 1000L)
                durations[pkg] = (durations[pkg] ?: 0L) + delta
            }
        }
        return durations.filterValues { it >= 60_000L }
    }

    private fun postGentleAlert(id: Int, title: String, body: String) {
        if (!permissions.hasPostNotificationsPermission()) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(this, StillwaterApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_stillwater)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        nm.notify(id, notif)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, UsageMonitorService::class.java)
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
