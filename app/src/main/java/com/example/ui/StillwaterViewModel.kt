package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.db.ActiveDeepSessionState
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
import com.example.data.db.StudySession
import com.example.data.db.StudySubject
import com.example.data.db.TaskItem
import com.example.data.db.TurnOffAttempt
import com.example.data.db.UsageDaily
import com.example.data.prefs.BreakCountingMode
import com.example.data.prefs.UserSettings
import com.example.data.rules.DetectionRulesLoader
import com.example.domain.DeepResearchResult
import com.example.domain.GoogleCitation
import com.example.domain.JeeLocalAnalyzer
import com.example.domain.JeeSyllabusCorpus
import com.example.domain.KeyholderCrypto
import com.example.domain.SemanticMatchResult
import com.example.service.BlockScreenMode
import com.example.service.BreakExpiryScheduler
import com.example.service.ClassReminderNotifier
import com.example.service.InstalledAppInfo
import com.example.service.LiveLoanPillState
import com.example.service.PermissionHealth
import com.example.service.RuntimeEngineState
import com.example.service.UsageMonitorService
import com.example.ui.theme.StillwaterThemeId
import com.example.ui.theme.SubjectSwatchColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class CoachMessage(
    val isUser: Boolean,
    val text: String,
    val citations: List<GoogleCitation> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

data class JeeResearchUiState(
    val isResearchRunning: Boolean = false,
    val researchStage: String = "",
    val researchResult: DeepResearchResult? = null,
    val researchError: String? = null,
    val isGeneratingPlan: Boolean = false,
    val plannerStage: String = "",
    val plannerCoachNote: String = "",
    val plannerModelUsed: String = "",
    val plannerCitations: List<GoogleCitation> = emptyList(),
    val plannerError: String? = null,
    val isSearchingSemantic: Boolean = false,
    val semanticQuery: String = "",
    val semanticMatches: List<SemanticMatchResult> = emptyList(),
    val semanticError: String? = null
)

data class StillwaterUiState(
    val settings: UserSettings = UserSettings(),
    val health: PermissionHealth = PermissionHealth(false, false, false, false, false, false, false, true),
    val protectedApps: List<ProtectedApp> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val pledges: List<Pledge> = emptyList(),
    val lockSessions: List<LockSession> = emptyList(),
    val studySubjects: List<StudySubject> = emptyList(),
    val studySessions: List<StudySession> = emptyList(),
    val recentBlocks: List<BlockEvent> = emptyList(),
    val last20Blocks: List<BlockEvent> = emptyList(),
    val todayBlockCount: Int = 0,
    val totalBlockCount: Int = 0,
    val reelLoans: List<ReelLoan> = emptyList(),
    val activeReelLoan: ReelLoan? = null,
    val loanDebts: List<LoanDebt> = emptyList(),
    val todayAllowance: AllowanceDay? = null,
    val recentAllowances: List<AllowanceDay> = emptyList(),
    val pauseStatsToday: List<PauseAppStat> = emptyList(),
    val turnOffAttempts: List<TurnOffAttempt> = emptyList(),
    val todayUsage: List<UsageDaily> = emptyList(),
    val allUsage: List<UsageDaily> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val keyholder: KeyholderConfig? = null,
    val liveLoanPill: LiveLoanPillState = LiveLoanPillState(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val classSessions: List<ClassSession> = emptyList(),
    val jeePlanItems: List<JeePlanItem> = emptyList(),
    val snackMessage: String? = null
) {
    val activePledge: Pledge?
        get() = pledges.firstOrNull { it.active && !it.broken && it.endAtMs > System.currentTimeMillis() }

    val activeKoustavStrict: LockSession?
        get() = lockSessions.firstOrNull { it.active && it.type == "KOUSTAV_STRICT" && it.endAtMs > System.currentTimeMillis() }

    val activeLockdown: LockSession?
        get() = lockSessions.firstOrNull { it.active && it.type == "LOCKDOWN" && it.endAtMs > System.currentTimeMillis() }

    val activePhoneLock: LockSession?
        get() = lockSessions.firstOrNull {
            it.active && (it.type == "LOCK_PHONE" || it.type == "SEALED_HOUR") && it.endAtMs > System.currentTimeMillis()
        }

    val activeMonkSession: LockSession?
        get() = lockSessions.firstOrNull { it.active && it.type == "BARE_MODE" && it.endAtMs > System.currentTimeMillis() }

    val activeShutters: List<LockSession>
        get() = lockSessions.filter { it.active && it.type == "SHUTTER" && it.endAtMs > System.currentTimeMillis() }

    val totalDebtMinutes: Int
        get() = (loanDebts.sumOf { it.seconds } / 60).coerceAtLeast(0)

    val todayScreenTimeMinutes: Int
        get() = todayUsage
            .filterNot { RuntimeEngineState.isInfrastructurePackage(it.packageName) }
            .sumOf { it.totalMinutes }

    val phoneFreeTodayMinutes: Int
        get() {
            val now = LocalDateTime.now()
            val minutesSinceWake = ((now.hour * 60 + now.minute) - (settings.newDayHour * 60))
                .let { if (it < 0) it + 24 * 60 else it }
                .coerceAtLeast(30)
            return (minutesSinceWake - todayScreenTimeMinutes).coerceAtLeast(0)
        }

    val remainingBreakMinutes: Int
        get() {
            val grantedSec = settings.dailyBreakAllowanceMinutes * 60
            val usedSec = todayAllowance?.usedSeconds ?: 0
            val debtSec = todayAllowance?.debtSeconds ?: 0
            return ((grantedSec - debtSec - usedSec).coerceAtLeast(0)) / 60
        }

    val maxDailyBreakCredits: Int
        get() = com.example.data.AllowanceSnapshot.MAX_DAILY_BREAK_CREDITS

    val creditsUsedToday: Int
        get() = (todayAllowance?.creditsUsed ?: 0).coerceIn(0, maxDailyBreakCredits)

    val creditsRemainingToday: Int
        get() = (maxDailyBreakCredits - creditsUsedToday).coerceAtLeast(0)

    val hasBreakCreditsToday: Boolean
        get() = creditsRemainingToday > 0

    val nextTurnOffWaitMinutes: Int
        get() {
            val sevenDaysAgo = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
            val recent = turnOffAttempts.count { it.timestampMs >= sevenDaysAgo }
            return ((recent + 1) * 5).coerceIn(5, 30)
        }

    /**
     * Exact count of active protections out of the 16 protection tools.
     */
    val activeProtectionsCount: Int
        get() {
            if (!settings.masterProtectionEnabled && activeKoustavStrict == null) return 0
            val now = System.currentTimeMillis()
            var c = 0
            if (activeKoustavStrict != null) c++ // 0. Koustav Strict Mode
            if (activePledge != null) c++ // 1. Make a Commit
            if (routines.any { it.enabled }) c++ // 2. Schedule Blocker
            if (activePhoneLock != null || settings.sealedRegularEnabled) c++ // 3. Lock My Phone
            if (settings.bareModeEnabled || activeMonkSession != null) c++ // 4. Monk Mode
            if (activeLockdown != null) c++ // 5. Lockdown
            if (settings.feedGuardEnabled) c++ // 6. Feed Guard
            if (activeShutters.isNotEmpty() || protectedApps.any { it.shutterBlocked && it.shutterUntilMs > now }) c++ // 7. App Block
            if (protectedApps.any { it.dailyCapMinutes > 0 }) c++ // 8. App Limits
            if (settings.breathGateEnabled && protectedApps.any { it.breathGateEnabled }) c++ // 9. 5 Second Pause
            if (settings.quietAlertsEnabled) c++ // 10. Notification Blocker
            if (settings.activeDeepSession?.isRunning == true) c++ // 11. Study Mode
            if (settings.scrollBudgetEnabled) c++ // 12. Scroll Limit
            if (settings.cleanNetEnabled) c++ // 13. Clean Net
            if (settings.websiteBlockerEnabled) c++ // 14. Website Blocker
            if (settings.tamperGuardEnabled) c++ // 15. Tamper Guard
            return c
        }

    fun isPledged(key: String): Boolean {
        val p = activePledge ?: return false
        return p.protectionsCsv.split(",").any { it.trim().equals(key, ignoreCase = true) }
    }
}

class StillwaterViewModel(val container: AppContainer) : ViewModel() {
    private val repo = container.repository

    private val _health = MutableStateFlow(container.permissions.checkHealth())
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _snack = MutableStateFlow<String?>(null)

    private val _coachMessages = MutableStateFlow(
        listOf(
            CoachMessage(
                isUser = false,
                text = "Hi, I'm Wren. Whenever you want a calmer plan or a gentle nudge, ask me anything. I only offer ideas — I never change your settings."
            )
        )
    )
    val coachMessages: StateFlow<List<CoachMessage>> = _coachMessages.asStateFlow()

    private val _coachLoading = MutableStateFlow(false)
    val coachLoading: StateFlow<Boolean> = _coachLoading.asStateFlow()

    private val _jeeUi = MutableStateFlow(JeeResearchUiState())
    val jeeUi: StateFlow<JeeResearchUiState> = _jeeUi.asStateFlow()

    private val groupA = combine(
        repo.settings.settingsFlow,
        _health,
        repo.protectedApps,
        repo.routines,
        repo.pledges
    ) { s, h, apps, routines, pledges -> GroupA(s, h, apps, routines, pledges) }

    private val groupB = combine(
        repo.lockSessions,
        repo.studySubjects,
        repo.studySessions,
        repo.recentBlocks,
        repo.last20Blocks
    ) { locks, subs, sess, blocks, last20 -> GroupB(locks, subs, sess, blocks, last20) }

    private val groupC = combine(
        repo.observeTodayBlockCount(),
        repo.totalBlockCount,
        repo.reelLoans,
        repo.activeReelLoan,
        repo.loanDebts
    ) { todayB, totalB, loans, activeLoan, debts -> GroupC(todayB, totalB, loans, activeLoan, debts) }

    private val groupD = combine(
        repo.observeTodayUsage(),
        repo.usageAll,
        repo.tasks,
        repo.keyholderConfig,
        RuntimeEngineState.liveLoanPill
    ) { todayU, allU, tasks, kh, pill -> GroupD(todayU, allU, tasks, kh, pill) }

    private val groupE = combine(
        repo.observeTodayAllowance(),
        repo.recentAllowances,
        repo.observeTodayPauseStats(),
        repo.turnOffAttempts,
        combine(_installedApps, _snack, RuntimeEngineState.shieldToast, repo.classSessions, repo.jeePlanItems) { apps, localSnack, svcToast, classes, jeeItems ->
            ExtraGroup(apps, svcToast ?: localSnack, classes, jeeItems)
        }
    ) { todayAllow, recentAllow, pauseStats, attempts, extra ->
        GroupE(todayAllow, recentAllow, pauseStats, attempts, extra.apps, extra.snack, extra.classes, extra.jeeItems)
    }

    val uiState: StateFlow<StillwaterUiState> = combine(
        groupA,
        groupB,
        groupC,
        groupD,
        groupE
    ) { a, b, c, d, e ->
        StillwaterUiState(
            settings = a.settings,
            health = a.health,
            protectedApps = a.apps,
            routines = a.routines,
            pledges = a.pledges,
            lockSessions = b.locks,
            studySubjects = b.subjects,
            studySessions = b.sessions,
            recentBlocks = b.recentBlocks,
            last20Blocks = b.last20Blocks,
            todayBlockCount = c.todayBlocks,
            totalBlockCount = c.totalBlocks,
            reelLoans = c.loans,
            activeReelLoan = c.activeLoan,
            loanDebts = c.debts,
            todayAllowance = e.todayAllowance,
            recentAllowances = e.recentAllowances,
            pauseStatsToday = e.pauseStats,
            turnOffAttempts = e.turnOffAttempts,
            todayUsage = d.todayUsage,
            allUsage = d.allUsage,
            tasks = d.tasks,
            keyholder = d.keyholder,
            liveLoanPill = d.pill,
            installedApps = e.installedApps,
            classSessions = e.classSessions,
            jeePlanItems = e.jeeItems,
            snackMessage = e.snack
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StillwaterUiState())

    init {
        refreshHealth()
        loadInstalledApps()
        viewModelScope.launch {
            repo.getTodayAllowanceSnapshot()
            repo.getValidActiveBreakOnce()
        }
        viewModelScope.launch {
            RuntimeEngineState.isAccessibilityConnected.collect {
                _health.value = container.permissions.checkHealth()
            }
        }
    }

    fun refreshHealth() {
        _health.value = container.permissions.checkHealth()
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _installedApps.value = container.permissions.queryLaunchableApps()
        }
    }

    fun clearSnack() {
        _snack.value = null
        RuntimeEngineState.clearShieldToast()
    }

    fun showSnack(msg: String) {
        _snack.value = msg
    }

    // Onboarding
    fun finishOnboarding(name: String, problem: String, studyHabit: String, hours: String) {
        viewModelScope.launch {
            repo.settings.completeOnboarding(name, problem, studyHabit, hours)
            UsageMonitorService.start(container.appContext)
        }
    }

    // Master Protection ON
    fun turnOnMasterProtection() {
        viewModelScope.launch {
            repo.settings.setMasterProtection(true)
            repo.settings.setFeedGuardEnabled(true)
            UsageMonitorService.start(container.appContext)
            showSnack("Protection is ON · Keeping distractions away")
        }
    }

    // Feed Guard Break (from Bottom Sheet or Feed Guard Settings)
    fun takeFeedGuardBreak(minutes: Int, reason: String = "Taking a break", packageName: String = "") {
        viewModelScope.launch {
            val (allowed, msg) = repo.canTakeBreak(minutes)
            if (!allowed) {
                showSnack(msg)
                return@launch
            }
            val (loan, snap) = repo.startBreakSession(minutes, packageName, reason)
            BreakExpiryScheduler.schedule(container.appContext, loan.id, loan.endAtMs, packageName)
            RuntimeEngineState.updateOnShortVideoFeed(false)
            UsageMonitorService.start(container.appContext)
            container.overlayController.showOrUpdateLoanPill(
                grantedSeconds = loan.grantedSeconds,
                usedSeconds = 0,
                isOnFeed = true,
                packageName = packageName,
                endAtMs = loan.endAtMs
            )
            showSnack(
                "Pause started: $minutes min non-stop · ${snap.creditsRemaining}/${snap.maxDailyCredits} credits & ${snap.remainingMinutes}m left today"
            )
        }
    }

    fun endActiveBreakEarly() {
        viewModelScope.launch {
            BreakExpiryScheduler.cancel(container.appContext)
            repo.endActiveBreakEarly()
            container.overlayController.hideLoanPill()
            showSnack("Feed Guard re-enabled (unused minutes refunded)")
        }
    }

    // Feed Guard Turn Off (Keyholder Instant or Escalating Wait Timer)
    fun tryTurnOffFeedGuardWithKeyholder(code: String): Boolean {
        val state = uiState.value
        if (state.activePledge != null || state.activeLockdown != null || state.activeKoustavStrict != null) {
            showSnack("Feed Guard cannot be turned off during Commit, Lockdown, or Koustav Strict Mode.")
            return false
        }
        val kh = state.keyholder ?: return false
        val valid = KeyholderCrypto.verifyCode(kh.sharedSecret, code)
        if (valid) {
            viewModelScope.launch {
                repo.settings.setFeedGuardEnabled(false)
                repo.settings.setMasterProtection(false)
                showSnack("Feed Guard turned off with Keyholder code")
            }
        }
        return valid
    }

    fun completeTurnOffFeedGuardAfterWait(waitMinutes: Int) {
        viewModelScope.launch {
            val state = uiState.value
            if (state.activePledge != null || state.activeLockdown != null || state.activeKoustavStrict != null) {
                showSnack("Feed Guard cannot be turned off during Commit, Lockdown, or Koustav Strict Mode.")
                return@launch
            }
            repo.recordTurnOffAttempt(waitMinutes)
            repo.settings.setFeedGuardEnabled(false)
            repo.settings.setMasterProtection(false)
            showSnack("Feed Guard turned off after ${waitMinutes}m wait")
        }
    }

    // Feed Guard Settings
    fun setFeedGuardMaster(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && (uiState.value.isPledged("FEED_GUARD") || uiState.value.activeLockdown != null || uiState.value.activeKoustavStrict != null)) {
                showSnack("Feed Guard is locked by your active Commit, Lockdown, or Koustav Strict Mode.")
                return@launch
            }
            repo.settings.setFeedGuardEnabled(enabled)
            if (enabled) {
                repo.settings.setMasterProtection(true)
                UsageMonitorService.start(container.appContext)
                showSnack("Feed Guard re-enabled")
            }
        }
    }

    fun setDailyBreakAllowance(minutes: Int) {
        viewModelScope.launch {
            repo.settings.setDailyBreakAllowance(minutes)
            repo.getTodayAllowanceSnapshot()
            showSnack("Daily Feed Limit set to $minutes min / day")
        }
    }

    fun setBreakCountingMode(mode: BreakCountingMode) {
        viewModelScope.launch {
            repo.settings.setBreakCountingMode(mode)
            showSnack("Break timer: ${mode.label}")
        }
    }

    fun setBorrowFromTomorrow(enabled: Boolean) {
        viewModelScope.launch { repo.settings.setBorrowFromTomorrow(enabled) }
    }

    fun setBreakFriction(enabled: Boolean) {
        viewModelScope.launch { repo.settings.setBreakFriction(enabled) }
    }

    fun toggleAppFeedGuard(app: ProtectedApp, enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && uiState.value.isPledged("FEED_GUARD")) {
                showSnack("Cannot weaken Feed Guard during an active Commit.")
                return@launch
            }
            repo.upsertProtectedApp(app.copy(feedGuardEnabled = enabled))
        }
    }

    fun updateAppPartLock(
        packageName: String,
        displayName: String,
        parts: List<String>,
        enabled: Boolean,
        strictPartLock: Boolean,
        keepAppOpenForChat: Boolean
    ) {
        viewModelScope.launch {
            if (!enabled && uiState.value.isPledged("FEED_GUARD")) {
                showSnack("Cannot weaken Feed Guard during an active Commit.")
                return@launch
            }
            val cleanedParts = com.example.data.rules.AppPartCatalog.toPartsCsv(parts)
            val existing = repo.db.protectedAppDao().getByPackage(packageName)
            val updated = (existing ?: ProtectedApp(packageName = packageName, displayName = displayName)).copy(
                displayName = displayName.ifBlank { existing?.displayName ?: packageName },
                surfacesCsv = cleanedParts,
                feedGuardEnabled = enabled && cleanedParts.isNotBlank(),
                strictPartLock = strictPartLock,
                keepAppOpenForChat = keepAppOpenForChat
            )
            repo.upsertProtectedApp(updated)
            val label = if (updated.feedGuardEnabled) {
                "$displayName: locking $cleanedParts only (chats stay open)"
            } else {
                "$displayName part lock paused"
            }
            showSnack(label)
        }
    }

    fun addCustomProtectedApp(
        packageName: String,
        displayName: String,
        enableFeedGuard: Boolean = true,
        initialPartsCsv: String = ""
    ) {
        viewModelScope.launch {
            val existing = repo.db.protectedAppDao().getByPackage(packageName)
            val defaultParts = initialPartsCsv.ifBlank {
                com.example.data.rules.AppPartCatalog.knownPartsFor(packageName)
                    .filter { it.defaultEnabled }
                    .joinToString(", ") { it.name }
                    .ifBlank { "Reels" }
            }
            val updated = existing?.copy(
                feedGuardEnabled = existing.feedGuardEnabled || enableFeedGuard,
                surfacesCsv = existing.surfacesCsv.ifBlank { defaultParts },
                keepAppOpenForChat = true
            ) ?: ProtectedApp(
                packageName = packageName,
                displayName = displayName,
                surfacesCsv = defaultParts,
                feedGuardEnabled = enableFeedGuard,
                strictPartLock = false,
                keepAppOpenForChat = true
            )
            repo.upsertProtectedApp(updated)
            showSnack("Added $displayName ($defaultParts only)")
        }
    }

    fun saveCustomRulesJson(raw: String) {
        viewModelScope.launch {
            val res = DetectionRulesLoader.parse(raw)
            if (res.isSuccess) {
                repo.settings.setCustomDetectionRulesJson(raw)
                showSnack("Saved custom detection_rules.json (${res.getOrNull()?.apps?.size ?: 0} apps)")
            } else {
                showSnack("Invalid JSON: ${res.exceptionOrNull()?.localizedMessage ?: "check syntax"}")
            }
        }
    }

    fun resetRulesToBundled() {
        viewModelScope.launch {
            repo.settings.setCustomDetectionRulesJson(null)
            showSnack("Restored bundled detection_rules.json")
        }
    }

    fun previewBlockScreen() {
        viewModelScope.launch {
            val (canBreak, reason) = repo.canTakeBreak(5)
            container.overlayController.showBlockScreen(
                mode = BlockScreenMode.FEED_GUARD,
                packageName = "com.google.android.youtube",
                surface = "Shorts",
                headline = "Back to what you meant to do.",
                subtitle = "The feed stops, not the app.",
                todayBlockCount = uiState.value.todayBlockCount,
                canBorrowLoan = canBreak,
                borrowDisabledReason = reason
            )
        }
    }

    // App Block (Shutters)
    fun startShutter(packages: List<String>, durationMinutes: Int, strict: Boolean) {
        if (packages.isEmpty()) {
            showSnack("Pick at least one app first")
            return
        }
        viewModelScope.launch {
            repo.startLockSession(
                type = "SHUTTER",
                durationMinutes = durationMinutes,
                strict = strict,
                targetPackages = packages,
                emergencyPasses = if (strict) 0 else 1,
                note = "${packages.size} apps"
            )
            UsageMonitorService.start(container.appContext)
            showSnack("App Block active for $durationMinutes min")
        }
    }

    fun cancelShutter(session: LockSession) {
        viewModelScope.launch {
            if (session.strict) {
                showSnack("Strict App Block cannot be cancelled early.")
                return@launch
            }
            repo.endLockSession(session.id)
            showSnack("App Block ended")
        }
    }

    // App Limits (Daily Caps)
    fun setDailyCap(app: ProtectedApp, minutes: Int) {
        viewModelScope.launch {
            repo.upsertProtectedApp(app.copy(dailyCapMinutes = minutes.coerceIn(0, 360)))
        }
    }

    fun applyAppLimitsWizard(
        packages: Set<String>,
        minutes: Int,
        warn80: Boolean,
        behavior: String,
        allowEmergencyBreak: Boolean
    ) {
        viewModelScope.launch {
            val existingByPkg = uiState.value.protectedApps.associateBy { it.packageName }
            val installedByPkg = uiState.value.installedApps.associateBy { it.packageName }
            packages.forEach { pkg ->
                val cur = existingByPkg[pkg] ?: ProtectedApp(
                    packageName = pkg,
                    displayName = installedByPkg[pkg]?.label ?: pkg
                )
                repo.upsertProtectedApp(
                    cur.copy(
                        dailyCapMinutes = minutes.coerceIn(1, 360),
                        dailyCapWarn80 = warn80,
                        dailyCapBehavior = behavior,
                        dailyCapAllowEmergencyBreak = allowEmergencyBreak
                    )
                )
            }
            showSnack("App Limit set (${minutes}m/day) for ${packages.size} apps")
        }
    }

    // 5 Second Pause
    fun setBreathGateGlobal(enabled: Boolean, seconds: Int) {
        viewModelScope.launch {
            repo.settings.setBreathGate(enabled, seconds)
        }
    }

    fun setPauseReminderSentence(sentence: String) {
        viewModelScope.launch {
            repo.settings.setPauseReminderSentence(sentence)
            showSnack("Reminder sentence saved")
        }
    }

    fun completePauseWizard(selectedPackages: Set<String>, baseSeconds: Int, reminder: String) {
        viewModelScope.launch {
            val existingByPkg = uiState.value.protectedApps.associateBy { it.packageName }
            val installedByPkg = uiState.value.installedApps.associateBy { it.packageName }
            selectedPackages.forEach { pkg ->
                val cur = existingByPkg[pkg] ?: ProtectedApp(
                    packageName = pkg,
                    displayName = installedByPkg[pkg]?.label ?: pkg
                )
                repo.upsertProtectedApp(cur.copy(breathGateEnabled = true, breathSeconds = baseSeconds))
            }
            repo.settings.setBreathGate(true, baseSeconds)
            repo.settings.setPauseReminderSentence(reminder)
            repo.settings.setPauseWizardCompleted(true)
            showSnack("5 Second Pause ready for ${selectedPackages.size} apps")
        }
    }

    fun toggleAppBreathGate(app: ProtectedApp, enabled: Boolean) {
        viewModelScope.launch {
            repo.upsertProtectedApp(app.copy(breathGateEnabled = enabled, breathSeconds = uiState.value.settings.breathGateSeconds))
        }
    }

    // Schedule Blocker (Once & Repeat)
    fun saveRoutine(routine: Routine) {
        viewModelScope.launch {
            repo.upsertRoutine(routine)
            container.scheduleManager.ensureScheduled()
            showSnack("Saved schedule \"${routine.name}\"")
        }
    }

    fun deleteRoutine(routine: Routine) {
        viewModelScope.launch { repo.deleteRoutine(routine) }
    }

    // Lock My Phone
    fun startLockMyPhone(durationMinutes: Int, strict: Boolean = true) {
        viewModelScope.launch {
            repo.startLockSession(
                type = "LOCK_PHONE",
                durationMinutes = durationMinutes,
                strict = strict,
                note = "Lock My Phone"
            )
            UsageMonitorService.start(container.appContext)
            showSnack("Phone locked for ${formatDurationBrief(durationMinutes)}")
        }
    }

    fun endLockMyPhoneWithKeyholder(code: String): Boolean {
        val kh = uiState.value.keyholder ?: return false
        val valid = KeyholderCrypto.verifyCode(kh.sharedSecret, code)
        if (valid) {
            viewModelScope.launch {
                repo.endLockSessionsByType("LOCK_PHONE")
                repo.endLockSessionsByType("SEALED_HOUR")
                showSnack("Phone unlocked via Keyholder code")
            }
        }
        return valid
    }

    fun saveRegularSealedHour(enabled: Boolean, startMin: Int, endMin: Int, daysMask: Int) {
        viewModelScope.launch {
            repo.settings.setSealedRegular(enabled, startMin, endMin, daysMask)
            showSnack(if (enabled) "Lock My Phone schedule saved" else "Lock My Phone schedule paused")
        }
    }

    // Monk Mode (Bare Mode)
    fun setBareMode(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && uiState.value.isPledged("BARE_MODE")) {
                showSnack("Monk Mode is locked by your active Commit.")
                return@launch
            }
            repo.settings.setBareModeEnabled(enabled)
            if (!enabled) repo.endLockSessionsByType("BARE_MODE")
        }
    }

    fun startMonkModeTimed(durationMinutes: Int) {
        viewModelScope.launch {
            repo.startLockSession(type = "BARE_MODE", durationMinutes = durationMinutes, strict = false, note = "Monk Mode")
            repo.settings.setBareModeEnabled(true)
            UsageMonitorService.start(container.appContext)
            showSnack("Monk Mode active for $durationMinutes min")
        }
    }

    fun toggleBareModeAllowed(app: ProtectedApp, allowed: Boolean) {
        viewModelScope.launch {
            repo.upsertProtectedApp(app.copy(bareModeAllowed = allowed))
        }
    }

    // Koustav Strict Mode (Total phone control: voice calls ONLY, zero messages/apps/notifications)
    fun startKoustavStrictMode(durationMinutes: Int) {
        val safeMinutes = durationMinutes.coerceIn(5, 24 * 60)
        viewModelScope.launch {
            repo.endLockSessionsByType("KOUSTAV_STRICT")
            repo.startLockSession(
                type = "KOUSTAV_STRICT",
                durationMinutes = safeMinutes,
                strict = true,
                emergencyPasses = 0,
                note = "Koustav Strict Mode · Voice calls only"
            )
            repo.settings.setMasterProtection(true)
            repo.settings.setTamperGuardEnabled(true)
            RuntimeEngineState.setKoustavStrictActive(true)
            UsageMonitorService.start(container.appContext)
            showSnack("Koustav Strict Mode ON for ${formatDurationBrief(safeMinutes)} · Voice calls only")
        }
    }

    fun tryUnlockKoustavStrictWithKeyholder(code: String): Boolean {
        val kh = uiState.value.keyholder ?: return false
        val valid = KeyholderCrypto.verifyCode(kh.sharedSecret, code)
        if (valid) {
            viewModelScope.launch {
                repo.endLockSessionsByType("KOUSTAV_STRICT")
                RuntimeEngineState.setKoustavStrictActive(false)
                showSnack("Koustav Strict Mode unlocked via Keyholder code")
            }
        }
        return valid
    }

    // Lockdown
    fun startLockdown(durationMinutes: Int) {
        viewModelScope.launch {
            repo.startLockSession(
                type = "LOCKDOWN",
                durationMinutes = durationMinutes,
                strict = true,
                note = "Phone-wide Lockdown"
            )
            UsageMonitorService.start(container.appContext)
            showSnack("Lockdown started for ${formatDurationBrief(durationMinutes)}")
        }
    }

    fun tryUnlockLockdownWithKeyholderCode(code: String): Boolean {
        val kh = uiState.value.keyholder ?: return false
        val valid = KeyholderCrypto.verifyCode(kh.sharedSecret, code)
        if (valid) {
            viewModelScope.launch {
                repo.endLockSessionsByType("LOCKDOWN")
                showSnack("Lockdown unlocked via Keyholder code")
            }
        }
        return valid
    }

    fun unlockLockdownViaPhraseEscape() {
        viewModelScope.launch {
            repo.endLockSessionsByType("LOCKDOWN")
            showSnack("Lockdown ended via mindful escape")
        }
    }

    // Make a Commit (Pledge) — supports 2h, 6h, 12h, days, and custom days/hours/minutes
    fun startPledge(title: String, days: Int, protections: Set<String>) {
        startPledgeMinutes(title, days.coerceIn(1, 90) * 24L * 60L, protections)
    }

    fun startPledgeMinutes(title: String, durationMinutes: Long, protections: Set<String>) {
        if (protections.isEmpty()) {
            showSnack("Select at least one protection to commit to")
            return
        }
        val safeMinutes = durationMinutes.coerceIn(15L, 90L * 24L * 60L)
        viewModelScope.launch {
            repo.startPledgeDuration(title, safeMinutes, protections)
            repo.settings.setMasterProtection(true)
            if ("FEED_GUARD" in protections) repo.settings.setFeedGuardEnabled(true)
            if ("CLEAN_NET" in protections) {
                val s = uiState.value.settings
                repo.settings.setCleanNet(true, s.cleanNetKeywords, s.cleanNetDomains)
            }
            if ("TAMPER_GUARD" in protections) repo.settings.setTamperGuardEnabled(true)
            if ("BARE_MODE" in protections) repo.settings.setBareModeEnabled(true)
            showSnack("Commit locked for ${formatDurationBrief(safeMinutes.toInt())}")
        }
    }

    // Scroll Limit
    fun setScrollLimitGlobal(enabled: Boolean, minutes: Int, breakSec: Int = 30, resetSec: Int = 60) {
        viewModelScope.launch {
            repo.settings.setScrollLimitSettings(enabled, minutes, breakSec, resetSec)
        }
    }

    fun toggleAppScrollLimit(app: ProtectedApp, enabled: Boolean, minutes: Int) {
        viewModelScope.launch {
            repo.upsertProtectedApp(app.copy(scrollLimitEnabled = enabled, scrollBudgetMinutes = minutes))
        }
    }

    // Notification Blocker (Quiet Alerts)
    fun setQuietAlerts(enabled: Boolean) {
        viewModelScope.launch { repo.settings.setQuietAlertsEnabled(enabled) }
    }

    fun toggleAppQuietAlert(app: ProtectedApp, muted: Boolean) {
        viewModelScope.launch { repo.upsertProtectedApp(app.copy(quietAlertsEnabled = muted)) }
    }

    // Clean Net (4 layers) & Website Blocker
    fun saveCleanNet(
        enabled: Boolean,
        keywords: List<String>,
        domains: List<String>,
        dnsConfirmed: Boolean? = null,
        keywordsEnabled: Boolean? = null,
        domainsEnabled: Boolean? = null
    ) {
        viewModelScope.launch {
            if (!enabled && uiState.value.isPledged("CLEAN_NET")) {
                showSnack("Clean Net is locked by your active Commit.")
                return@launch
            }
            repo.settings.setCleanNet(enabled, keywords, domains, dnsConfirmed, keywordsEnabled, domainsEnabled)
        }
    }

    fun saveWebsiteBlocker(enabled: Boolean, domains: List<String>) {
        viewModelScope.launch {
            repo.settings.setWebsiteBlocker(enabled, domains)
        }
    }

    // Tamper Guard
    fun setTamperGuard(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && (uiState.value.isPledged("TAMPER_GUARD") || uiState.value.activeLockdown != null || uiState.value.activeKoustavStrict != null)) {
                showSnack("Tamper Guard stays on during active Commit, Lockdown, or Koustav Strict Mode.")
                return@launch
            }
            repo.settings.setTamperGuardEnabled(enabled)
        }
    }

    // Study Mode (Deep Session)
    fun startDeepSession(
        subject: StudySubject,
        plannedMinutes: Int,
        blockApps: Boolean,
        blockNotifications: Boolean,
        keepScreenOn: Boolean,
        task: TaskItem? = null
    ) {
        viewModelScope.launch {
            val state = ActiveDeepSessionState(
                subjectId = subject.id,
                subjectName = subject.name,
                subjectColorHex = subject.colorHex,
                plannedMinutes = plannedMinutes.coerceIn(5, 240),
                remainingSeconds = plannedMinutes.coerceIn(5, 240) * 60,
                isRunning = true,
                isPaused = false,
                startedAtMs = System.currentTimeMillis(),
                blockApps = blockApps,
                blockNotifications = blockNotifications,
                keepScreenOn = keepScreenOn,
                taskId = task?.id,
                taskTitle = task?.title
            )
            repo.settings.saveActiveDeepSession(state)
            UsageMonitorService.start(container.appContext)
        }
    }

    fun toggleDeepSessionPause() {
        viewModelScope.launch {
            val current = uiState.value.settings.activeDeepSession ?: return@launch
            repo.settings.saveActiveDeepSession(current.copy(isPaused = !current.isPaused))
        }
    }

    fun finishDeepSessionEarly() {
        viewModelScope.launch {
            val current = uiState.value.settings.activeDeepSession ?: return@launch
            val elapsedSec = (current.plannedMinutes * 60 - current.remainingSeconds).coerceAtLeast(60)
            val completedMin = (elapsedSec / 60).coerceAtLeast(1)
            repo.recordStudySession(
                subjectId = current.subjectId,
                subjectName = current.subjectName,
                plannedMinutes = current.plannedMinutes,
                completedMinutes = completedMin,
                startedAtMs = current.startedAtMs,
                taskId = current.taskId
            )
            repo.settings.saveActiveDeepSession(current.copy(isRunning = false, isPaused = false, remainingSeconds = 0))
        }
    }

    fun dismissCompletedDeepSession() {
        viewModelScope.launch { repo.settings.saveActiveDeepSession(null) }
    }

    fun updateActiveDeepSessionToggles(blockApps: Boolean, blockNotifications: Boolean, keepScreenOn: Boolean) {
        viewModelScope.launch {
            val current = uiState.value.settings.activeDeepSession ?: return@launch
            repo.settings.saveActiveDeepSession(
                current.copy(
                    blockApps = blockApps,
                    blockNotifications = blockNotifications,
                    keepScreenOn = keepScreenOn
                )
            )
        }
    }

    fun toggleDeepSessionAllowedApp(app: ProtectedApp, allowed: Boolean) {
        viewModelScope.launch { repo.upsertProtectedApp(app.copy(deepSessionAllowed = allowed)) }
    }

    fun saveSubject(name: String, colorHex: Long, existing: StudySubject? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.upsertSubject(
                existing?.copy(name = name.trim(), colorHex = colorHex)
                    ?: StudySubject(name = name.trim(), colorHex = colorHex)
            )
        }
    }

    fun deleteSubject(subject: StudySubject) {
        viewModelScope.launch { repo.deleteSubject(subject) }
    }

    // Tasks
    fun addTask(title: String, dateKey: String, estimatedMinutes: Int = 25, subjectId: Long? = null) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repo.upsertTask(
                TaskItem(
                    title = title.trim(),
                    dateKey = dateKey,
                    completed = false,
                    subjectId = subjectId,
                    estimatedMinutes = estimatedMinutes
                )
            )
        }
    }

    fun toggleTaskCompleted(task: TaskItem) {
        viewModelScope.launch { repo.upsertTask(task.copy(completed = !task.completed)) }
    }

    fun deleteTask(task: TaskItem) {
        viewModelScope.launch { repo.deleteTask(task) }
    }

    // Class Routine & Gentle Slide-Down Notification Reminders
    fun saveClassSession(session: ClassSession) {
        if (session.subject.isBlank()) return
        viewModelScope.launch {
            repo.upsertClassSession(session.copy(subject = session.subject.trim()))
            container.scheduleManager.rescheduleClassReminders(repo)
            showSnack("Saved ${session.subject} (${session.mode.lowercase()} class)")
        }
    }

    fun toggleClassSession(session: ClassSession, enabled: Boolean) {
        viewModelScope.launch {
            repo.upsertClassSession(session.copy(enabled = enabled))
            container.scheduleManager.rescheduleClassReminders(repo)
        }
    }

    fun deleteClassSession(session: ClassSession) {
        viewModelScope.launch {
            repo.deleteClassSession(session)
            container.scheduleManager.rescheduleClassReminders(repo)
            showSnack("Removed ${session.subject}")
        }
    }

    fun setClassReminderConfig(enabled: Boolean? = null, minutesBefore: Int? = null, atStart: Boolean? = null) {
        viewModelScope.launch {
            repo.settings.setClassReminderConfig(enabled, minutesBefore, atStart)
            container.scheduleManager.rescheduleClassReminders(repo)
            if (minutesBefore != null) {
                showSnack("Class reminders set to $minutesBefore min before class")
            }
        }
    }

    fun sendTestClassNotification() {
        val sample = uiState.value.classSessions.firstOrNull { it.startMinuteOfDay >= 0 }
            ?: ClassSession(subject = "Physics", mode = "OFFLINE", dayOfWeek = 1, startMinuteOfDay = 17 * 60)
        val lead = uiState.value.settings.classReminderMinutesBefore
        ClassReminderNotifier.postGentleClassNotification(
            context = container.appContext,
            session = sample,
            isPreReminder = true,
            leadMinutes = lead
        )
        showSnack("Sent gentle slide-down reminder preview")
    }

    // Settings & Profile
    fun setTheme(themeId: StillwaterThemeId) = viewModelScope.launch { repo.settings.setTheme(themeId) }
    fun setReduceMotion(enabled: Boolean) = viewModelScope.launch { repo.settings.setReduceMotion(enabled) }
    fun setDailyGoalHours(hours: Int) = viewModelScope.launch { repo.settings.setDailyGoalHours(hours) }
    fun setNewDayHour(hour: Int) = viewModelScope.launch { repo.settings.setNewDayHour(hour) }
    fun setUserName(name: String) = viewModelScope.launch { repo.settings.setUserName(name) }
    fun setAllowWhatsAppDuringLock(enabled: Boolean) = viewModelScope.launch {
        repo.settings.setAllowWhatsAppDuringLock(enabled)
        showSnack(if (enabled) "WhatsApp allowed for emergency & chat during locks" else "WhatsApp blocked during full locks")
    }
    fun setAllowInstagramChatDuringLock(enabled: Boolean) = viewModelScope.launch {
        repo.settings.setAllowInstagramChatDuringLock(enabled)
        showSnack(if (enabled) "Instagram chatting allowed during locks (Reels strictly locked)" else "Instagram blocked during full locks")
    }
    fun setTodoScrollReminder(enabled: Boolean, intervalMinutes: Int? = null) = viewModelScope.launch {
        repo.settings.setTodoScrollReminder(enabled, intervalMinutes)
        if (intervalMinutes != null) {
            showSnack("To-Do scroll reminder set to every ${intervalMinutes}m")
        }
    }
    fun setDailyScreenTimeCap(
        enabled: Boolean? = null,
        minutes: Int? = null,
        lockOverCap: Boolean? = null
    ) = viewModelScope.launch {
        repo.settings.setDailyScreenTimeCap(enabled, minutes, lockOverCap)
        if (minutes != null) {
            val h = minutes / 60
            val m = minutes % 60
            val label = if (m == 0) "${h}h" else "${h}h ${m}m"
            showSnack("Daily screen time cap set to $label")
        } else if (enabled != null) {
            showSnack(if (enabled) "Screen Time Guard ON — keeping screen time low" else "Screen Time Guard paused")
        }
    }
    fun setGeminiApiKey(key: String) = viewModelScope.launch {
        repo.settings.setGeminiApiKey(key)
        showSnack(if (key.isBlank()) "Gemini API key cleared" else "Wren Coach key saved locally")
    }

    // Keyholder
    fun saveKeyholder(contactName: String, sharedSecret: String) {
        viewModelScope.launch {
            repo.saveKeyholder(contactName.ifBlank { "Trusted Keyholder" }, sharedSecret)
            showSnack("Keyholder saved locally")
        }
    }

    fun clearKeyholder() = viewModelScope.launch {
        repo.clearKeyholder()
        showSnack("Keyholder removed")
    }

    // Optional Wren Coach (Gemini REST with user-supplied key + Google Search grounding)
    fun askWrenCoach(prompt: String, useGoogleSearch: Boolean = true) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        val s = uiState.value
        val key = s.settings.geminiApiKey
        _coachMessages.value = _coachMessages.value + CoachMessage(isUser = true, text = trimmed)

        if (key.isBlank()) {
            _coachMessages.value = _coachMessages.value + CoachMessage(
                isUser = false,
                text = "Add a key to enable the coach. Go to You → Settings → Wren Coach to paste your Gemini API key."
            )
            return
        }

        viewModelScope.launch {
            _coachLoading.value = true
            val jeeSnap = JeeLocalAnalyzer.analyze(
                today = LocalDate.now(),
                subjects = s.studySubjects,
                sessions = s.studySessions,
                tasks = s.tasks,
                classSessions = s.classSessions,
                todayBlocks = s.todayBlockCount,
                totalBlocks = s.totalBlockCount
            )
            val summary = "Name: ${s.settings.userName.ifBlank { "Friend" }}, " +
                "Streak: ${s.settings.streakDays} days, " +
                "Today's feeds stopped: ${s.todayBlockCount}, " +
                "Active protections: ${s.activeProtectionsCount}/16, " +
                jeeSnap.promptSummary
            val res = container.coachClient.askWren(key, trimmed, summary, useGoogleSearch)
            _coachLoading.value = false
            res.onSuccess { reply ->
                _coachMessages.value = _coachMessages.value + CoachMessage(
                    isUser = false,
                    text = reply.text,
                    citations = reply.citations
                )
            }.onFailure { err ->
                _coachMessages.value = _coachMessages.value + CoachMessage(
                    isUser = false,
                    text = err.localizedMessage ?: "Couldn't reach Gemini right now. Check your key or connection."
                )
            }
        }
    }

    // JEE January 20 Google Search Deep Research & Study Plan Audit
    fun runJeeDeepResearch(question: String = "") {
        val s = uiState.value
        val key = s.settings.geminiApiKey
        if (key.isBlank()) {
            _jeeUi.update {
                it.copy(
                    isResearchRunning = false,
                    researchError = "Add your Gemini API key in Settings first to run live Google Search & Deep Research."
                )
            }
            return
        }

        val snapshot = JeeLocalAnalyzer.analyze(
            today = LocalDate.now(),
            subjects = s.studySubjects,
            sessions = s.studySessions,
            tasks = s.tasks,
            classSessions = s.classSessions,
            todayBlocks = s.todayBlockCount,
            totalBlocks = s.totalBlockCount
        )

        viewModelScope.launch {
            _jeeUi.update {
                it.copy(
                    isResearchRunning = true,
                    researchStage = "Scanning your classes, tasks & PCM study logs…",
                    researchError = null
                )
            }
            val res = container.coachClient.runJeeDeepResearchAndPlan(
                apiKey = key,
                snapshot = snapshot,
                focusQuestion = question,
                onStageChange = { stage ->
                    _jeeUi.update { it.copy(researchStage = stage) }
                }
            )
            res.onSuccess { result ->
                _jeeUi.update {
                    it.copy(
                        isResearchRunning = false,
                        researchStage = "",
                        researchResult = result,
                        researchError = null
                    )
                }
            }.onFailure { err ->
                _jeeUi.update {
                    it.copy(
                        isResearchRunning = false,
                        researchStage = "",
                        researchError = err.localizedMessage ?: "Google Search research failed. Check your Gemini key or internet."
                    )
                }
            }
        }
    }

    // Smart Semantic Search & Match (Gemini batchEmbedContents + Cosine Similarity)
    fun runSmartSemanticSearch(query: String) {
        val trimmed = query.trim()
        val s = uiState.value
        val key = s.settings.geminiApiKey
        _jeeUi.update { it.copy(semanticQuery = trimmed, semanticError = null) }

        if (trimmed.isEmpty()) {
            _jeeUi.update { it.copy(semanticMatches = emptyList(), isSearchingSemantic = false) }
            return
        }
        if (key.isBlank()) {
            _jeeUi.update {
                it.copy(
                    isSearchingSemantic = false,
                    semanticError = "Add your Gemini API key in Settings to run AI Semantic Search & Match."
                )
            }
            return
        }

        val corpus = JeeSyllabusCorpus.buildCorpus(
            tasks = s.tasks,
            classSessions = s.classSessions,
            subjects = s.studySubjects,
            sessions = s.studySessions
        )

        viewModelScope.launch {
            _jeeUi.update { it.copy(isSearchingSemantic = true, semanticError = null) }
            val res = container.coachClient.smartSemanticMatch(
                apiKey = key,
                query = trimmed,
                candidates = corpus,
                topK = 8
            )
            res.onSuccess { matches ->
                _jeeUi.update {
                    it.copy(
                        isSearchingSemantic = false,
                        semanticMatches = matches,
                        semanticError = null
                    )
                }
            }.onFailure { err ->
                _jeeUi.update {
                    it.copy(
                        isSearchingSemantic = false,
                        semanticError = err.localizedMessage ?: "Semantic search failed. Check your Gemini API key."
                    )
                }
            }
        }
    }

    fun addSuggestedJeeTaskToTodo(title: String, subjectHint: String, estimatedMinutes: Int) {
        if (title.isBlank()) return
        val s = uiState.value
        val dateKey = repo.currentDateKey(s.settings.newDayHour)
        val matchedSubject = s.studySubjects.firstOrNull {
            it.name.contains(subjectHint, ignoreCase = true) ||
                subjectHint.contains(it.name, ignoreCase = true)
        } ?: s.studySubjects.firstOrNull()
        addTask(
            title = title,
            dateKey = dateKey,
            estimatedMinutes = estimatedMinutes.coerceIn(15, 180),
            subjectId = matchedSubject?.id
        )
        showSnack("Added to To-do (${estimatedMinutes}m)")
    }

    // Dedicated JEE 2025 Daily Revision Modules & Mock Test Schedule Generator (Gemini AI + Room persistence)
    fun generateJeeModulesAndMocks(strategyMode: String, customFocus: String = "") {
        val s = uiState.value
        val key = s.settings.geminiApiKey
        if (key.isBlank()) {
            _jeeUi.update {
                it.copy(
                    isGeneratingPlan = false,
                    plannerError = "Add your Gemini API key in Settings to generate daily revision modules & mock schedules."
                )
            }
            return
        }

        val snapshot = JeeLocalAnalyzer.analyze(
            today = LocalDate.now(),
            subjects = s.studySubjects,
            sessions = s.studySessions,
            tasks = s.tasks,
            classSessions = s.classSessions,
            todayBlocks = s.todayBlockCount,
            totalBlocks = s.totalBlockCount
        )
        val completedModules = s.jeePlanItems
            .filter { it.kind == "REVISION_MODULE" && it.completed }
            .joinToString("; ") { "${it.title} (${it.subject})" }
        val pastMocks = s.jeePlanItems
            .filter { it.kind == "MOCK_TEST" && (it.completed || it.mockScoreOutOf300 != null) }
            .joinToString("; ") {
                val score = it.mockScoreOutOf300?.let { sc -> "$sc/300" } ?: "completed"
                "${it.title} ($score)"
            }

        viewModelScope.launch {
            _jeeUi.update {
                it.copy(
                    isGeneratingPlan = true,
                    plannerStage = "Auditing your JEE progress & class timetable…",
                    plannerError = null
                )
            }
            val res = container.coachClient.generateJeeRevisionAndMocks(
                apiKey = key,
                snapshot = snapshot,
                completedModulesSummary = completedModules,
                mockScoresSummary = pastMocks,
                strategyMode = strategyMode,
                customFocus = customFocus,
                onStageChange = { stage ->
                    _jeeUi.update { it.copy(plannerStage = stage) }
                }
            )
            res.onSuccess { generated ->
                val toPersist = buildList {
                    generated.revisionModules.forEach { m ->
                        add(
                            JeePlanItem(
                                kind = "REVISION_MODULE",
                                title = m.title,
                                subject = m.subject,
                                topicsSummary = m.topicsSummary,
                                scheduledDayLabel = m.dayLabel,
                                scheduledTimeSlot = m.timeSlot,
                                durationMinutes = m.durationMinutes,
                                priority = m.priority
                            )
                        )
                    }
                    generated.mockTests.forEach { mk ->
                        add(
                            JeePlanItem(
                                kind = "MOCK_TEST",
                                title = mk.title,
                                subject = mk.scopeSubject,
                                topicsSummary = mk.analysisFocus,
                                scheduledDayLabel = mk.dayLabel,
                                scheduledTimeSlot = mk.timeSlot,
                                durationMinutes = mk.durationMinutes,
                                priority = "HIGH"
                            )
                        )
                    }
                }
                repo.replaceIncompleteJeePlan(toPersist)
                _jeeUi.update {
                    it.copy(
                        isGeneratingPlan = false,
                        plannerStage = "",
                        plannerCoachNote = generated.coachNote,
                        plannerModelUsed = generated.modelUsed,
                        plannerCitations = generated.citations,
                        plannerError = null
                    )
                }
                showSnack("Generated ${generated.revisionModules.size} revision modules & ${generated.mockTests.size} mocks")
            }.onFailure { err ->
                _jeeUi.update {
                    it.copy(
                        isGeneratingPlan = false,
                        plannerStage = "",
                        plannerError = err.localizedMessage ?: "Couldn't generate JEE plan right now. Check your key or connection."
                    )
                }
            }
        }
    }

    fun toggleJeePlanItemCompleted(item: JeePlanItem) {
        viewModelScope.launch {
            val nextDone = !item.completed
            repo.upsertJeePlanItem(item.copy(completed = nextDone))
            if (nextDone) {
                repo.settings.addXp(if (item.kind == "MOCK_TEST") 60 else 25)
                showSnack(if (item.kind == "MOCK_TEST") "Mock marked done! +60 XP" else "Revision module complete! +25 XP")
            }
        }
    }

    fun recordJeeMockScore(item: JeePlanItem, scoreOutOf300: Int) {
        val safeScore = scoreOutOf300.coerceIn(0, 300)
        viewModelScope.launch {
            repo.upsertJeePlanItem(item.copy(completed = true, mockScoreOutOf300 = safeScore))
            repo.settings.addXp(60)
            showSnack("Saved mock score: $safeScore / 300")
        }
    }

    fun deleteJeePlanItem(item: JeePlanItem) {
        viewModelScope.launch {
            repo.deleteJeePlanItem(item)
        }
    }

    fun startDeepSessionForJeeItem(item: JeePlanItem) {
        val s = uiState.value
        val matchedSubject = s.studySubjects.firstOrNull {
            it.name.contains(item.subject, ignoreCase = true) ||
                item.subject.contains(it.name, ignoreCase = true) ||
                (item.kind == "MOCK_TEST" && it.name.contains("mock", ignoreCase = true))
        } ?: s.studySubjects.firstOrNull()
            ?: StudySubject(id = 1, name = item.subject, colorHex = SubjectSwatchColors[0])
        val tempTask = TaskItem(
            title = item.title,
            dateKey = repo.currentDateKey(s.settings.newDayHour),
            estimatedMinutes = item.durationMinutes.coerceIn(15, 240)
        )
        startDeepSession(
            subject = matchedSubject,
            plannedMinutes = item.durationMinutes.coerceIn(15, 240),
            blockApps = true,
            blockNotifications = true,
            keepScreenOn = false,
            task = tempTask
        )
    }

    private fun formatDurationBrief(minutes: Int): String {
        val d = minutes / (24 * 60)
        val remAfterDays = minutes % (24 * 60)
        val h = remAfterDays / 60
        val m = remAfterDays % 60
        return buildList {
            if (d > 0) add("${d}d")
            if (h > 0) add("${h}h")
            if (m > 0 || isEmpty()) add("${m}m")
        }.joinToString(" ")
    }

    private data class GroupA(
        val settings: UserSettings,
        val health: PermissionHealth,
        val apps: List<ProtectedApp>,
        val routines: List<Routine>,
        val pledges: List<Pledge>
    )

    private data class GroupB(
        val locks: List<LockSession>,
        val subjects: List<StudySubject>,
        val sessions: List<StudySession>,
        val recentBlocks: List<BlockEvent>,
        val last20Blocks: List<BlockEvent>
    )

    private data class GroupC(
        val todayBlocks: Int,
        val totalBlocks: Int,
        val loans: List<ReelLoan>,
        val activeLoan: ReelLoan?,
        val debts: List<LoanDebt>
    )

    private data class GroupD(
        val todayUsage: List<UsageDaily>,
        val allUsage: List<UsageDaily>,
        val tasks: List<TaskItem>,
        val keyholder: KeyholderConfig?,
        val pill: LiveLoanPillState
    )

    private data class ExtraGroup(
        val apps: List<InstalledAppInfo>,
        val snack: String?,
        val classes: List<ClassSession>,
        val jeeItems: List<JeePlanItem>
    )

    private data class GroupE(
        val todayAllowance: AllowanceDay?,
        val recentAllowances: List<AllowanceDay>,
        val pauseStats: List<PauseAppStat>,
        val turnOffAttempts: List<TurnOffAttempt>,
        val installedApps: List<InstalledAppInfo>,
        val snack: String?,
        val classSessions: List<ClassSession>,
        val jeeItems: List<JeePlanItem>
    )

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StillwaterViewModel(container) as T
                }
            }
    }
}
