package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.StillwaterApp
import kotlinx.coroutines.launch

/**
 * Schedules and cancels an exact AlarmManager wakeup for the active break's
 * immutable wall-clock deadline (endAtMs), guaranteeing expiry fires on time
 * even during Doze mode, screen-off, or background coroutine throttling.
 */
object BreakExpiryScheduler {
    const val ACTION_BREAK_EXPIRED = "com.example.action.BREAK_EXPIRED"
    const val EXTRA_LOAN_ID = "extra_loan_id"
    const val EXTRA_PACKAGE = "extra_package"
    private const val REQUEST_CODE = 7401

    fun schedule(context: Context, loanId: Long, endAtMs: Long, packageName: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = buildPendingIntent(context, loanId, packageName)
        val triggerAt = endAtMs.coerceAtLeast(System.currentTimeMillis() + 500L)

        runCatching {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = buildPendingIntent(context, 0L, "")
        runCatching { alarmManager.cancel(pending) }
    }

    private fun buildPendingIntent(context: Context, loanId: Long, packageName: String): PendingIntent {
        val intent = Intent(context, BreakExpiryReceiver::class.java).apply {
            action = ACTION_BREAK_EXPIRED
            putExtra(EXTRA_LOAN_ID, loanId)
            putExtra(EXTRA_PACKAGE, packageName)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/**
 * Receives the exact break expiry alarm, closes the loan in Room, hides the floating
 * countdown pill, posts a gentle alert, and notifies FeedGuardAccessibilityService to
 * immediately re-block Reels/Shorts.
 */
class BreakExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != BreakExpiryScheduler.ACTION_BREAK_EXPIRED) return
        val pendingResult = goAsync()
        val app = StillwaterApp.from(context)
        val repo = app.repository
        val targetPkgHint = intent.getStringExtra(BreakExpiryScheduler.EXTRA_PACKAGE).orEmpty()

        app.appScope.launch {
            try {
                val active = repo.db.reelLoanDao().getActiveLoanOnce()
                val now = System.currentTimeMillis()
                if (active != null && now >= active.endAtMs - 1_000L) {
                    val closed = active.copy(
                        usedSeconds = active.grantedSeconds,
                        active = false,
                        endedAt = now
                    )
                    repo.db.reelLoanDao().update(closed)
                    val targetPkg = active.packageName.ifBlank {
                        targetPkgHint.ifBlank {
                            RuntimeEngineState.activeFeedPackage.value.ifBlank {
                                RuntimeEngineState.currentForegroundPackage.value
                            }
                        }
                    }
                    app.overlayController.hideLoanPill()
                    RuntimeEngineState.updateOnShortVideoFeed(false)
                    RuntimeEngineState.emitShieldToast("Pause ended — Reels & Shorts blocked again")
                    RuntimeEngineState.notifyBreakExpired(targetPkg)

                    repo.logBlockEvent(
                        packageName = targetPkg,
                        surface = "break_ended",
                        ruleMatched = "exact_alarm_zero",
                        actionTaken = "FEED_GUARD_RESUMED"
                    )

                    if (!RuntimeEngineState.isAccessibilityConnected.value) {
                        app.overlayController.showBlockScreen(
                            mode = BlockScreenMode.FEED_GUARD,
                            packageName = targetPkg,
                            surface = "break_ended",
                            headline = "Time's up — Feed Guard is back ON.",
                            subtitle = "Your pause ended exactly on time. Reels & Shorts are blocked again.",
                            canBorrowLoan = false,
                            borrowDisabledReason = "Pause just ended"
                        )
                    }
                } else if (active != null) {
                    // Fired slightly early (e.g. clock adjustment): reschedule for exact deadline
                    BreakExpiryScheduler.schedule(context, active.id, active.endAtMs, active.packageName)
                }
            } catch (_: Throwable) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
