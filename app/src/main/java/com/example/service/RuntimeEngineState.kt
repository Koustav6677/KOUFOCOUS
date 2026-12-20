package com.example.service

import com.example.data.db.ReelLoan
import com.example.data.prefs.BreakCountingMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveLoanPillState(
    val visible: Boolean = false,
    val grantedSeconds: Int = 0,
    val usedSeconds: Int = 0,
    val isOnFeed: Boolean = false,
    val packageName: String = ""
)

private data class ScrollTrack(
    val accumulatedMs: Long,
    val lastScrollMs: Long
)

/**
 * Shared in-process engine state bridging FeedGuardAccessibilityService,
 * UsageMonitorService, BlockOverlayController, and Compose ViewModels.
 */
object RuntimeEngineState {
    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _currentForegroundPackage = MutableStateFlow("")
    val currentForegroundPackage: StateFlow<String> = _currentForegroundPackage.asStateFlow()

    private val _isOnShortVideoFeed = MutableStateFlow(false)
    val isOnShortVideoFeed: StateFlow<Boolean> = _isOnShortVideoFeed.asStateFlow()

    private val _activeFeedPackage = MutableStateFlow("")
    val activeFeedPackage: StateFlow<String> = _activeFeedPackage.asStateFlow()

    private val _liveLoanPill = MutableStateFlow(LiveLoanPillState())
    val liveLoanPill: StateFlow<LiveLoanPillState> = _liveLoanPill.asStateFlow()

    private val _lastServiceDisconnectMs = MutableStateFlow(0L)
    val lastServiceDisconnectMs: StateFlow<Long> = _lastServiceDisconnectMs.asStateFlow()

    private val _shieldToast = MutableStateFlow<String?>(null)
    val shieldToast: StateFlow<String?> = _shieldToast.asStateFlow()

    private val _isKoustavStrictActive = MutableStateFlow(false)
    val isKoustavStrictActive: StateFlow<Boolean> = _isKoustavStrictActive.asStateFlow()

    fun setKoustavStrictActive(active: Boolean) {
        _isKoustavStrictActive.value = active
    }

    private val _breakExpiredEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val breakExpiredEvents: SharedFlow<String> = _breakExpiredEvents.asSharedFlow()

    @Volatile private var cachedActiveBreak: ReelLoan? = null
    @Volatile private var cachedBreakCountingMode: BreakCountingMode = BreakCountingMode.WALL_CLOCK
    @Volatile private var lastExpiredSignalMs: Long = 0L

    fun updateActiveBreak(loan: ReelLoan?, countingMode: BreakCountingMode) {
        cachedBreakCountingMode = countingMode
        cachedActiveBreak = loan?.takeIf { it.active }
    }

    fun notifyBreakExpired(packageName: String = "") {
        cachedActiveBreak = null
        val now = System.currentTimeMillis()
        if (now - lastExpiredSignalMs > 1_200L) {
            lastExpiredSignalMs = now
            _breakExpiredEvents.tryEmit(packageName)
        }
    }

    /**
     * Checks if a cached wall-clock break has just crossed its deadline (even if UsageMonitorService
     * was delayed). Returns true once when crossing expiry.
     */
    fun checkAndClearExpiredWallBreak(nowMs: Long = System.currentTimeMillis()): Boolean {
        val loan = cachedActiveBreak ?: return false
        if (!loan.active) {
            cachedActiveBreak = null
            return true
        }
        val expired = if (cachedBreakCountingMode == BreakCountingMode.WALL_CLOCK) {
            (nowMs - loan.startAt) >= loan.grantedSeconds * 1000L || loan.usedSeconds >= loan.grantedSeconds
        } else {
            loan.usedSeconds >= loan.grantedSeconds
        }
        if (expired) {
            cachedActiveBreak = null
            return true
        }
        return false
    }

    fun isBreakCurrentlyActive(nowMs: Long = System.currentTimeMillis()): ReelLoan? {
        val loan = cachedActiveBreak ?: return null
        if (!loan.active) {
            cachedActiveBreak = null
            return null
        }
        val stillValid = if (cachedBreakCountingMode == BreakCountingMode.WALL_CLOCK) {
            (nowMs - loan.startAt) < loan.grantedSeconds * 1000L && loan.usedSeconds < loan.grantedSeconds
        } else {
            loan.usedSeconds < loan.grantedSeconds
        }
        if (!stillValid) {
            cachedActiveBreak = null
            return null
        }
        return loan
    }

    // 5 Second Pause temporary pass: package -> clearedUntilMs
    private val breathClearedUntil = mutableMapOf<String, Long>()

    // Last feed block timestamp per package for 5-second HOME escalation
    private val lastFeedBlockAt = mutableMapOf<String, Long>()

    // Scroll Limit: package -> ScrollTrack (only scrolling counts; non-scroll capped at 10s; reset after 60s idle)
    private val scrollTracks = mutableMapOf<String, ScrollTrack>()

    // Active per-app Scroll Limit breaks: package -> breakEndsAtMs (cannot skip by leaving & returning)
    private val scrollBreakUntil = mutableMapOf<String, Long>()

    fun emitShieldToast(message: String) {
        _shieldToast.value = message
    }

    fun clearShieldToast() {
        _shieldToast.value = null
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
        if (!connected) {
            _lastServiceDisconnectMs.value = System.currentTimeMillis()
            _isOnShortVideoFeed.value = false
        }
    }

    fun updateForeground(packageName: String) {
        _currentForegroundPackage.value = packageName
    }

    fun updateOnShortVideoFeed(onFeed: Boolean, packageName: String = "") {
        _isOnShortVideoFeed.value = onFeed
        _activeFeedPackage.value = if (onFeed) packageName else ""
    }

    fun updateLoanPill(state: LiveLoanPillState) {
        _liveLoanPill.value = state
    }

    @Synchronized
    fun markBreathGateCleared(packageName: String, durationMs: Long = 10 * 60_000L) {
        breathClearedUntil[packageName] = System.currentTimeMillis() + durationMs
    }

    @Synchronized
    fun isBreathGateCleared(packageName: String): Boolean {
        val until = breathClearedUntil[packageName] ?: return false
        return System.currentTimeMillis() < until
    }

    @Synchronized
    fun recordFeedBlockAndCheckEscalation(packageName: String): Boolean {
        val now = System.currentTimeMillis()
        val prev = lastFeedBlockAt[packageName] ?: 0L
        lastFeedBlockAt[packageName] = now
        return prev > 0L && (now - prev) <= 5_000L
    }

    /**
     * Checks whether this specific package is currently in a non-skippable Scroll Limit break.
     * Returns remaining break seconds (> 0) or 0 if not in break.
     */
    @Synchronized
    fun getRemainingScrollBreakSeconds(packageName: String): Int {
        val endsAt = scrollBreakUntil[packageName] ?: return 0
        val remMs = endsAt - System.currentTimeMillis()
        if (remMs <= 0L) {
            scrollBreakUntil.remove(packageName)
            return 0
        }
        return ((remMs + 999L) / 1000L).toInt().coerceAtLeast(1)
    }

    /**
     * Scroll Limit rules:
     * - Only scrolling counts (non-scrolling pauses add at most 10s).
     * - 60s (resetSeconds) without scrolling resets that app's timer.
     * - Reaching limitMinutes imposes a non-skippable breakSeconds break on THIS app only.
     */
    @Synchronized
    fun recordScrollEvent(
        packageName: String,
        limitMinutes: Int,
        breakSeconds: Int = 30,
        resetSeconds: Int = 60
    ): Int {
        if (limitMinutes <= 0) return 0
        val existingBreak = getRemainingScrollBreakSeconds(packageName)
        if (existingBreak > 0) return existingBreak

        val now = System.currentTimeMillis()
        val resetMs = resetSeconds.coerceAtLeast(15) * 1000L
        val track = scrollTracks[packageName]

        val nextAccumulated = if (track == null || (now - track.lastScrollMs) >= resetMs) {
            1_000L // fresh scroll window
        } else {
            val delta = (now - track.lastScrollMs).coerceIn(250L, 10_000L) // non-scroll adds at most 10s
            track.accumulatedMs + delta
        }

        if (nextAccumulated >= limitMinutes * 60_000L) {
            scrollTracks.remove(packageName)
            val durationSec = breakSeconds.coerceIn(10, 180)
            scrollBreakUntil[packageName] = now + durationSec * 1000L
            return durationSec
        }

        scrollTracks[packageName] = ScrollTrack(accumulatedMs = nextAccumulated, lastScrollMs = now)
        return 0
    }

    // To-Do Scroll Reminder cooldown tracking
    private var lastTodoScrollReminderMs: Long = 0L

    @Synchronized
    fun shouldTriggerTodoScrollReminder(intervalMinutes: Int): Boolean {
        val now = System.currentTimeMillis()
        val intervalMs = intervalMinutes.coerceIn(1, 60) * 60_000L
        if (lastTodoScrollReminderMs == 0L || (now - lastTodoScrollReminderMs) >= intervalMs) {
            lastTodoScrollReminderMs = now
            return true
        }
        return false
    }

    /**
     * Strictly voice calls & emergency dialer ONLY — used by Koustav Strict Mode.
     * Excludes ALL messaging apps (SMS/Messages, WhatsApp, Instagram, Telegram, etc.).
     */
    val VOICE_CALL_ONLY_PACKAGES: Set<String> = setOf(
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.oneplus.dialer",
        "com.oplus.dialer",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.phone",
        "com.android.systemui"
    )

    val EMERGENCY_AND_CALL_PACKAGES: Set<String> = VOICE_CALL_ONLY_PACKAGES + setOf(
        "com.miui.contacts",
        "com.android.contacts",
        "com.google.android.contacts"
    )

    val WHATSAPP_PACKAGES: Set<String> = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b"
    )

    const val INSTAGRAM_PACKAGE: String = "com.instagram.android"

    @Volatile private var dailyScreenCapDateKey: String = ""
    @Volatile private var dailyScreenCapExceeded: Boolean = false

    fun setDailyScreenCapReached(dateKey: String, exceeded: Boolean) {
        dailyScreenCapDateKey = dateKey
        dailyScreenCapExceeded = exceeded
    }

    fun isDailyScreenCapReached(dateKey: String): Boolean {
        return dailyScreenCapExceeded && dailyScreenCapDateKey == dateKey
    }

    val ESSENTIAL_WHEN_SCREEN_CAPPED: Set<String> = EMERGENCY_AND_CALL_PACKAGES + WHATSAPP_PACKAGES + setOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.google.android.keep",
        "com.google.android.calculator",
        "com.android.calculator2",
        "com.android.settings"
    )

    fun isInfrastructurePackage(pkg: String): Boolean {
        return pkg == "android" ||
            pkg == "com.android.systemui" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.apps.nexuslauncher" ||
            pkg.contains("launcher", ignoreCase = true) ||
            pkg == "com.android.settings"
    }
}
