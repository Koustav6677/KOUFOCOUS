package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "protected_apps")
data class ProtectedApp(
    @PrimaryKey val packageName: String,
    val displayName: String,
    val surfacesCsv: String = "",
    val feedGuardEnabled: Boolean = false,
    val strictPartLock: Boolean = false,
    val keepAppOpenForChat: Boolean = true,
    val shutterBlocked: Boolean = false,
    val shutterUntilMs: Long = 0L,
    val shutterStrict: Boolean = false,
    val dailyCapMinutes: Int = 0, // 0 = no daily limit
    val dailyCapWarn80: Boolean = true,
    val dailyCapBehavior: String = "BLOCK", // "BLOCK" or "WARN_ONLY"
    val dailyCapAllowEmergencyBreak: Boolean = false,
    val breathGateEnabled: Boolean = false, // 5 Second Pause
    val breathSeconds: Int = 5,
    val scrollBudgetMinutes: Int = 0, // 0 = disabled, otherwise per-app Scroll Limit minutes
    val scrollLimitEnabled: Boolean = false,
    val quietAlertsEnabled: Boolean = false,
    val bareModeAllowed: Boolean = false,
    val deepSessionAllowed: Boolean = false
)

@Entity(tableName = "routines")
data class Routine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isOnce: Boolean = false,
    val onceStartMs: Long = 0L,
    val onceEndMs: Long = 0L,
    val daysMask: Int = 0b0111110, // Sun=bit0 .. Sat=bit6
    val startMinuteOfDay: Int = 23 * 60,
    val endMinuteOfDay: Int = 7 * 60,
    val enabled: Boolean = true,
    val applyFeedGuard: Boolean = true,
    val applyShutters: Boolean = false,
    val applyQuietAlerts: Boolean = true,
    val applyBareMode: Boolean = false,
    val applyCleanNet: Boolean = false,
    val applyPhoneLock: Boolean = false
)

@Entity(tableName = "pledges")
data class Pledge(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startAtMs: Long,
    val endAtMs: Long,
    val days: Int,
    val protectionsCsv: String,
    val active: Boolean = true,
    val broken: Boolean = false
)

@Entity(tableName = "lock_sessions")
data class LockSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // "SHUTTER", "LOCK_PHONE", "LOCKDOWN", "BARE_MODE"
    val startAtMs: Long,
    val endAtMs: Long,
    val strict: Boolean = false,
    val active: Boolean = true,
    val targetPackagesCsv: String = "",
    val emergencyPassesRemaining: Int = 1,
    val note: String = ""
)

@Entity(tableName = "study_subjects")
data class StudySubject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: Long,
    val totalMinutes: Int = 0
)

@Entity(tableName = "study_sessions")
data class StudySession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val subjectName: String,
    val startAtMs: Long,
    val endAtMs: Long,
    val plannedMinutes: Int,
    val completedMinutes: Int,
    val completed: Boolean = true,
    val taskId: Long? = null,
    val dateKey: String
)

@Entity(tableName = "block_events")
data class BlockEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val packageName: String,
    val surface: String,
    val ruleMatched: String,
    val actionTaken: String,
    val dateKey: String
)

/**
 * Break Session record (stored in reel_loans table for continuity).
 */
@Entity(tableName = "reel_loans")
data class ReelLoan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startAt: Long,
    val grantedSeconds: Int,
    val usedSeconds: Int = 0,
    val reason: String,
    val packageName: String = "",
    val active: Boolean = true,
    val endedAt: Long = 0L,
    val dateKey: String = ""
) {
    /** Immutable wall-clock deadline so timers never drift during Doze or background throttling. */
    val endAtMs: Long
        get() = startAt + grantedSeconds * 1000L

    fun elapsedSecondsAt(nowMs: Long = System.currentTimeMillis()): Int =
        ((nowMs - startAt) / 1000L).toInt().coerceIn(0, grantedSeconds)

    fun remainingSecondsAt(nowMs: Long = System.currentTimeMillis()): Int {
        if (!active || nowMs >= endAtMs) return 0
        return (((endAtMs - nowMs) + 999L) / 1000L).toInt().coerceIn(0, grantedSeconds)
    }

    fun isExpiredAt(nowMs: Long = System.currentTimeMillis()): Boolean =
        !active || nowMs >= endAtMs
}

@Entity(tableName = "loan_debt")
data class LoanDebt(
    @PrimaryKey val date: String,
    val seconds: Int
)

@Entity(tableName = "allowance_days")
data class AllowanceDay(
    @PrimaryKey val date: String,
    val grantedSeconds: Int,
    val usedSeconds: Int = 0,
    val debtSeconds: Int = 0,
    val creditsUsed: Int = 0
)

@Entity(tableName = "pause_app_stats", primaryKeys = ["pkg", "date"])
data class PauseAppStat(
    val pkg: String,
    val date: String,
    val opens: Int = 0
)

@Entity(tableName = "turn_off_attempts")
data class TurnOffAttempt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val timestampMs: Long,
    val waitMinutes: Int
)

@Entity(tableName = "usage_daily", primaryKeys = ["dateKey", "packageName"])
data class UsageDaily(
    val dateKey: String,
    val packageName: String,
    val displayName: String = "",
    val totalMinutes: Int = 0,
    val capWarned80: Boolean = false,
    val capReached100: Boolean = false
)

@Entity(tableName = "task_items")
data class TaskItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val dateKey: String,
    val completed: Boolean = false,
    val subjectId: Long? = null,
    val estimatedMinutes: Int = 25,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "keyholder_config")
data class KeyholderConfig(
    @PrimaryKey val id: Int = 1,
    val contactName: String,
    val sharedSecret: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class ActiveDeepSessionState(
    val subjectId: Long = 0L,
    val subjectName: String = "Deep Work",
    val subjectColorHex: Long = 0xFF58C468L,
    val plannedMinutes: Int = 25,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val startedAtMs: Long = 0L,
    val blockApps: Boolean = true,
    val blockNotifications: Boolean = true,
    val keepScreenOn: Boolean = false,
    val taskId: Long? = null,
    val taskTitle: String? = null
)

/**
 * Recurring weekly Offline / Online class entry for gentle slide-down notification reminders.
 * dayOfWeek uses java.time.DayOfWeek.value (1 = Monday .. 7 = Sunday).
 * startMinuteOfDay = -1 means time not set yet / flexible recorded class.
 */
@Entity(tableName = "class_sessions")
data class ClassSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val mode: String, // "OFFLINE" or "ONLINE"
    val dayOfWeek: Int, // 1=Mon .. 7=Sun
    val startMinuteOfDay: Int, // -1 if flexible/recorded/not filled in; 0..1439 otherwise
    val note: String = "",
    val enabled: Boolean = true,
    val customLeadMinutes: Int? = null
)

/**
 * Persisted JEE Daily Revision Module or Mock Test Schedule item generated from user progress.
 * kind = "REVISION_MODULE" or "MOCK_TEST".
 */
@Entity(tableName = "jee_plan_items")
data class JeePlanItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String, // "REVISION_MODULE" or "MOCK_TEST"
    val title: String,
    val subject: String,
    val topicsSummary: String,
    val scheduledDayLabel: String,
    val scheduledTimeSlot: String,
    val durationMinutes: Int = 60,
    val priority: String = "HIGH",
    val completed: Boolean = false,
    val mockScoreOutOf300: Int? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)
