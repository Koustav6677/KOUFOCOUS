package com.example.service

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.StillwaterApp
import com.example.data.StillwaterRepository
import com.example.data.db.ClassSession
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

class BootAndScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val container = StillwaterApp.from(context)
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            ACTION_ROUTINE_TICK -> {
                container.scheduleManager.ensureScheduled()
                UsageMonitorService.start(context)
                val pending = goAsync()
                container.appScope.launch {
                    try {
                        container.scheduleManager.rescheduleClassReminders(container.repository)
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_CLASS_REMINDER -> {
                val classId = intent.getLongExtra(EXTRA_CLASS_ID, -1L)
                val isPreReminder = intent.getBooleanExtra(EXTRA_IS_PRE_REMINDER, true)
                val leadMinutes = intent.getIntExtra(EXTRA_LEAD_MINUTES, 10)
                val pending = goAsync()
                container.appScope.launch {
                    try {
                        val sessions = container.repository.getScheduledClassSessionsOnce()
                        val target = sessions.firstOrNull { it.id == classId }
                        val settings = container.repository.settings.getSnapshot()
                        if (target != null && settings.classReminderEnabled) {
                            val todayKey = LocalDate.now().toString()
                            val dedupKey = "$todayKey:${target.id}:${if (isPreReminder) "PRE_$leadMinutes" else "START"}"
                            if (settings.lastClassNotifKey != dedupKey) {
                                container.repository.settings.setLastClassNotifKey(dedupKey)
                                ClassReminderNotifier.postGentleClassNotification(
                                    context = context,
                                    session = target,
                                    isPreReminder = isPreReminder,
                                    leadMinutes = leadMinutes
                                )
                            }
                        }
                        container.scheduleManager.rescheduleClassReminders(container.repository)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_ROUTINE_TICK = "com.example.stillwater.ACTION_ROUTINE_TICK"
        const val ACTION_CLASS_REMINDER = "com.example.koufocus.ACTION_CLASS_REMINDER"
        const val EXTRA_CLASS_ID = "extra_class_id"
        const val EXTRA_IS_PRE_REMINDER = "extra_is_pre_reminder"
        const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"
    }
}

class RoutineMaintenanceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = StillwaterApp.from(applicationContext)
        container.repository.evaluateDailyStreak()
        container.scheduleManager.checkDueClassReminders(applicationContext, container.repository)
        container.scheduleManager.rescheduleClassReminders(container.repository)
        val settings = container.repository.settings.getSnapshot()
        if (settings.masterProtectionEnabled) {
            UsageMonitorService.start(applicationContext)
        }
        return Result.success()
    }
}

data class UpcomingClassTrigger(
    val session: ClassSession,
    val triggerAtMs: Long,
    val classStartAtMs: Long,
    val isPreReminder: Boolean,
    val leadMinutes: Int
)

object ClassReminderNotifier {
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        if (minuteOfDay < 0) return "Flexible / Not set"
        val t = LocalTime.of((minuteOfDay / 60).coerceIn(0, 23), (minuteOfDay % 60).coerceIn(0, 59))
        return t.format(timeFormatter)
    }

    /**
     * Posts ONLY a gentle slide-down heads-up notification (never covers the screen or blocks apps).
     */
    fun postGentleClassNotification(
        context: Context,
        session: ClassSession,
        isPreReminder: Boolean,
        leadMinutes: Int
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val modeLabel = if (session.mode == "OFFLINE") "Offline Class (at class)" else "Online Class (from home)"
        val timeLabel = formatMinuteOfDay(session.startMinuteOfDay)

        val title = if (isPreReminder) {
            "Gentle Class Reminder · ${session.subject}"
        } else {
            "${session.subject} Class Starting Now"
        }

        val body = if (isPreReminder) {
            "Your ${session.subject} $modeLabel is at $timeLabel (starts in $leadMinutes min). Please get ready to join!"
        } else {
            "Your ${session.subject} $modeLabel ($timeLabel) is starting now. You can join there calmly."
        }

        val openIntent = PendingIntent.getActivity(
            context,
            8800 + (session.id.toInt() and 0xFF),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_classes_tab", true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, StillwaterApp.CHANNEL_CLASS_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_stillwater)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        val notifId = 7200 + ((session.id.toInt() * 7 + if (isPreReminder) 1 else 2) and 0x3FF)
        nm.notify(notifId, notification)
    }
}

class ScheduleManager(private val context: Context) {
    fun ensureScheduled() {
        val work = PeriodicWorkRequestBuilder<RoutineMaintenanceWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "stillwater_maintenance",
            ExistingPeriodicWorkPolicy.KEEP,
            work
        )
        scheduleNextExactAlarm(triggerAtMs = System.currentTimeMillis() + 30 * 60_000L)
    }

    fun scheduleNextExactAlarm(triggerAtMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            404,
            Intent(context, BootAndScheduleReceiver::class.java).setAction(BootAndScheduleReceiver.ACTION_ROUTINE_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        scheduleWakeAlarm(am, triggerAtMs, pi)
    }

    suspend fun rescheduleClassReminders(repository: StillwaterRepository) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val cancelPi = PendingIntent.getBroadcast(
            context,
            405,
            Intent(context, BootAndScheduleReceiver::class.java).setAction(BootAndScheduleReceiver.ACTION_CLASS_REMINDER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        )
        val settings = repository.settings.getSnapshot()
        if (!settings.classReminderEnabled) {
            if (cancelPi != null) am.cancel(cancelPi)
            return
        }

        val sessions = repository.getScheduledClassSessionsOnce()
        val next = findNextUpcomingTrigger(
            sessions = sessions,
            defaultLeadMinutes = settings.classReminderMinutesBefore,
            includeStartAlert = settings.classReminderAtStart,
            now = LocalDateTime.now()
        ) ?: run {
            if (cancelPi != null) am.cancel(cancelPi)
            return
        }

        val pi = PendingIntent.getBroadcast(
            context,
            405,
            Intent(context, BootAndScheduleReceiver::class.java).apply {
                action = BootAndScheduleReceiver.ACTION_CLASS_REMINDER
                putExtra(BootAndScheduleReceiver.EXTRA_CLASS_ID, next.session.id)
                putExtra(BootAndScheduleReceiver.EXTRA_IS_PRE_REMINDER, next.isPreReminder)
                putExtra(BootAndScheduleReceiver.EXTRA_LEAD_MINUTES, next.leadMinutes)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        scheduleWakeAlarm(am, next.triggerAtMs, pi)
    }

    /**
     * Fallback check called every ~30s by UsageMonitorService and WorkManager so reminders fire smoothly
     * even if exact alarm was delayed by battery saver.
     */
    suspend fun checkDueClassReminders(context: Context, repository: StillwaterRepository) {
        val settings = repository.settings.getSnapshot()
        if (!settings.classReminderEnabled) return

        val now = LocalDateTime.now()
        val todayDow = now.dayOfWeek.value
        val nowMinuteOfDay = now.hour * 60 + now.minute
        val todayKey = now.toLocalDate().toString()
        val sessions = repository.getScheduledClassSessionsOnce().filter { it.dayOfWeek == todayDow }

        for (s in sessions) {
            if (s.startMinuteOfDay < 0) continue
            val lead = (s.customLeadMinutes ?: settings.classReminderMinutesBefore).coerceIn(1, 120)
            val preMinute = s.startMinuteOfDay - lead

            if (nowMinuteOfDay == preMinute) {
                val key = "$todayKey:${s.id}:PRE_$lead"
                if (settings.lastClassNotifKey != key) {
                    repository.settings.setLastClassNotifKey(key)
                    ClassReminderNotifier.postGentleClassNotification(context, s, true, lead)
                }
            }
            if (settings.classReminderAtStart && nowMinuteOfDay == s.startMinuteOfDay) {
                val key = "$todayKey:${s.id}:START"
                if (settings.lastClassNotifKey != key) {
                    repository.settings.setLastClassNotifKey(key)
                    ClassReminderNotifier.postGentleClassNotification(context, s, false, lead)
                }
            }
        }
    }

    fun findNextUpcomingTrigger(
        sessions: List<ClassSession>,
        defaultLeadMinutes: Int,
        includeStartAlert: Boolean,
        now: LocalDateTime = LocalDateTime.now()
    ): UpcomingClassTrigger? {
        if (sessions.isEmpty()) return null
        val zone = ZoneId.systemDefault()
        val nowMs = now.atZone(zone).toInstant().toEpochMilli()
        val candidates = mutableListOf<UpcomingClassTrigger>()

        for (s in sessions) {
            if (!s.enabled || s.startMinuteOfDay < 0) continue
            val targetDow = DayOfWeek.of(s.dayOfWeek.coerceIn(1, 7))
            val startTime = LocalTime.of((s.startMinuteOfDay / 60).coerceIn(0, 23), (s.startMinuteOfDay % 60).coerceIn(0, 59))
            var nextDate = now.toLocalDate().with(TemporalAdjusters.nextOrSame(targetDow))
            var classDateTime = LocalDateTime.of(nextDate, startTime)
            if (classDateTime.atZone(zone).toInstant().toEpochMilli() <= nowMs) {
                nextDate = nextDate.plusWeeks(1)
                classDateTime = LocalDateTime.of(nextDate, startTime)
            }
            val classStartMs = classDateTime.atZone(zone).toInstant().toEpochMilli()
            val lead = (s.customLeadMinutes ?: defaultLeadMinutes).coerceIn(1, 120)
            val preMs = classStartMs - lead * 60_000L

            if (preMs > nowMs - 15_000L) {
                candidates.add(
                    UpcomingClassTrigger(
                        session = s,
                        triggerAtMs = preMs.coerceAtLeast(nowMs + 1_000L),
                        classStartAtMs = classStartMs,
                        isPreReminder = true,
                        leadMinutes = lead
                    )
                )
            }
            if (includeStartAlert && classStartMs > nowMs) {
                candidates.add(
                    UpcomingClassTrigger(
                        session = s,
                        triggerAtMs = classStartMs,
                        classStartAtMs = classStartMs,
                        isPreReminder = false,
                        leadMinutes = lead
                    )
                )
            }
        }
        return candidates.minByOrNull { it.triggerAtMs }
    }

    private fun scheduleWakeAlarm(am: AlarmManager, triggerAtMs: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        } catch (_: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }
}
