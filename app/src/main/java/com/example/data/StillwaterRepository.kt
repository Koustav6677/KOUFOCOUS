package com.example.data

import com.example.data.db.AllowanceDay
import com.example.data.db.BlockEvent
import com.example.data.db.ClassSession
import com.example.data.db.JeePlanItem
import com.example.data.db.KeyholderConfig
import com.example.data.db.LoanDebt
import com.example.data.db.LockSession
import com.example.data.db.PauseAppStat
import com.example.data.db.Pledge
import com.example.data.db.ProtectedApp
import com.example.data.db.ReelLoan
import com.example.data.db.Routine
import com.example.data.db.StillwaterDatabase
import com.example.data.db.StudySession
import com.example.data.db.StudySubject
import com.example.data.db.TaskItem
import com.example.data.db.TurnOffAttempt
import com.example.data.db.UsageDaily
import com.example.data.prefs.BreakCountingMode
import com.example.data.prefs.SettingsStore
import com.example.service.RuntimeEngineState
import com.example.ui.theme.SubjectSwatchColors
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class AllowanceSnapshot(
    val dateKey: String,
    val grantedSeconds: Int,
    val usedSeconds: Int,
    val debtSeconds: Int,
    val creditsUsed: Int = 0,
    val maxDailyCredits: Int = MAX_DAILY_BREAK_CREDITS
) {
    val effectiveGrantedSeconds: Int
        get() = (grantedSeconds - debtSeconds).coerceAtLeast(0)

    val remainingSeconds: Int
        get() = (effectiveGrantedSeconds - usedSeconds).coerceAtLeast(0)

    val remainingMinutes: Int
        get() = remainingSeconds / 60

    val grantedMinutes: Int
        get() = grantedSeconds / 60

    val debtMinutes: Int
        get() = debtSeconds / 60

    val creditsRemaining: Int
        get() = (maxDailyCredits - creditsUsed).coerceAtLeast(0)

    val hasCreditsRemaining: Boolean
        get() = creditsRemaining > 0

    companion object {
        const val MAX_DAILY_BREAK_CREDITS = 3
    }
}

class StillwaterRepository(
    val db: StillwaterDatabase,
    val settings: SettingsStore
) {
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun currentDateKey(newDayHour: Int = 4): String {
        val now = LocalDateTime.now()
        val adjusted = if (now.hour < newDayHour) now.toLocalDate().minusDays(1) else now.toLocalDate()
        return adjusted.format(dateFormatter)
    }

    fun dateKeyOffset(daysOffset: Long, newDayHour: Int = 4): String {
        val now = LocalDateTime.now()
        val base = if (now.hour < newDayHour) now.toLocalDate().minusDays(1) else now.toLocalDate()
        return base.plusDays(daysOffset).format(dateFormatter)
    }

    suspend fun seedDefaultsIfEmpty() {
        settings.ensureJourneyStart()
        val s = settings.getSnapshot()
        if (db.protectedAppDao().getAllOnce().isEmpty()) {
            db.protectedAppDao().insertAllIgnore(
                listOf(
                    ProtectedApp(
                        packageName = "com.instagram.android",
                        displayName = "Instagram",
                        surfacesCsv = "Reels",
                        feedGuardEnabled = true,
                        strictPartLock = false,
                        keepAppOpenForChat = true,
                        breathGateEnabled = false,
                        dailyCapMinutes = 0,
                        scrollLimitEnabled = false
                    ),
                    ProtectedApp(
                        packageName = "com.google.android.youtube",
                        displayName = "YouTube",
                        surfacesCsv = "Shorts",
                        feedGuardEnabled = true,
                        strictPartLock = false,
                        keepAppOpenForChat = true,
                        breathGateEnabled = false,
                        dailyCapMinutes = 0,
                        scrollLimitEnabled = false
                    ),
                    ProtectedApp(
                        packageName = "com.facebook.katana",
                        displayName = "Facebook",
                        surfacesCsv = "Reels",
                        feedGuardEnabled = true,
                        strictPartLock = false,
                        keepAppOpenForChat = true
                    ),
                    ProtectedApp(
                        packageName = "com.facebook.lite",
                        displayName = "Facebook Lite",
                        surfacesCsv = "Reels",
                        feedGuardEnabled = true,
                        strictPartLock = false,
                        keepAppOpenForChat = true
                    ),
                    ProtectedApp(
                        packageName = "com.zhiliaoapp.musically",
                        displayName = "TikTok",
                        surfacesCsv = "For You",
                        feedGuardEnabled = true,
                        strictPartLock = false,
                        keepAppOpenForChat = true
                    ),
                    ProtectedApp(
                        packageName = "com.ss.android.ugc.trill",
                        displayName = "TikTok (Global)",
                        surfacesCsv = "For You",
                        feedGuardEnabled = true,
                        strictPartLock = false,
                        keepAppOpenForChat = true
                    ),
                    ProtectedApp("com.android.dialer", "Phone", bareModeAllowed = true, deepSessionAllowed = true),
                    ProtectedApp("com.google.android.dialer", "Phone (Google)", bareModeAllowed = true, deepSessionAllowed = true),
                    ProtectedApp("com.google.android.apps.messaging", "Messages", bareModeAllowed = true),
                    ProtectedApp("com.android.contacts", "Contacts", bareModeAllowed = true),
                    ProtectedApp("com.google.android.apps.maps", "Maps", bareModeAllowed = true),
                    ProtectedApp("com.google.android.deskclock", "Clock", bareModeAllowed = true, deepSessionAllowed = true),
                    ProtectedApp("com.google.android.keep", "Notes", bareModeAllowed = true, deepSessionAllowed = true)
                )
            )
        }
        val existingSubjects = db.studyDao().getSubjectsOnce()
        val defaults = listOf(
            StudySubject(name = "Physics", colorHex = SubjectSwatchColors[0]),
            StudySubject(name = "Chemistry", colorHex = SubjectSwatchColors[1]),
            StudySubject(name = "Mathematics", colorHex = SubjectSwatchColors[2]),
            StudySubject(name = "JEE Mock & PYQ", colorHex = SubjectSwatchColors[3]),
            StudySubject(name = "Deep Work", colorHex = SubjectSwatchColors[4]),
            StudySubject(name = "Reading", colorHex = SubjectSwatchColors[5])
        )
        if (existingSubjects.isEmpty()) {
            defaults.forEach { db.studyDao().upsertSubject(it) }
        } else {
            val existingNames = existingSubjects.map { it.name.lowercase() }.toSet()
            listOf("Physics", "Chemistry", "Mathematics", "JEE Mock & PYQ").forEachIndexed { idx, name ->
                if (name.lowercase() !in existingNames) {
                    db.studyDao().upsertSubject(StudySubject(name = name, colorHex = SubjectSwatchColors[idx % SubjectSwatchColors.size]))
                }
            }
        }
        if (!s.classRoutineSeeded && db.classSessionDao().getAllOnce().isEmpty()) {
            db.classSessionDao().insertAll(defaultUploadedClassRoutine())
            settings.markClassRoutineSeeded()
        }
        // Keep RuntimeEngineState synchronized with any currently active break on startup
        val validBreak = getValidActiveBreakOnce()
        RuntimeEngineState.updateActiveBreak(validBreak, s.breakCountingMode)
    }

    fun defaultUploadedClassRoutine(): List<ClassSession> {
        val mon = DayOfWeek.MONDAY.value
        val tue = DayOfWeek.TUESDAY.value
        val wed = DayOfWeek.WEDNESDAY.value
        val thu = DayOfWeek.THURSDAY.value
        val fri = DayOfWeek.FRIDAY.value
        val sat = DayOfWeek.SATURDAY.value
        val sun = DayOfWeek.SUNDAY.value

        fun hm(hour24: Int, minute: Int = 0): Int = hour24 * 60 + minute

        return listOf(
            // Offline classes (at class)
            ClassSession(subject = "Computer Science", mode = "OFFLINE", dayOfWeek = mon, startMinuteOfDay = hm(6, 0), note = "At class"),
            ClassSession(subject = "Physics", mode = "OFFLINE", dayOfWeek = mon, startMinuteOfDay = hm(17, 0), note = "At class"),
            ClassSession(subject = "Bengali", mode = "OFFLINE", dayOfWeek = tue, startMinuteOfDay = hm(17, 0), note = "At class"),
            ClassSession(subject = "Chemistry", mode = "OFFLINE", dayOfWeek = tue, startMinuteOfDay = hm(19, 0), note = "At class"),
            ClassSession(subject = "Computer Science", mode = "OFFLINE", dayOfWeek = wed, startMinuteOfDay = hm(6, 0), note = "At class"),
            ClassSession(subject = "Mathematics", mode = "OFFLINE", dayOfWeek = wed, startMinuteOfDay = hm(19, 0), note = "At class"),
            ClassSession(subject = "English", mode = "OFFLINE", dayOfWeek = wed, startMinuteOfDay = -1, note = "At class · Time not filled in (tap to set)"),
            ClassSession(subject = "Physics", mode = "OFFLINE", dayOfWeek = thu, startMinuteOfDay = hm(19, 30), note = "At class"),
            ClassSession(subject = "Bengali", mode = "OFFLINE", dayOfWeek = fri, startMinuteOfDay = hm(7, 0), note = "At class"),
            ClassSession(subject = "English", mode = "OFFLINE", dayOfWeek = sat, startMinuteOfDay = hm(7, 0), note = "At class"),
            ClassSession(subject = "Mathematics", mode = "OFFLINE", dayOfWeek = sat, startMinuteOfDay = hm(14, 0), note = "At class"),

            // Online classes (from home)
            ClassSession(subject = "Chemistry", mode = "ONLINE", dayOfWeek = mon, startMinuteOfDay = hm(19, 0), note = "From home"),
            ClassSession(subject = "Physics", mode = "ONLINE", dayOfWeek = mon, startMinuteOfDay = hm(20, 0), note = "From home"),
            ClassSession(subject = "Physics WB", mode = "ONLINE", dayOfWeek = wed, startMinuteOfDay = hm(8, 0), note = "From home"),
            ClassSession(subject = "Computer Science", mode = "ONLINE", dayOfWeek = wed, startMinuteOfDay = hm(20, 30), note = "From home"),
            ClassSession(subject = "Chemistry", mode = "ONLINE", dayOfWeek = thu, startMinuteOfDay = hm(19, 0), note = "From home"),
            ClassSession(subject = "Mathematics", mode = "ONLINE", dayOfWeek = thu, startMinuteOfDay = hm(20, 30), note = "From home"),
            ClassSession(subject = "Physics", mode = "ONLINE", dayOfWeek = fri, startMinuteOfDay = hm(20, 0), note = "From home"),
            ClassSession(subject = "English (Recorded)", mode = "ONLINE", dayOfWeek = fri, startMinuteOfDay = -1, note = "From home · Recorded, watch anytime"),
            ClassSession(subject = "Physics WB", mode = "ONLINE", dayOfWeek = sat, startMinuteOfDay = hm(17, 30), note = "From home"),
            ClassSession(subject = "Mathematics", mode = "ONLINE", dayOfWeek = sat, startMinuteOfDay = hm(20, 30), note = "From home"),
            ClassSession(subject = "English (Recorded)", mode = "ONLINE", dayOfWeek = sat, startMinuteOfDay = -1, note = "From home · Recorded, watch anytime"),
            ClassSession(subject = "Computer Science", mode = "ONLINE", dayOfWeek = sun, startMinuteOfDay = hm(16, 0), note = "From home")
        )
    }

    // Reactive streams
    val protectedApps: Flow<List<ProtectedApp>> = db.protectedAppDao().observeAll()
    val routines: Flow<List<Routine>> = db.routineDao().observeAll()
    val pledges: Flow<List<Pledge>> = db.pledgeDao().observeAll()
    val lockSessions: Flow<List<LockSession>> = db.lockSessionDao().observeAll()
    val studySubjects: Flow<List<StudySubject>> = db.studyDao().observeSubjects()
    val studySessions: Flow<List<StudySession>> = db.studyDao().observeSessions()
    val recentBlocks: Flow<List<BlockEvent>> = db.blockEventDao().observeRecent()
    val last20Blocks: Flow<List<BlockEvent>> = db.blockEventDao().observeLast20()
    val totalBlockCount: Flow<Int> = db.blockEventDao().observeTotalCount()
    val reelLoans: Flow<List<ReelLoan>> = db.reelLoanDao().observeAll()
    val activeReelLoan: Flow<ReelLoan?> = db.reelLoanDao().observeActiveLoan()
    val loanDebts: Flow<List<LoanDebt>> = db.reelLoanDao().observeDebts()
    val recentAllowances: Flow<List<AllowanceDay>> = db.allowanceDayDao().observeRecent()
    val turnOffAttempts: Flow<List<TurnOffAttempt>> = db.turnOffAttemptDao().observeAll()
    val usageAll: Flow<List<UsageDaily>> = db.usageDailyDao().observeAll()
    val tasks: Flow<List<TaskItem>> = db.taskDao().observeAll()
    val keyholderConfig: Flow<KeyholderConfig?> = db.keyholderDao().observeConfig()
    val classSessions: Flow<List<ClassSession>> = db.classSessionDao().observeAll()
    val jeePlanItems: Flow<List<JeePlanItem>> = db.jeePlanDao().observeAll()

    fun observeTodayBlockCount(newDayHour: Int = 4): Flow<Int> =
        db.blockEventDao().observeCountForDate(currentDateKey(newDayHour))

    fun observeTodayUsage(newDayHour: Int = 4): Flow<List<UsageDaily>> =
        db.usageDailyDao().observeForDate(currentDateKey(newDayHour))

    fun observeTodayAllowance(newDayHour: Int = 4): Flow<AllowanceDay?> =
        db.allowanceDayDao().observeForDate(currentDateKey(newDayHour))

    fun observeTodayPauseStats(newDayHour: Int = 4): Flow<List<PauseAppStat>> =
        db.pauseAppStatDao().observeForDate(currentDateKey(newDayHour))

    // Protected apps mutations
    suspend fun upsertProtectedApp(app: ProtectedApp) = db.protectedAppDao().upsert(app)

    // Schedules / Routines
    suspend fun upsertRoutine(routine: Routine) = db.routineDao().upsert(routine)
    suspend fun deleteRoutine(routine: Routine) = db.routineDao().delete(routine)

    // Pledges (Make a Commit) — supports hours (2h, 6h, 12h), days (1d..90d), and any custom duration!
    suspend fun startPledge(title: String, days: Int, protections: Set<String>): Long {
        return startPledgeDuration(
            title = title,
            durationMinutes = days.coerceIn(1, 90) * 24L * 60L,
            protections = protections
        )
    }

    suspend fun startPledgeDuration(title: String, durationMinutes: Long, protections: Set<String>): Long {
        val safeMinutes = durationMinutes.coerceIn(15L, 90L * 24L * 60L)
        val now = System.currentTimeMillis()
        val end = now + safeMinutes * 60_000L
        val daysEquivalent = ((safeMinutes + 1439L) / 1440L).toInt().coerceAtLeast(1)
        settings.addXp(50)
        return db.pledgeDao().insert(
            Pledge(
                title = title.ifBlank { "KouFocus Commit" },
                startAtMs = now,
                endAtMs = end,
                days = daysEquivalent,
                protectionsCsv = protections.joinToString(","),
                active = true,
                broken = false
            )
        )
    }

    suspend fun getActivePledges(nowMs: Long = System.currentTimeMillis()): List<Pledge> =
        db.pledgeDao().getActiveOnce(nowMs)

    suspend fun isProtectionPledged(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        return getActivePledges(nowMs).any { pledge ->
            pledge.protectionsCsv.split(",").any { it.trim().equals(key, ignoreCase = true) }
        }
    }

    // Lock sessions (SHUTTER, LOCK_PHONE, LOCKDOWN, BARE_MODE)
    suspend fun startLockSession(
        type: String,
        durationMinutes: Int,
        strict: Boolean,
        targetPackages: List<String> = emptyList(),
        emergencyPasses: Int = if (strict) 0 else 1,
        note: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val end = now + durationMinutes.coerceAtLeast(1) * 60_000L
        return db.lockSessionDao().insert(
            LockSession(
                type = type,
                startAtMs = now,
                endAtMs = end,
                strict = strict,
                active = true,
                targetPackagesCsv = targetPackages.joinToString(","),
                emergencyPassesRemaining = emergencyPasses,
                note = note
            )
        )
    }

    suspend fun endLockSession(id: Long) = db.lockSessionDao().deactivate(id)
    suspend fun endLockSessionsByType(type: String) = db.lockSessionDao().deactivateByType(type)
    suspend fun updateLockSession(session: LockSession) = db.lockSessionDao().update(session)

    suspend fun getActiveLockSessions(nowMs: Long = System.currentTimeMillis()): List<LockSession> =
        db.lockSessionDao().getActiveOnce(nowMs)

    // Block events
    suspend fun logBlockEvent(
        packageName: String,
        surface: String,
        ruleMatched: String,
        actionTaken: String
    ) {
        val s = settings.getSnapshot()
        db.blockEventDao().insert(
            BlockEvent(
                timestampMs = System.currentTimeMillis(),
                packageName = packageName,
                surface = surface,
                ruleMatched = ruleMatched,
                actionTaken = actionTaken,
                dateKey = currentDateKey(s.newDayHour)
            )
        )
    }

    // Daily Break Allowance + 3 Daily Credits + Non-Stop Exact Wall-Clock Breaks
    suspend fun getTodayAllowanceSnapshot(): AllowanceSnapshot {
        val s = settings.getSnapshot()
        val today = currentDateKey(s.newDayHour)
        val existing = db.allowanceDayDao().getForDateOnce(today)
        val grantedSec = s.dailyBreakAllowanceMinutes * 60
        val debtSec = db.reelLoanDao().getDebtForDate(today)?.seconds ?: (existing?.debtSeconds ?: 0)
        val usedSec = existing?.usedSeconds ?: 0
        val creditsUsed = (existing?.creditsUsed ?: 0).coerceAtLeast(0)
        if (existing == null || existing.grantedSeconds != grantedSec || existing.debtSeconds != debtSec) {
            db.allowanceDayDao().upsert(
                AllowanceDay(
                    date = today,
                    grantedSeconds = grantedSec,
                    usedSeconds = usedSec,
                    debtSeconds = debtSec,
                    creditsUsed = creditsUsed
                )
            )
        }
        return AllowanceSnapshot(
            dateKey = today,
            grantedSeconds = grantedSec,
            usedSeconds = usedSec,
            debtSeconds = debtSec,
            creditsUsed = creditsUsed
        )
    }

    suspend fun canTakeBreak(requestedMinutes: Int = 1, nowMs: Long = System.currentTimeMillis()): Pair<Boolean, String> {
        val s = settings.getSnapshot()
        if (getActivePledges(nowMs).any { it.protectionsCsv.contains("FEED_GUARD") }) {
            return false to "Breaks are locked during your active Commit"
        }
        val activeLocks = getActiveLockSessions(nowMs)
        if (activeLocks.any { it.type == "KOUSTAV_STRICT" || it.type == "LOCKDOWN" || it.type == "LOCK_PHONE" }) {
            return false to "Breaks disabled during Koustav Strict Mode / Phone Lock"
        }
        if (s.activeDeepSession?.isRunning == true) {
            return false to "Breaks disabled during Study Mode"
        }

        val snap = getTodayAllowanceSnapshot()
        if (!snap.hasCreditsRemaining) {
            return false to "0/${snap.maxDailyCredits} pause credits left today · Resets at ${s.newDayHour}:00 AM"
        }
        val reqSec = requestedMinutes.coerceAtLeast(1) * 60
        if (s.dailyBreakAllowanceMinutes <= 0) {
            return false to "Daily Feed Limit is 0 min/day"
        }
        if (snap.remainingSeconds >= reqSec) {
            return true to "${snap.creditsRemaining}/${snap.maxDailyCredits} credits • ${snap.remainingMinutes}m left today"
        }
        if (s.borrowFromTomorrowEnabled && snap.remainingSeconds + (s.dailyBreakAllowanceMinutes * 60) >= reqSec) {
            val oweMin = ((reqSec - snap.remainingSeconds) + 59) / 60
            return true to "${snap.creditsRemaining}/${snap.maxDailyCredits} credits • Borrows ${oweMin}m from tomorrow"
        }
        return false to "Daily break allowance used up (${snap.remainingMinutes}m left)"
    }

    suspend fun getValidActiveBreakOnce(): ReelLoan? {
        val active = db.reelLoanDao().getActiveLoanOnce() ?: return null
        val now = System.currentTimeMillis()
        if (active.isExpiredAt(now)) {
            val closed = active.copy(
                usedSeconds = active.grantedSeconds,
                active = false,
                endedAt = now
            )
            db.reelLoanDao().update(closed)
            RuntimeEngineState.notifyBreakExpired(active.packageName)
            return null
        }
        val synced = active.copy(usedSeconds = active.elapsedSecondsAt(now))
        RuntimeEngineState.updateActiveBreak(synced, BreakCountingMode.WALL_CLOCK)
        return synced
    }

    suspend fun startBreakSession(
        requestedMinutes: Int,
        packageName: String = "",
        reason: String = "Taking a break"
    ): Pair<ReelLoan, AllowanceSnapshot> {
        val s = settings.getSnapshot()
        val today = currentDateKey(s.newDayHour)
        val grantedSec = requestedMinutes.coerceIn(1, 180) * 60
        val snap = getTodayAllowanceSnapshot()
        val now = System.currentTimeMillis()

        // Close any stale active break cleanly
        db.reelLoanDao().getActiveLoanOnce()?.let { stale ->
            db.reelLoanDao().update(stale.copy(active = false, endedAt = now))
        }

        val loan = ReelLoan(
            startAt = now,
            grantedSeconds = grantedSec,
            usedSeconds = 0,
            reason = reason,
            packageName = packageName,
            active = true,
            endedAt = 0L,
            dateKey = today
        )
        val id = db.reelLoanDao().insert(loan)
        val createdLoan = loan.copy(id = id)

        // Immediately sync in-memory non-stop wall-clock break state (0ms delay for AccessibilityService)
        RuntimeEngineState.updateActiveBreak(createdLoan, BreakCountingMode.WALL_CLOCK)

        // Consume 1 daily credit immediately (never refunded on early end) + deduct granted minutes
        val deficit = (grantedSec - snap.remainingSeconds).coerceAtLeast(0)
        val newUsed = (snap.usedSeconds + grantedSec - deficit).coerceAtMost(snap.effectiveGrantedSeconds)
        val nextCreditsUsed = (snap.creditsUsed + 1).coerceAtMost(snap.maxDailyCredits)
        db.allowanceDayDao().upsert(
            AllowanceDay(
                date = today,
                grantedSeconds = snap.grantedSeconds,
                usedSeconds = newUsed,
                debtSeconds = snap.debtSeconds,
                creditsUsed = nextCreditsUsed
            )
        )

        if (deficit > 0 && s.borrowFromTomorrowEnabled) {
            val tomorrow = dateKeyOffset(1, s.newDayHour)
            val prevTomorrowDebt = db.reelLoanDao().getDebtForDate(tomorrow)?.seconds ?: 0
            db.reelLoanDao().upsertDebt(LoanDebt(date = tomorrow, seconds = prevTomorrowDebt + deficit))
        }

        val updatedSnap = getTodayAllowanceSnapshot()
        return createdLoan to updatedSnap
    }

    /**
     * Advances active break strictly using real elapsed wall-clock time (now - startAt),
     * never tick counting, so a 10-minute pause ALWAYS ends at exactly 10m00s.
     */
    suspend fun syncActiveBreakFromClock(nowMs: Long = System.currentTimeMillis()): ReelLoan? {
        val active = db.reelLoanDao().getActiveLoanOnce() ?: return null
        val wallElapsed = active.elapsedSecondsAt(nowMs)
        val expired = active.isExpiredAt(nowMs)
        val updated = active.copy(
            usedSeconds = if (expired) active.grantedSeconds else wallElapsed,
            active = !expired,
            endedAt = if (expired) nowMs else 0L
        )
        // Persist DB updates on expiry or every 5 seconds to avoid excess flash writes while keeping exact memory state
        if (expired || wallElapsed - active.usedSeconds >= 5 || wallElapsed == 0) {
            db.reelLoanDao().update(updated)
        }
        if (expired) {
            RuntimeEngineState.notifyBreakExpired(updated.packageName)
        } else {
            RuntimeEngineState.updateActiveBreak(updated, BreakCountingMode.WALL_CLOCK)
        }
        return updated
    }

    suspend fun tickActiveBreak(@Suppress("UNUSED_PARAMETER") deltaSeconds: Int = 1): ReelLoan? =
        syncActiveBreakFromClock(System.currentTimeMillis())

    suspend fun endActiveBreakEarly() {
        val active = db.reelLoanDao().getActiveLoanOnce() ?: return
        val s = settings.getSnapshot()
        val now = System.currentTimeMillis()
        val actualUsed = active.elapsedSecondsAt(now)
        val unused = (active.grantedSeconds - actualUsed).coerceAtLeast(0)
        db.reelLoanDao().update(active.copy(usedSeconds = actualUsed, active = false, endedAt = now))
        RuntimeEngineState.updateActiveBreak(null, BreakCountingMode.WALL_CLOCK)
        // Refund unused minutes back to today's allowance, while keeping the spent credit consumed
        if (unused > 0) {
            val today = currentDateKey(s.newDayHour)
            val existing = db.allowanceDayDao().getForDateOnce(today)
            if (existing != null) {
                db.allowanceDayDao().upsert(
                    existing.copy(usedSeconds = (existing.usedSeconds - unused).coerceAtLeast(0))
                )
            }
        }
    }

    // Escalating Turn-Off Wait: 5 -> 10 -> 15 -> 20 -> 25 -> 30 min (decays after 7 clean days)
    suspend fun getNextTurnOffWaitMinutes(nowMs: Long = System.currentTimeMillis()): Int {
        val sevenDaysAgo = nowMs - 7L * 24L * 60L * 60L * 1000L
        val recentAttempts = db.turnOffAttemptDao().getSinceOnce(sevenDaysAgo)
        return ((recentAttempts.size + 1) * 5).coerceIn(5, 30)
    }

    suspend fun recordTurnOffAttempt(waitMinutes: Int) {
        val s = settings.getSnapshot()
        db.turnOffAttemptDao().insert(
            TurnOffAttempt(
                dateKey = currentDateKey(s.newDayHour),
                timestampMs = System.currentTimeMillis(),
                waitMinutes = waitMinutes
            )
        )
    }

    // 5 Second Pause repeat-open escalation: baseSeconds + 2s per repeat open, capped at 30s
    suspend fun recordPauseOpenAndGetSeconds(pkg: String, baseSeconds: Int): Pair<Int, Int> {
        val s = settings.getSnapshot()
        val today = currentDateKey(s.newDayHour)
        val existing = db.pauseAppStatDao().getOnce(pkg, today)
        val opensToday = (existing?.opens ?: 0) + 1
        db.pauseAppStatDao().upsert(PauseAppStat(pkg = pkg, date = today, opens = opensToday))
        val escalated = (baseSeconds + (opensToday - 1) * 2).coerceIn(3, 30)
        return escalated to opensToday
    }

    // Schedule evaluation (Once & Repeat)
    fun isScheduleActiveNow(r: Routine, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!r.enabled) return false
        if (r.isOnce) {
            return nowMs in r.onceStartMs..r.onceEndMs
        }
        val now = LocalDateTime.now()
        val dayBit = 1 shl (now.dayOfWeek.value % 7) // Sun=0, Mon=1..Sat=6
        val minute = now.hour * 60 + now.minute
        return isTimeInWindow(r.daysMask, dayBit, r.startMinuteOfDay, r.endMinuteOfDay, minute)
    }

    suspend fun isFeedGuardRoutineActiveNow(): Boolean {
        val enabled = db.routineDao().getEnabledOnce()
        val nowMs = System.currentTimeMillis()
        return enabled.any { r -> r.applyFeedGuard && isScheduleActiveNow(r, nowMs) }
    }

    suspend fun getActiveRoutinesNow(): List<Routine> {
        val enabled = db.routineDao().getEnabledOnce()
        val nowMs = System.currentTimeMillis()
        return enabled.filter { r -> isScheduleActiveNow(r, nowMs) }
    }

    fun isTimeInWindow(daysMask: Int, dayBit: Int, startMin: Int, endMin: Int, currentMin: Int): Boolean {
        if ((daysMask and dayBit) == 0) return false
        return if (startMin <= endMin) {
            currentMin in startMin..endMin
        } else {
            currentMin >= startMin || currentMin <= endMin
        }
    }

    // Study & Tasks
    suspend fun upsertSubject(subject: StudySubject) = db.studyDao().upsertSubject(subject)
    suspend fun deleteSubject(subject: StudySubject) = db.studyDao().deleteSubject(subject)

    suspend fun recordStudySession(
        subjectId: Long,
        subjectName: String,
        plannedMinutes: Int,
        completedMinutes: Int,
        startedAtMs: Long,
        taskId: Long? = null
    ) {
        val s = settings.getSnapshot()
        db.studyDao().insertSession(
            StudySession(
                subjectId = subjectId,
                subjectName = subjectName,
                startAtMs = startedAtMs,
                endAtMs = System.currentTimeMillis(),
                plannedMinutes = plannedMinutes,
                completedMinutes = completedMinutes,
                completed = completedMinutes >= 1,
                taskId = taskId,
                dateKey = currentDateKey(s.newDayHour)
            )
        )
        if (completedMinutes > 0 && subjectId > 0) {
            db.studyDao().addMinutesToSubject(subjectId, completedMinutes)
            settings.addXp((completedMinutes * 3).coerceAtLeast(10))
        }
    }

    suspend fun upsertTask(task: TaskItem) = db.taskDao().upsert(task)
    suspend fun deleteTask(task: TaskItem) = db.taskDao().delete(task)
    suspend fun getTodayTasksOnce(newDayHour: Int = 4): List<TaskItem> {
        return db.taskDao().getForDateOnce(currentDateKey(newDayHour))
    }

    // Class Routine
    suspend fun upsertClassSession(session: ClassSession): Long = db.classSessionDao().upsert(session)
    suspend fun deleteClassSession(session: ClassSession) = db.classSessionDao().delete(session)
    suspend fun getScheduledClassSessionsOnce(): List<ClassSession> = db.classSessionDao().getScheduledEnabledOnce()

    // JEE Study Planner (Daily Revision Modules & Mock Test Schedule)
    suspend fun upsertJeePlanItem(item: JeePlanItem): Long = db.jeePlanDao().upsert(item)
    suspend fun deleteJeePlanItem(item: JeePlanItem) = db.jeePlanDao().delete(item)
    suspend fun getAllJeePlanItemsOnce(): List<JeePlanItem> = db.jeePlanDao().getAllOnce()
    suspend fun replaceIncompleteJeePlan(newItems: List<JeePlanItem>) {
        db.jeePlanDao().deleteIncompleteByKind("REVISION_MODULE")
        db.jeePlanDao().deleteIncompleteByKind("MOCK_TEST")
        if (newItems.isNotEmpty()) {
            db.jeePlanDao().insertAll(newItems)
        }
    }

    // Keyholder
    suspend fun saveKeyholder(contactName: String, secret: String) {
        db.keyholderDao().upsert(
            KeyholderConfig(id = 1, contactName = contactName.trim(), sharedSecret = secret.trim().uppercase())
        )
    }
    suspend fun clearKeyholder() = db.keyholderDao().clear()

    // Usage
    suspend fun upsertUsageDaily(usage: UsageDaily) = db.usageDailyDao().upsert(usage)

    // Streak update
    suspend fun evaluateDailyStreak() {
        val s = settings.getSnapshot()
        val today = currentDateKey(s.newDayHour)
        if (s.lastStreakDate == today) return
        val anyBroken = db.pledgeDao().getActiveOnce(System.currentTimeMillis()).any { it.broken }
        if (s.masterProtectionEnabled && !anyBroken) {
            val yesterday = dateKeyOffset(-1, s.newDayHour)
            val nextStreak = if (s.lastStreakDate == yesterday || s.lastStreakDate.isBlank()) {
                (s.streakDays + if (s.lastStreakDate.isBlank()) 0 else 1).coerceAtLeast(1)
            } else {
                1
            }
            settings.updateStreak(nextStreak, today)
            settings.addXp(25)
        }
    }
}
