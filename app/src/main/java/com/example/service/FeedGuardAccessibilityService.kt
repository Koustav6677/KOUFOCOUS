package com.example.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.StillwaterApp
import com.example.data.StillwaterRepository
import com.example.data.db.ProtectedApp
import com.example.data.db.ReelLoan
import com.example.data.prefs.BreakCountingMode
import com.example.data.prefs.UserSettings
import com.example.data.rules.AppDetectionRule
import com.example.data.rules.DetectionRuleSet
import com.example.data.rules.DetectionRulesLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Core KouFocus AccessibilityService:
 * 0. Enforces Koustav Strict Mode (total phone control: ONLY voice calls allowed, zero messages/apps).
 * 1. Detects short-video feeds (YouTube Shorts, Instagram Reels & Explore, Facebook Reels & Video tab,
 *    Facebook Lite Reels, TikTok feed) using assets/detection_rules.json + structural UI detectors +
 *    a 700ms active foreground watchdog so playing videos never escape detection.
 * 2. Honours active Breaks (Daily Break Allowance) and re-blocks immediately at zero.
 * 3. Enforces 5 Second Pause, Scroll Limit, App Block, App Limits, Lock My Phone, Monk Mode,
 *    Lockdown, Study Mode, Clean Net, Website Blocker, and Tamper Guard.
 *
 * Honest limitation: no user-space AccessibilityService can defeat Safe Mode, ADB,
 * factory reset, or aggressive OEM task killers.
 */
class FeedGuardAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: StillwaterRepository
    private lateinit var overlayController: BlockOverlayController

    @Volatile private var cachedSettings: UserSettings = UserSettings()
    @Volatile private var cachedApps: Map<String, ProtectedApp> = emptyMap()
    @Volatile private var cachedRules: DetectionRuleSet = DetectionRuleSet()
    @Volatile private var activeKoustavStrictEndMs: Long = 0L
    @Volatile private var activeKoustavStrictId: Long = 0L

    private var lastEvalMs: Long = 0L
    private var consecutiveHits: Int = 0
    private var lastHitSurface: String = ""
    private var lastForegroundPkg: String = ""
    private var lastOverlayTriggerMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        val container = StillwaterApp.from(this)
        repository = container.repository
        overlayController = container.overlayController
        RuntimeEngineState.setAccessibilityConnected(true)

        scope.launch {
            repository.settings.settingsFlow.collectLatest { settings ->
                cachedSettings = settings
                cachedRules = DetectionRulesLoader.loadEffective(
                    this@FeedGuardAccessibilityService,
                    settings.customDetectionRulesJson
                )
            }
        }
        scope.launch {
            repository.protectedApps.collectLatest { list ->
                cachedApps = list.associateBy { it.packageName }
            }
        }
        scope.launch {
            repository.lockSessions.collectLatest { sessions ->
                val now = System.currentTimeMillis()
                val strict = sessions
                    .filter { it.active && it.type == "KOUSTAV_STRICT" && it.endAtMs > now }
                    .maxByOrNull { it.endAtMs }
                activeKoustavStrictEndMs = strict?.endAtMs ?: 0L
                activeKoustavStrictId = strict?.id ?: 0L
                RuntimeEngineState.setKoustavStrictActive(strict != null)
            }
        }
        scope.launch {
            repository.activeReelLoan.collectLatest { loan ->
                RuntimeEngineState.updateActiveBreak(loan, cachedSettings.breakCountingMode)
            }
        }
        scope.launch(Dispatchers.Main) {
            RuntimeEngineState.breakExpiredEvents.collect {
                runCatching { handleBreakExpiredNow() }
            }
        }

        // Active 700ms foreground watchdog:
        // Video players (YouTube Shorts, Instagram Reels) render on SurfaceView/TextureView and
        // often emit ZERO accessibility events after playback starts. Polling rootInActiveWindow
        // while a guarded app or Koustav Strict Mode is active closes that loophole completely.
        scope.launch {
            while (isActive) {
                delay(700L)
                runCatching { runWatchdogTick() }
            }
        }
    }

    private fun handleBreakExpiredNow() {
        val root = rootInActiveWindow ?: return
        try {
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg.isBlank() || pkg == packageName) return
            if (enforceKoustavStrictIfNeeded(pkg)) return
            val settings = cachedSettings
            if (!settings.masterProtectionEnabled) return

            val isGuardedFeedApp = cachedApps[pkg]?.feedGuardEnabled == true ||
                cachedRules.apps.any { it.packageName == pkg }
            if (isGuardedFeedApp &&
                (settings.feedGuardEnabled || (pkg == RuntimeEngineState.INSTAGRAM_PACKAGE && settings.allowInstagramChatDuringLock))
            ) {
                lastOverlayTriggerMs = 0L // Allow immediate auto-reblock when pause expires
                consecutiveHits = 2
                evaluateFeedGuard(pkg, root)
            }
        } finally {
            @Suppress("DEPRECATION")
            runCatching { root.recycle() }
        }
    }

    private fun isKoustavStrictActiveNow(): Boolean {
        val active = activeKoustavStrictEndMs > System.currentTimeMillis()
        if (!active && RuntimeEngineState.isKoustavStrictActive.value) {
            RuntimeEngineState.setKoustavStrictActive(false)
        }
        return active
    }

    private fun activeFeedBreakNow(): ReelLoan? {
        if (isKoustavStrictActiveNow()) return null
        return RuntimeEngineState.isBreakCurrentlyActive()
    }

    private fun enforceKoustavStrictIfNeeded(pkg: String): Boolean {
        if (!isKoustavStrictActiveNow()) return false
        if (pkg.isBlank() || pkg == packageName) return false
        if (pkg in RuntimeEngineState.VOICE_CALL_ONLY_PACKAGES || isLauncherPackage(pkg)) return false

        val minsLeft = ((activeKoustavStrictEndMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1)
        val sessionId = activeKoustavStrictId
        scope.launch {
            runCatching {
                bounceAndShow(
                    pkg = pkg,
                    surface = "koustav_strict",
                    rule = "koustav_strict_voice_only",
                    mode = BlockScreenMode.KOUSTAV_STRICT,
                    headline = "Koustav Strict Mode is active.",
                    subtitle = "$minsLeft min left. Only voice calls are allowed — messages and all other apps stay locked.",
                    strict = true,
                    lockSessionId = sessionId
                )
            }
        }
        return true
    }

    private fun runWatchdogTick() {
        if (RuntimeEngineState.checkAndClearExpiredWallBreak()) {
            lastOverlayTriggerMs = 0L
            RuntimeEngineState.updateOnShortVideoFeed(false)
            scope.launch {
                runCatching { repository.getValidActiveBreakOnce() }
            }
        }
        val root = rootInActiveWindow ?: return
        try {
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg.isBlank() || pkg == packageName) return

            // Priority #0: Koustav Strict Mode (total phone lock — voice calls ONLY)
            if (enforceKoustavStrictIfNeeded(pkg)) return

            val settings = cachedSettings
            if (!settings.masterProtectionEnabled) return

            val isGuardedFeedApp = cachedApps[pkg]?.feedGuardEnabled == true ||
                cachedRules.apps.any { it.packageName == pkg }
            if (isGuardedFeedApp &&
                (settings.feedGuardEnabled || (pkg == RuntimeEngineState.INSTAGRAM_PACKAGE && settings.allowInstagramChatDuringLock))
            ) {
                evaluateFeedGuard(pkg, root)
            }
        } finally {
            @Suppress("DEPRECATION")
            runCatching { root.recycle() }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        try {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isBlank() || pkg == packageName) {
                RuntimeEngineState.updateOnShortVideoFeed(false)
                return
            }

            // Priority #0: Koustav Strict Mode overrides EVERY setting (even masterProtection or chat allowances)
            if (enforceKoustavStrictIfNeeded(pkg)) {
                RuntimeEngineState.updateOnShortVideoFeed(false)
                return
            }

            val settings = cachedSettings
            if (!settings.masterProtectionEnabled) {
                RuntimeEngineState.updateOnShortVideoFeed(false)
                return
            }

            // Track foreground changes
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != lastForegroundPkg) {
                lastForegroundPkg = pkg
                RuntimeEngineState.updateForeground(pkg)
                consecutiveHits = 0
                lastHitSurface = ""
                handleForegroundChange(pkg, settings)
            }

            // Immediate 1-tap interception when user taps/selects a locked tab/button (e.g. Shorts in YouTube, Reels in Instagram)
            if ((event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED ||
                    event.eventType == AccessibilityEvent.TYPE_VIEW_SELECTED) &&
                (settings.feedGuardEnabled || (pkg == RuntimeEngineState.INSTAGRAM_PACKAGE && settings.allowInstagramChatDuringLock))
            ) {
                evaluateClickedPartTap(pkg, event)
            }

            // To-Do reminder while scrolling or using distracting apps
            if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && settings.todoScrollReminderEnabled) {
                maybeTriggerTodoScrollReminder(pkg, settings)
            }

            // Scroll Limit: ONLY scrolling counts; paused while on an active Feed Guard Break
            if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
                settings.scrollBudgetEnabled &&
                activeFeedBreakNow() == null
            ) {
                val appRule = cachedApps[pkg]
                if (appRule != null && appRule.scrollLimitEnabled) {
                    val limitMin = appRule.scrollBudgetMinutes.takeIf { it > 0 } ?: settings.scrollBudgetMinutes
                    val breakRemaining = RuntimeEngineState.recordScrollEvent(
                        packageName = pkg,
                        limitMinutes = limitMin,
                        breakSeconds = settings.scrollBreakSeconds,
                        resetSeconds = settings.scrollResetSeconds
                    )
                    if (breakRemaining > 0) {
                        triggerActionDebounce {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            overlayController.showBlockScreen(
                                mode = BlockScreenMode.SCROLL_BUDGET,
                                packageName = pkg,
                                surface = "scroll_limit",
                                headline = "Scroll Limit break for ${appRule.displayName}.",
                                subtitle = "Other apps stay usable. Leaving and returning won't skip this ${breakRemaining}s rest.",
                                countdownSeconds = breakRemaining
                            )
                        }
                        return
                    }
                }
            }

            // Debounce window content evaluations to 180 ms for snappy Shorts/Reels blocking
            val now = System.currentTimeMillis()
            if (now - lastEvalMs < 180L) return
            lastEvalMs = now

            val root = rootInActiveWindow ?: return
            try {
                // 1. Tamper Guard (highest priority when active)
                if (settings.tamperGuardEnabled && isTamperPackage(pkg)) {
                    scope.launch { checkAndEnforceTamperGuard(pkg, root) }
                }

                // 2. Clean Net & Website Blocker (browser URL bar inspection across 6+ browsers)
                if ((settings.cleanNetEnabled || settings.websiteBlockerEnabled) && pkg in BROWSER_PACKAGES) {
                    checkBrowserFilters(pkg, root, settings)
                }

                // 3. Feed Guard / Part Lock (strictly locks ONLY selected parts; keeps Chats & normal videos open)
                if (settings.feedGuardEnabled || (pkg == RuntimeEngineState.INSTAGRAM_PACKAGE && settings.allowInstagramChatDuringLock)) {
                    evaluateFeedGuard(pkg, root)
                } else {
                    RuntimeEngineState.updateOnShortVideoFeed(false)
                }
            } finally {
                @Suppress("DEPRECATION")
                runCatching { root.recycle() }
            }
        } catch (_: Throwable) {
            // Never crash accessibility service on malformed OEM view trees
        }
    }

    private fun handleForegroundChange(pkg: String, settings: UserSettings) {
        // Priority #0: Koustav Strict Mode (ONLY voice calls & launcher allowed — NO messages/WhatsApp/Instagram/apps!)
        if (enforceKoustavStrictIfNeeded(pkg)) {
            RuntimeEngineState.updateOnShortVideoFeed(false)
            return
        }

        if (pkg in RuntimeEngineState.EMERGENCY_AND_CALL_PACKAGES || isLauncherPackage(pkg)) {
            RuntimeEngineState.updateOnShortVideoFeed(false)
            return
        }

        // Periodic To-Do reminder while actively using the phone
        if (settings.todoScrollReminderEnabled) {
            maybeTriggerTodoScrollReminder(pkg, settings)
        }

        // Enforce non-skippable per-app Scroll Limit break if user left & came back before 30s elapsed
        if (settings.scrollBudgetEnabled && activeFeedBreakNow() == null) {
            val remainingBreak = RuntimeEngineState.getRemainingScrollBreakSeconds(pkg)
            if (remainingBreak > 0) {
                val appName = cachedApps[pkg]?.displayName ?: pkg
                triggerActionDebounce {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    overlayController.showBlockScreen(
                        mode = BlockScreenMode.SCROLL_BUDGET,
                        packageName = pkg,
                        surface = "scroll_limit",
                        headline = "Scroll Limit break for $appName.",
                        subtitle = "Leaving and returning can't skip the rest. Other apps remain usable.",
                        countdownSeconds = remainingBreak
                    )
                }
                return
            }
        }

        // Emergency & Chat allowances during Lock My Phone / Commit / Monk Mode / Lockdown:
        // WhatsApp stays open for emergency & chatting; Instagram stays open for chatting ONLY (Reels strictly locked!).
        val allowedForChatDuringLock = isAllowedChatDuringLock(pkg, settings)

        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val activeLocks = repository.getActiveLockSessions(now)
                val activeRoutines = repository.getActiveRoutinesNow()

                // 0. Koustav Strict Mode DB backup check (ONLY voice calls allowed; overrides chat allowances!)
                val koustavStrict = activeLocks.firstOrNull { it.type == "KOUSTAV_STRICT" }
                if (koustavStrict != null && pkg !in RuntimeEngineState.VOICE_CALL_ONLY_PACKAGES) {
                    val minsLeft = ((koustavStrict.endAtMs - now) / 60_000L).coerceAtLeast(1)
                    bounceAndShow(
                        pkg = pkg,
                        surface = "koustav_strict",
                        rule = "koustav_strict_voice_only",
                        mode = BlockScreenMode.KOUSTAV_STRICT,
                        headline = "Koustav Strict Mode is active.",
                        subtitle = "$minsLeft min left. Only voice calls are allowed — messages and all other apps stay locked.",
                        strict = true,
                        lockSessionId = koustavStrict.id
                    )
                    return@launch
                }

                // 1. Lockdown (phone-wide except calls/dialer/emergency, KouFocus, and allowed WhatsApp/Instagram chats)
                val lockdown = activeLocks.firstOrNull { it.type == "LOCKDOWN" }
                if (lockdown != null && !allowedForChatDuringLock) {
                    val minsLeft = ((lockdown.endAtMs - now) / 60_000L).coerceAtLeast(1)
                    bounceAndShow(
                        pkg = pkg,
                        surface = "lockdown",
                        rule = "lockdown_active",
                        mode = BlockScreenMode.LOCKDOWN,
                        headline = "Lockdown is holding the door closed.",
                        subtitle = "$minsLeft min remaining. Phone calls${chatAllowanceNote(settings)} stay open.",
                        lockSessionId = lockdown.id
                    )
                    return@launch
                }

                // 2. Lock My Phone (temporary session, regular schedule, or active schedule with applyPhoneLock)
                val lockPhone = activeLocks.firstOrNull { it.type == "LOCK_PHONE" || it.type == "SEALED_HOUR" }
                val scheduledPhoneLock = activeRoutines.any { it.applyPhoneLock } || isSealedRegularActive(settings)
                if ((lockPhone != null || scheduledPhoneLock) && !allowedForChatDuringLock) {
                    val msg = if (lockPhone != null) {
                        val minsLeft = ((lockPhone.endAtMs - now) / 60_000L).coerceAtLeast(1)
                        "$minsLeft min remaining in Lock My Phone."
                    } else {
                        "Your scheduled Lock My Phone window is active."
                    }
                    bounceAndShow(
                        pkg = pkg,
                        surface = "lock_phone",
                        rule = "lock_phone_active",
                        mode = BlockScreenMode.SEALED_HOUR,
                        headline = "Your phone is locked for focus.",
                        subtitle = "$msg Phone calls${chatAllowanceNote(settings)} still work."
                    )
                    return@launch
                }

                // 3. Monk Mode (Bare Mode — manual toggle, timed session, or routine)
                val bareRoutine = activeRoutines.any { it.applyBareMode }
                val bareSession = activeLocks.firstOrNull { it.type == "BARE_MODE" }
                if ((settings.bareModeEnabled || bareRoutine || bareSession != null) && !allowedForChatDuringLock) {
                    val allowed = cachedApps[pkg]?.bareModeAllowed == true
                    if (!allowed) {
                        bounceAndShow(
                            pkg = pkg,
                            surface = "monk_mode",
                            rule = "monk_mode_allowlist",
                            mode = BlockScreenMode.BARE_MODE,
                            headline = "Monk Mode keeps only essentials open.",
                            subtitle = "Phone calls${chatAllowanceNote(settings)}, Contacts, Maps, Clock & Notes stay reachable."
                        )
                        return@launch
                    }
                }

                // 4. Study Mode App Block
                val deep = settings.activeDeepSession
                if (deep != null && deep.isRunning && !deep.isPaused && deep.blockApps && !allowedForChatDuringLock) {
                    val allowed = cachedApps[pkg]?.deepSessionAllowed == true
                    if (!allowed) {
                        bounceAndShow(
                            pkg = pkg,
                            surface = "study_mode",
                            rule = "study_mode_block",
                            mode = BlockScreenMode.SHUTTER,
                            headline = "Study Mode: ${deep.subjectName}",
                            subtitle = "${(deep.remainingSeconds / 60).coerceAtLeast(1)} min remaining. Back to what you meant to do."
                        )
                        return@launch
                    }
                }

                // 5. App Block (Shutters)
                val app = cachedApps[pkg]
                val shutterSession = activeLocks.firstOrNull {
                    it.type == "SHUTTER" && it.targetPackagesCsv.split(",").contains(pkg)
                }
                val appShutterActive = app != null && app.shutterBlocked && app.shutterUntilMs > now
                if (shutterSession != null || appShutterActive) {
                    val endMs = shutterSession?.endAtMs ?: app?.shutterUntilMs ?: (now + 60_000L)
                    val minsLeft = ((endMs - now) / 60_000L).coerceAtLeast(1)
                    val isStrict = shutterSession?.strict == true || app?.shutterStrict == true
                    bounceAndShow(
                        pkg = pkg,
                        surface = "app_block",
                        rule = if (isStrict) "strict_app_block" else "app_block",
                        mode = BlockScreenMode.SHUTTER,
                        headline = "${app?.displayName ?: pkg} is blocked right now.",
                        subtitle = "$minsLeft min remaining until this app reopens.",
                        strict = isStrict,
                        lockSessionId = shutterSession?.id ?: 0L
                    )
                    return@launch
                }

                // 6. App Limits (100% reached until new day)
                if (app != null && app.dailyCapMinutes > 0 && app.dailyCapBehavior == "BLOCK") {
                    val dateKey = repository.currentDateKey(settings.newDayHour)
                    val usage = repository.db.usageDailyDao().getOnce(dateKey, pkg)
                    if (usage != null && (usage.capReached100 || usage.totalMinutes >= app.dailyCapMinutes)) {
                        bounceAndShow(
                            pkg = pkg,
                            surface = "app_limit",
                            rule = "app_limit_100",
                            mode = BlockScreenMode.DAILY_CAP,
                            headline = "You've reached today's ${app.dailyCapMinutes}-minute limit.",
                            subtitle = "${app.displayName} rests until your new day begins.",
                            strict = !app.dailyCapAllowEmergencyBreak
                        )
                        return@launch
                    }
                }

                // 6b. Daily Screen Time Guard (keep total daily phone screen time low)
                val todayKey = repository.currentDateKey(settings.newDayHour)
                if (settings.dailyScreenTimeCapEnabled &&
                    settings.dailyScreenTimeLockOverCap &&
                    RuntimeEngineState.isDailyScreenCapReached(todayKey) &&
                    pkg !in RuntimeEngineState.ESSENTIAL_WHEN_SCREEN_CAPPED &&
                    !allowedForChatDuringLock
                ) {
                    val capH = settings.dailyScreenTimeCapMinutes / 60
                    val capM = settings.dailyScreenTimeCapMinutes % 60
                    val capLabel = if (capM == 0) "${capH}h" else "${capH}h ${capM}m"
                    bounceAndShow(
                        pkg = pkg,
                        surface = "screen_time_cap",
                        rule = "daily_screen_time_cap",
                        mode = BlockScreenMode.DAILY_CAP,
                        headline = "Daily screen time cap reached ($capLabel).",
                        subtitle = "Keeping your screen time low. Calls, WhatsApp, Clock & Notes stay open until tomorrow.",
                        strict = false
                    )
                    return@launch
                }

                // 7. 5 Second Pause (skipped while user has an active Feed Guard Pause session)
                if (settings.breathGateEnabled && app?.breathGateEnabled == true &&
                    activeFeedBreakNow() == null &&
                    !RuntimeEngineState.isBreathGateCleared(pkg)
                ) {
                    val (escalatedSec, opensToday) = repository.recordPauseOpenAndGetSeconds(
                        pkg = pkg,
                        baseSeconds = settings.breathGateSeconds
                    )
                    triggerActionDebounce {
                        overlayController.showBlockScreen(
                            mode = BlockScreenMode.BREATH_GATE,
                            packageName = pkg,
                            surface = "five_second_pause",
                            headline = settings.pauseReminderSentence,
                            subtitle = if (opensToday > 1) {
                                "${app.displayName} · Open #$opensToday today (pause escalated to ${escalatedSec}s)"
                            } else {
                                "Take a slow ${escalatedSec}s breath before opening ${app.displayName}."
                            },
                            countdownSeconds = escalatedSec
                        )
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Immediately intercepts a tap/selection on a locked navigation tab/button (e.g. YouTube Shorts tab
     * or Instagram Reels tab). Inspects event, source, parent, and children (depth <= 2) because modern
     * Android bottom navigation bars place labels on child TextViews inside container FrameLayouts.
     */
    private fun evaluateClickedPartTap(pkg: String, event: AccessibilityEvent) {
        val rule = cachedRules.apps.firstOrNull { it.packageName == pkg }
        val appConfig = cachedApps[pkg] ?: if (rule != null) {
            ProtectedApp(
                packageName = pkg,
                displayName = rule.displayName.ifBlank { pkg },
                surfacesCsv = rule.parts.filter { it.defaultEnabled }.joinToString(", ") { it.id },
                feedGuardEnabled = true,
                strictPartLock = false,
                keepAppOpenForChat = true
            )
        } else return

        if (!appConfig.feedGuardEnabled) return
        val enabledParts = com.example.data.rules.AppPartCatalog.parsePartsCsv(appConfig.surfacesCsv)
        if (enabledParts.isEmpty()) return

        val candidates = mutableListOf<String>()
        event.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() && it.length <= 48 }?.let { candidates.add(it) }
        event.text?.forEach { t ->
            t?.toString()?.trim()?.takeIf { it.isNotBlank() && it.length <= 48 }?.let { candidates.add(it) }
        }

        val source = event.source
        if (source != null) {
            try {
                collectNodeLabels(source, candidates, maxDepth = 2)
                val parent = source.parent
                if (parent != null) {
                    try {
                        parent.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() && it.length <= 48 }?.let { candidates.add(it) }
                        parent.text?.toString()?.trim()?.takeIf { it.isNotBlank() && it.length <= 48 }?.let { candidates.add(it) }
                    } finally {
                        @Suppress("DEPRECATION") runCatching { parent.recycle() }
                    }
                }
            } finally {
                @Suppress("DEPRECATION") runCatching { source.recycle() }
            }
        }
        if (candidates.isEmpty()) return

        for (partName in enabledParts) {
            val partRule = rule?.parts?.firstOrNull {
                it.id.equals(partName, ignoreCase = true) || it.label.equals(partName, ignoreCase = true)
            }
            val clickTargets = buildList {
                add(partName)
                add("$partName tab")
                partRule?.matchAny?.filter { it.type == "click_desc" || it.type == "selected_tab_desc" }
                    ?.forEach { add(it.value) }
            }
            val hit = candidates.firstOrNull { cand ->
                clickTargets.any { target ->
                    cand.equals(target, ignoreCase = true) ||
                        (target.length >= 5 && cand.startsWith("$target,", ignoreCase = true))
                }
            }
            if (hit != null) {
                val liveBreak = activeFeedBreakNow()
                if (liveBreak != null) {
                    val effectiveUsed = if (cachedSettings.breakCountingMode == BreakCountingMode.WALL_CLOCK) {
                        ((System.currentTimeMillis() - liveBreak.startAt) / 1000L).toInt()
                            .coerceIn(liveBreak.usedSeconds, liveBreak.grantedSeconds)
                    } else {
                        liveBreak.usedSeconds
                    }
                    RuntimeEngineState.updateOnShortVideoFeed(true, pkg)
                    overlayController.showOrUpdateLoanPill(
                        grantedSeconds = liveBreak.grantedSeconds,
                        usedSeconds = effectiveUsed,
                        isOnFeed = true,
                        packageName = pkg
                    )
                    return
                }
                enforcePartBlock(
                    pkg = pkg,
                    appConfig = appConfig,
                    matchedPart = partName,
                    matchedSignal = "click:$hit"
                )
                return
            }
        }
    }

    private fun collectNodeLabels(node: AccessibilityNodeInfo?, out: MutableList<String>, maxDepth: Int) {
        if (node == null || maxDepth < 0) return
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotBlank() && it.length <= 48 }?.let { out.add(it) }
        node.text?.toString()?.trim()?.takeIf { it.isNotBlank() && it.length <= 48 }?.let { out.add(it) }
        if (maxDepth == 0) return
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectNodeLabels(child, out, maxDepth - 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
        }
    }

    private fun evaluateFeedGuard(pkg: String, root: AccessibilityNodeInfo) {
        val rule: AppDetectionRule? = cachedRules.apps.firstOrNull { it.packageName == pkg }
        val appConfig = cachedApps[pkg]
        val feedGuardOnForApp = appConfig?.feedGuardEnabled == true || (appConfig == null && rule != null)
        if (!feedGuardOnForApp) {
            RuntimeEngineState.updateOnShortVideoFeed(false)
            consecutiveHits = 0
            return
        }

        // CHAT-SAFE GUARD: Never interrupt chats, DMs, or active message composers in chat apps!
        // Never apply message-composer shortcut to YouTube (so comment/search boxes can't bypass Shorts blocking).
        if (appConfig?.keepAppOpenForChat != false && isOnChatSafeScreen(pkg, rule, root)) {
            consecutiveHits = 0
            lastHitSurface = ""
            RuntimeEngineState.updateOnShortVideoFeed(false)
            return
        }

        val enabledParts = if (appConfig != null && appConfig.surfacesCsv.isNotBlank()) {
            com.example.data.rules.AppPartCatalog.parsePartsCsv(appConfig.surfacesCsv)
        } else if (rule != null && rule.parts.isNotEmpty()) {
            rule.parts.filter { it.defaultEnabled }.map { it.id }
        } else if (rule != null && rule.surface.isNotBlank()) {
            listOf(rule.surface)
        } else {
            emptyList()
        }

        if (enabledParts.isEmpty()) {
            RuntimeEngineState.updateOnShortVideoFeed(false)
            consecutiveHits = 0
            return
        }

        val match = matchEnabledPartsAgainstTree(pkg, enabledParts, rule, root)
        if (match == null) {
            consecutiveHits = 0
            lastHitSurface = ""
            RuntimeEngineState.updateOnShortVideoFeed(false)
            return
        }

        val (matchedPart, matchedSignal) = match

        // If user is currently on an active Feed Guard Pause (5m/10m/Custom), let them watch freely!
        val liveBreak = activeFeedBreakNow()
        if (liveBreak != null) {
            val effectiveUsed = if (cachedSettings.breakCountingMode == BreakCountingMode.WALL_CLOCK) {
                ((System.currentTimeMillis() - liveBreak.startAt) / 1000L).toInt()
                    .coerceIn(liveBreak.usedSeconds, liveBreak.grantedSeconds)
            } else {
                liveBreak.usedSeconds
            }
            RuntimeEngineState.updateOnShortVideoFeed(true, pkg)
            overlayController.showOrUpdateLoanPill(
                grantedSeconds = liveBreak.grantedSeconds,
                usedSeconds = effectiveUsed,
                isOnFeed = true,
                packageName = pkg
            )
            consecutiveHits = 0
            lastHitSurface = ""
            return
        }

        val hitKey = "$pkg:$matchedPart"
        val isGenericFallback = matchedSignal.startsWith("fallback:")

        // Deterministic signals (view_id, selected_tab_desc, desc_contains, youtube_shorts_overlay)
        // block IMMEDIATELY on hit #1 so videos never play unblocked!
        // Only the generic fullscreen_vertical_pager fallback waits for 2 consecutive checks.
        if (isGenericFallback) {
            if (lastHitSurface == hitKey) {
                consecutiveHits++
            } else {
                lastHitSurface = hitKey
                consecutiveHits = 1
            }
            if (consecutiveHits < 2) return
        } else {
            lastHitSurface = hitKey
            consecutiveHits = 2
        }

        val effectiveConfig = appConfig ?: ProtectedApp(
            packageName = pkg,
            displayName = rule?.displayName?.ifBlank { pkg } ?: pkg,
            surfacesCsv = enabledParts.joinToString(", "),
            feedGuardEnabled = true,
            strictPartLock = false,
            keepAppOpenForChat = true
        )
        enforcePartBlock(
            pkg = pkg,
            appConfig = effectiveConfig,
            matchedPart = matchedPart,
            matchedSignal = matchedSignal
        )
    }

    private fun enforcePartBlock(
        pkg: String,
        appConfig: ProtectedApp,
        matchedPart: String,
        matchedSignal: String
    ) {
        scope.launch {
            try {
                // ALWAYS honour any explicitly started Feed Guard Pause / Break (5m/10m/Custom)
                val activeBreak = repository.getValidActiveBreakOnce()
                if (activeBreak != null && activeBreak.usedSeconds < activeBreak.grantedSeconds) {
                    val effectiveUsed = if (cachedSettings.breakCountingMode == BreakCountingMode.WALL_CLOCK) {
                        ((System.currentTimeMillis() - activeBreak.startAt) / 1000L).toInt()
                            .coerceIn(activeBreak.usedSeconds, activeBreak.grantedSeconds)
                    } else {
                        activeBreak.usedSeconds
                    }
                    RuntimeEngineState.updateOnShortVideoFeed(true, pkg)
                    overlayController.showOrUpdateLoanPill(
                        grantedSeconds = activeBreak.grantedSeconds,
                        usedSeconds = effectiveUsed,
                        isOnFeed = true,
                        packageName = pkg
                    )
                    return@launch
                }

                RuntimeEngineState.updateOnShortVideoFeed(false)
                consecutiveHits = 0

                // When keepAppOpenForChat is ON, exit ONLY the locked part (e.g. Shorts/Reels)
                // without kicking the user out of normal YouTube videos or Instagram chats!
                val escalateHome = !appConfig.keepAppOpenForChat &&
                    RuntimeEngineState.recordFeedBlockAndCheckEscalation(pkg)
                val actionTaken = if (escalateHome) "BACK+HOME+PART_LOCK" else "EXIT_PART+PART_LOCK_STAY_IN_APP"

                repository.logBlockEvent(
                    packageName = pkg,
                    surface = "${appConfig.displayName} · $matchedPart",
                    ruleMatched = matchedSignal,
                    actionTaken = actionTaken
                )

                val (canTakeBreak, breakNote) = if (appConfig.strictPartLock) {
                    false to "Strict Part Lock is ON for ${appConfig.displayName} $matchedPart."
                } else {
                    repository.canTakeBreak(requestedMinutes = 5)
                }
                val todayCount = repository.db.blockEventDao()
                    .getCountForDateOnce(repository.currentDateKey(cachedSettings.newDayHour))

                triggerActionDebounce {
                    // For YouTube Shorts or Instagram Reels, try tapping the safe "Home" tab first
                    // so the app exits Shorts/Reels immediately while keeping normal YouTube / Instagram open!
                    val exitedViaHomeTab = if (appConfig.keepAppOpenForChat &&
                        (pkg == YOUTUBE_PACKAGE || pkg == RuntimeEngineState.INSTAGRAM_PACKAGE)
                    ) {
                        val root = rootInActiveWindow
                        val clicked = if (root != null) {
                            try {
                                tryClickBottomTab(root, "Home")
                            } finally {
                                @Suppress("DEPRECATION") runCatching { root.recycle() }
                            }
                        } else false
                        clicked
                    } else false

                    if (!exitedViaHomeTab) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }
                    if (escalateHome) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    }
                    overlayController.showBlockScreen(
                        mode = BlockScreenMode.FEED_GUARD,
                        packageName = pkg,
                        surface = "$matchedPart mode",
                        headline = "${appConfig.displayName} · $matchedPart is locked.",
                        subtitle = if (appConfig.keepAppOpenForChat) {
                            "Only $matchedPart mode is locked — your chats and the rest of ${appConfig.displayName} stay open."
                        } else {
                            "The feed stops, not the app."
                        },
                        todayBlockCount = todayCount,
                        canBorrowLoan = canTakeBreak,
                        borrowDisabledReason = breakNote,
                        strict = appConfig.strictPartLock
                    )
                }
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Clicks a safe tab (e.g. "Home") in YouTube/Instagram bottom nav to leave Shorts/Reels
     * cleanly without closing the whole app.
     */
    private fun tryClickBottomTab(node: AccessibilityNodeInfo?, targetLabel: String, depth: Int = 0): Boolean {
        if (node == null || depth > 14) return false
        val desc = node.contentDescription?.toString().orEmpty().trim()
        val text = node.text?.toString().orEmpty().trim()
        val matchesLabel = desc.equals(targetLabel, ignoreCase = true) || text.equals(targetLabel, ignoreCase = true)
        if (matchesLabel && !node.isSelected && node.isVisibleToUser) {
            if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            var parent = node.parent
            var hops = 0
            while (parent != null && hops < 3) {
                val ok = parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                val nextParent = if (ok) null else parent.parent
                @Suppress("DEPRECATION") runCatching { parent.recycle() }
                if (ok) return true
                parent = nextParent
                hops++
            }
            if (parent != null) {
                @Suppress("DEPRECATION") runCatching { parent.recycle() }
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val clicked = tryClickBottomTab(child, targetLabel, depth + 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
            if (clicked) return true
        }
        return false
    }

    /**
     * Protects active DMs / Chats / Inbox screens so KouFocus NEVER falsely blocks while chatting.
     * Skipped for YouTube so comment/search fields can never suppress Shorts blocking.
     */
    private fun isOnChatSafeScreen(pkg: String, rule: AppDetectionRule?, root: AccessibilityNodeInfo): Boolean {
        if (pkg == YOUTUBE_PACKAGE) return false
        if (rule != null) {
            for (signal in rule.chatSafe) {
                if (matchesSingleSignal(signal, root) != null) return true
            }
        }
        if (pkg in CHAT_CAPABLE_PACKAGES) {
            return hasVisibleMessageComposer(root, depth = 0)
        }
        return false
    }

    private fun hasVisibleMessageComposer(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 10) return false
        val cls = node.className?.toString().orEmpty()
        if (cls.contains("EditText", ignoreCase = true) && node.isVisibleToUser) {
            val id = node.viewIdResourceName.orEmpty().lowercase()
            val hint = node.hintText?.toString().orEmpty().lowercase()
            val desc = node.contentDescription?.toString().orEmpty().lowercase()
            val combined = "$id $hint $desc"
            if (combined.contains("message") || combined.contains("chat") || combined.contains("composer") || combined.contains("direct")) {
                return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = hasVisibleMessageComposer(child, depth + 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
            if (found) return true
        }
        return false
    }

    private fun matchEnabledPartsAgainstTree(
        pkg: String,
        enabledParts: List<String>,
        rule: AppDetectionRule?,
        root: AccessibilityNodeInfo
    ): Pair<String, String>? {
        // Dedicated resilient YouTube Shorts structural detector (catches YouTube v18-v21+ Litho/Elements)
        if (pkg == YOUTUBE_PACKAGE && enabledParts.any { it.equals("Shorts", ignoreCase = true) }) {
            detectYouTubeShortsStructural(root)?.let { sig ->
                return "Shorts" to sig
            }
        }
        // Dedicated resilient Instagram Reels structural detector (never blocks Chats or Stories)
        if (pkg == RuntimeEngineState.INSTAGRAM_PACKAGE && enabledParts.any { it.equals("Reels", ignoreCase = true) }) {
            detectInstagramReelsStructural(root)?.let { sig ->
                return "Reels" to sig
            }
        }

        for (partName in enabledParts) {
            // 1. Check structured part rules from detection_rules.json
            val partRule = rule?.parts?.firstOrNull {
                it.id.equals(partName, ignoreCase = true) || it.label.equals(partName, ignoreCase = true)
            }
            if (partRule != null) {
                for (signal in partRule.matchAny) {
                    val hit = matchesSingleSignal(signal, root)
                    if (hit != null) return partRule.label to hit
                }
                val fb = partRule.fallback
                if (fb != null && fb.type == "fullscreen_vertical_pager") {
                    val screenHeight = getScreenHeightPx()
                    if (screenHeight > 0 && hasLargeVerticalPager(root, screenHeight, fb.minHeightRatio, depth = 0)) {
                        return partRule.label to "fallback:fullscreen_vertical_pager"
                    }
                }
            } else {
                // 2. Dynamic part matcher for ANY installed app & ANY user-defined part/tab name!
                if (hasSelectedTabWithDesc(root, partName, depth = 0)) {
                    return partName to "custom_selected_tab:$partName"
                }
                if (hasMatchingPartViewId(root, partName.lowercase().replace(" ", "_"), depth = 0)) {
                    return partName to "custom_view_id:$partName"
                }
            }
        }

        // Legacy flat rules fallback (for older custom user JSON overrides)
        if (rule != null && rule.parts.isEmpty() && rule.matchAny.isNotEmpty()) {
            for (signal in rule.matchAny) {
                val hit = matchesSingleSignal(signal, root)
                if (hit != null) return rule.surface.ifBlank { "Feed" } to hit
            }
        }
        return null
    }

    /**
     * Resilient YouTube Shorts detector that handles both classic resource IDs and
     * modern YouTube Litho/Elements screens where resource IDs are stripped or renamed.
     * Carefully avoids matching normal YouTube Home or standard landscape/portrait videos.
     */
    private fun detectYouTubeShortsStructural(root: AccessibilityNodeInfo): String? {
        val screenWidth = getScreenWidthPx()
        val screenHeight = getScreenHeightPx()
        var rightEdgeActionCount = 0
        var matchedId: String? = null
        var visited = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 16 || visited > 220 || matchedId != null) return
            visited++

            if (node.isVisibleToUser) {
                val id = node.viewIdResourceName.orEmpty().lowercase()
                if (id.isNotBlank() && YOUTUBE_SHORTS_ID_TOKENS.any { id.contains(it) }) {
                    matchedId = "youtube_shorts_id:$id"
                    return
                }

                val desc = node.contentDescription?.toString().orEmpty()
                if (desc.isNotBlank()) {
                    if (desc.contains("Remix this Short", ignoreCase = true) ||
                        desc.contains("Use this sound", ignoreCase = true) ||
                        desc.contains("Shorts player", ignoreCase = true)
                    ) {
                        matchedId = "youtube_shorts_desc:$desc"
                        return
                    }

                    // Check for the unmistakable vertical Shorts action stack pinned to the right edge
                    if (screenWidth > 0 && screenHeight > 0 &&
                        (desc.contains("Dislike this video", ignoreCase = true) ||
                            desc.contains("Like this video", ignoreCase = true) ||
                            desc.contains("View comments", ignoreCase = true) ||
                            desc.equals("Share", ignoreCase = true) ||
                            desc.equals("Remix", ignoreCase = true))
                    ) {
                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        if (rect.left > screenWidth * 0.68f && rect.top > screenHeight * 0.28f && rect.bottom < screenHeight * 0.94f) {
                            rightEdgeActionCount++
                            if (rightEdgeActionCount >= 3) {
                                matchedId = "youtube_shorts_right_action_stack"
                                return
                            }
                        }
                    }
                }
            }

            for (i in 0 until node.childCount) {
                if (matchedId != null || visited > 220) break
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
                @Suppress("DEPRECATION") runCatching { child.recycle() }
            }
        }

        walk(root, 0)
        return matchedId
    }

    /**
     * Resilient Instagram Reels detector catching classic & obfuscated Reels screens while
     * explicitly ignoring Instagram Stories (`reel_viewer_root`) and Direct Messages.
     */
    private fun detectInstagramReelsStructural(root: AccessibilityNodeInfo): String? {
        val screenWidth = getScreenWidthPx()
        val screenHeight = getScreenHeightPx()
        var rightEdgeUfiCount = 0
        var hasStoryViewer = false
        var matchedId: String? = null
        var visited = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 16 || visited > 220 || matchedId != null) return
            visited++

            if (node.isVisibleToUser) {
                val id = node.viewIdResourceName.orEmpty().lowercase()
                if (id.contains("reel_viewer_root") || id.contains("reel_viewer_container")) {
                    hasStoryViewer = true
                }
                if (id.isNotBlank() && INSTAGRAM_REELS_ID_TOKENS.any { id.contains(it) }) {
                    matchedId = "instagram_reels_id:$id"
                    return
                }

                val desc = node.contentDescription?.toString().orEmpty()
                if (desc.isNotBlank()) {
                    if (desc.contains("Reel by ", ignoreCase = true) ||
                        desc.contains("Remix this Reel", ignoreCase = true) ||
                        desc.contains("Reels player", ignoreCase = true)
                    ) {
                        matchedId = "instagram_reels_desc:$desc"
                        return
                    }

                    if (screenWidth > 0 && screenHeight > 0 &&
                        (desc.equals("Like", ignoreCase = true) ||
                            desc.equals("Unlike", ignoreCase = true) ||
                            desc.equals("Comment", ignoreCase = true) ||
                            desc.contains("Comments", ignoreCase = true) ||
                            desc.equals("Share", ignoreCase = true) ||
                            desc.equals("Send", ignoreCase = true) ||
                            desc.equals("More", ignoreCase = true) ||
                            desc.contains("Audio", ignoreCase = true))
                    ) {
                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        if (rect.left > screenWidth * 0.70f &&
                            rect.top > screenHeight * 0.28f &&
                            rect.bottom < screenHeight * 0.94f
                        ) {
                            rightEdgeUfiCount++
                        }
                    }
                }
            }

            for (i in 0 until node.childCount) {
                if (matchedId != null || visited > 220) break
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
                @Suppress("DEPRECATION") runCatching { child.recycle() }
            }
        }

        walk(root, 0)
        if (matchedId != null) return matchedId
        if (!hasStoryViewer && rightEdgeUfiCount >= 3) {
            return "instagram_reels_right_ufi_stack"
        }
        return null
    }

    private fun matchesSingleSignal(
        signal: com.example.data.rules.SignalMatcher,
        root: AccessibilityNodeInfo
    ): String? {
        return when (signal.type) {
            "view_id" -> {
                val found = runCatching { root.findAccessibilityNodeInfosByViewId(signal.value) }.getOrNull()
                val hasVisible = found?.any { node ->
                    val vis = node.isVisibleToUser
                    @Suppress("DEPRECATION") runCatching { node.recycle() }
                    vis
                } == true
                if (hasVisible) "view_id:${signal.value}" else null
            }
            "selected_tab_desc" -> {
                if (hasSelectedTabWithDesc(root, signal.value, depth = 0)) {
                    "selected_tab_desc:${signal.value}"
                } else null
            }
            "desc_contains" -> {
                if (hasVisibleDescContaining(root, signal.value, depth = 0)) {
                    "desc_contains:${signal.value}"
                } else null
            }
            "text_contains" -> {
                val found = runCatching { root.findAccessibilityNodeInfosByText(signal.value) }.getOrNull()
                val hasVisible = found?.any { node ->
                    val vis = node.isVisibleToUser
                    @Suppress("DEPRECATION") runCatching { node.recycle() }
                    vis
                } == true
                if (hasVisible) "text_contains:${signal.value}" else null
            }
            else -> null
        }
    }

    private fun hasVisibleDescContaining(node: AccessibilityNodeInfo?, needle: String, depth: Int): Boolean {
        if (node == null || depth > 14 || needle.isBlank()) return false
        val desc = node.contentDescription?.toString().orEmpty()
        if (node.isVisibleToUser && desc.contains(needle, ignoreCase = true)) {
            return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val matched = hasVisibleDescContaining(child, needle, depth + 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
            if (matched) return true
        }
        return false
    }

    private fun hasMatchingPartViewId(node: AccessibilityNodeInfo?, normalizedToken: String, depth: Int): Boolean {
        if (node == null || depth > 10 || normalizedToken.length < 4) return false
        val id = node.viewIdResourceName.orEmpty().lowercase()
        if (node.isVisibleToUser && id.contains(normalizedToken) &&
            (id.contains("container") || id.contains("viewer") || id.contains("pager") || id.contains("feed") || id.contains("recycler"))
        ) {
            return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val matched = hasMatchingPartViewId(child, normalizedToken, depth + 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
            if (matched) return true
        }
        return false
    }

    /**
     * Checks both direct selected nodes AND selected parent containers whose child TextView/ImageView
     * carries the tab label (critical for YouTube "Shorts" and Instagram "Reels" bottom tabs).
     */
    private fun hasSelectedTabWithDesc(node: AccessibilityNodeInfo?, targetDesc: String, depth: Int): Boolean {
        if (node == null || depth > 15) return false
        val desc = node.contentDescription?.toString().orEmpty().trim()
        val text = node.text?.toString().orEmpty().trim()
        if (node.isSelected) {
            if (desc.equals(targetDesc, ignoreCase = true) ||
                text.equals(targetDesc, ignoreCase = true) ||
                desc.startsWith("$targetDesc,", ignoreCase = true)
            ) {
                return true
            }
            if (hasDescendantWithLabel(node, targetDesc, maxDepth = 2)) {
                return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val matched = hasSelectedTabWithDesc(child, targetDesc, depth + 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
            if (matched) return true
        }
        return false
    }

    private fun hasDescendantWithLabel(node: AccessibilityNodeInfo, targetDesc: String, maxDepth: Int): Boolean {
        if (maxDepth <= 0) return false
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val desc = child.contentDescription?.toString().orEmpty().trim()
            val text = child.text?.toString().orEmpty().trim()
            val hit = desc.equals(targetDesc, ignoreCase = true) ||
                text.equals(targetDesc, ignoreCase = true) ||
                hasDescendantWithLabel(child, targetDesc, maxDepth - 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
            if (hit) return true
        }
        return false
    }

    private fun hasLargeVerticalPager(
        node: AccessibilityNodeInfo?,
        screenHeight: Int,
        minHeightRatio: Float,
        depth: Int
    ): Boolean {
        if (node == null || depth > 10) return false
        val cls = node.className?.toString().orEmpty()
        val isPagerLike = cls.contains("ViewPager", ignoreCase = true) ||
            cls.contains("RecyclerView", ignoreCase = true)
        if (isPagerLike && node.isScrollable && node.isVisibleToUser) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val heightRatio = rect.height().toFloat() / screenHeight.toFloat()
            val isPortraitTall = rect.height() > rect.width() * 1.15f
            if (heightRatio >= minHeightRatio && isPortraitTall && node.childCount in 1..3) {
                return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val matched = hasLargeVerticalPager(child, screenHeight, minHeightRatio, depth + 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
            if (matched) return true
        }
        return false
    }

    private suspend fun checkAndEnforceTamperGuard(pkg: String, root: AccessibilityNodeInfo) {
        val now = System.currentTimeMillis()
        val activePledges = repository.getActivePledges(now)
        val activeLocks = repository.getActiveLockSessions(now)
        val tamperRequired = activePledges.isNotEmpty() ||
            activeLocks.any {
                it.type == "KOUSTAV_STRICT" ||
                    it.type == "LOCKDOWN" ||
                    it.type == "LOCK_PHONE" ||
                    it.type == "BARE_MODE" ||
                    (it.type == "SHUTTER" && it.strict)
            } ||
            cachedSettings.bareModeEnabled ||
            cachedSettings.cleanNetEnabled

        if (!tamperRequired) return

        val screenText = collectCompactText(root, maxNodes = 80).lowercase()
        val mentionsApp = screenText.contains("koufocus") ||
            screenText.contains("stillwater") ||
            screenText.contains("feed guard")
        val isDangerousScreen = mentionsApp && (
            screenText.contains("uninstall") ||
                screenText.contains("force stop") ||
                screenText.contains("accessibility") ||
                screenText.contains("device admin") ||
                screenText.contains("deactivate") ||
                screenText.contains("app info") ||
                pkg in UNINSTALLER_PACKAGES
            )

        if (isDangerousScreen) {
            repository.logBlockEvent(
                packageName = pkg,
                surface = "tamper_guard",
                ruleMatched = "tamper_settings_or_uninstall",
                actionTaken = "BACK+HOME"
            )
            triggerActionDebounce {
                performGlobalAction(GLOBAL_ACTION_BACK)
                performGlobalAction(GLOBAL_ACTION_HOME)
                overlayController.showBlockScreen(
                    mode = BlockScreenMode.TAMPER_GUARD,
                    packageName = pkg,
                    surface = "tamper_guard",
                    headline = "Tamper Guard is keeping KouFocus intact.",
                    subtitle = "KouFocus settings and uninstall screens are paused while protection locks are active."
                )
            }
        }
    }

    private fun isAllowedChatDuringLock(pkg: String, settings: UserSettings): Boolean {
        if (pkg in RuntimeEngineState.WHATSAPP_PACKAGES && settings.allowWhatsAppDuringLock) return true
        if (pkg == RuntimeEngineState.INSTAGRAM_PACKAGE && settings.allowInstagramChatDuringLock) return true
        return false
    }

    private fun chatAllowanceNote(settings: UserSettings): String {
        val extras = buildList {
            if (settings.allowWhatsAppDuringLock) add("WhatsApp")
            if (settings.allowInstagramChatDuringLock) add("Instagram chats (no Reels)")
        }
        return if (extras.isEmpty()) "" else ", ${extras.joinToString(" & ")}"
    }

    private fun maybeTriggerTodoScrollReminder(pkg: String, settings: UserSettings) {
        if (pkg in RuntimeEngineState.EMERGENCY_AND_CALL_PACKAGES || isLauncherPackage(pkg)) return
        if (!RuntimeEngineState.shouldTriggerTodoScrollReminder(settings.todoScrollReminderIntervalMin)) return
        scope.launch {
            try {
                val todayTasks = repository.getTodayTasksOnce(settings.newDayHour)
                if (todayTasks.isEmpty()) return@launch
                val completed = todayTasks.count { it.completed }
                val pending = todayTasks.filter { !it.completed }
                if (pending.isNotEmpty()) {
                    overlayController.showTodoScrollReminder(
                        completedCount = completed,
                        pendingCount = pending.size,
                        nextTaskTitle = pending.first().title
                    )
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun checkBrowserFilters(pkg: String, root: AccessibilityNodeInfo, settings: UserSettings) {
        val urlText = findBrowserUrlText(root, depth = 0)?.lowercase() ?: return

        // Clean Net check
        if (settings.cleanNetEnabled) {
            val matchedDomain = if (settings.cleanNetCustomWebsitesEnabled) {
                settings.cleanNetDomains.firstOrNull { it.isNotBlank() && urlText.contains(it.lowercase()) }
            } else null
            val matchedKeyword = if (settings.cleanNetKeywordsEnabled) {
                settings.cleanNetKeywords.firstOrNull { it.isNotBlank() && urlText.contains(it.lowercase()) }
            } else null
            val hit = matchedDomain ?: matchedKeyword
            if (hit != null) {
                scope.launch {
                    repository.logBlockEvent(pkg, "clean_net", "url:$hit", "BACK+CLEAN_NET_SCREEN")
                }
                triggerActionDebounce {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    overlayController.showBlockScreen(
                        mode = BlockScreenMode.CLEAN_NET,
                        packageName = pkg,
                        surface = "clean_net",
                        headline = "Clean Net stopped that page.",
                        subtitle = "Matched \"$hit\" in your Clean Net protection. Take a breath and head somewhere calmer."
                    )
                }
                return
            }
        }

        // Website Blocker check
        if (settings.websiteBlockerEnabled) {
            val hit = settings.websiteBlockerDomains.firstOrNull { it.isNotBlank() && urlText.contains(it.lowercase()) }
            if (hit != null) {
                scope.launch {
                    repository.logBlockEvent(pkg, "website_blocker", "domain:$hit", "BACK+WEBSITE_BLOCK")
                }
                triggerActionDebounce {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    overlayController.showBlockScreen(
                        mode = BlockScreenMode.CLEAN_NET,
                        packageName = pkg,
                        surface = "website_blocker",
                        headline = "Website Blocker paused that site.",
                        subtitle = "\"$hit\" is on your blocked sites list."
                    )
                }
            }
        }
    }

    private fun findBrowserUrlText(node: AccessibilityNodeInfo?, depth: Int): String? {
        if (node == null || depth > 8) return null
        val id = node.viewIdResourceName.orEmpty().lowercase()
        if (id.contains("url_bar") || id.contains("location_bar") || id.contains("address") || id.contains("url_field")) {
            val text = node.text?.toString()
            if (!text.isNullOrBlank()) return text
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val res = findBrowserUrlText(child, depth + 1)
            @Suppress("DEPRECATION") runCatching { child.recycle() }
            if (res != null) return res
        }
        return null
    }

    private fun collectCompactText(root: AccessibilityNodeInfo, maxNodes: Int): String {
        val sb = StringBuilder()
        var visited = 0
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || visited >= maxNodes) return
            visited++
            node.text?.let { sb.append(' ').append(it) }
            node.contentDescription?.let { sb.append(' ').append(it) }
            for (i in 0 until node.childCount) {
                if (visited >= maxNodes) break
                val child = node.getChild(i) ?: continue
                walk(child)
                @Suppress("DEPRECATION") runCatching { child.recycle() }
            }
        }
        walk(root)
        return sb.toString()
    }

    private suspend fun bounceAndShow(
        pkg: String,
        surface: String,
        rule: String,
        mode: BlockScreenMode,
        headline: String,
        subtitle: String,
        strict: Boolean = false,
        lockSessionId: Long = 0L
    ) {
        repository.logBlockEvent(pkg, surface, rule, "HOME+BLOCK_SCREEN")
        triggerActionDebounce {
            performGlobalAction(GLOBAL_ACTION_HOME)
            overlayController.showBlockScreen(
                mode = mode,
                packageName = pkg,
                surface = surface,
                headline = headline,
                subtitle = subtitle,
                strict = strict,
                lockSessionId = lockSessionId
            )
        }
    }

    private fun triggerActionDebounce(block: () -> Unit) {
        val now = System.currentTimeMillis()
        if (now - lastOverlayTriggerMs < 900L) return
        lastOverlayTriggerMs = now
        block()
    }

    private fun isSealedRegularActive(settings: UserSettings): Boolean {
        if (!settings.sealedRegularEnabled) return false
        val now = java.time.LocalDateTime.now()
        val dayBit = 1 shl (now.dayOfWeek.value % 7)
        val min = now.hour * 60 + now.minute
        return repository.isTimeInWindow(
            settings.sealedRegularDaysMask,
            dayBit,
            settings.sealedRegularStartMin,
            settings.sealedRegularEndMin,
            min
        )
    }

    private fun isTamperPackage(pkg: String): Boolean {
        return pkg == "com.android.settings" ||
            pkg in UNINSTALLER_PACKAGES ||
            (pkg.contains("settings") && pkg.startsWith("com."))
    }

    private fun isLauncherPackage(pkg: String): Boolean {
        return pkg.contains("launcher") ||
            pkg.contains("trebuchet") ||
            pkg.contains("nexuslauncher") ||
            pkg == "com.google.android.apps.nexuslauncher"
    }

    private fun getScreenHeightPx(): Int {
        return try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.heightPixels
        } catch (_: Exception) {
            2000
        }
    }

    private fun getScreenWidthPx(): Int {
        return try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels
        } catch (_: Exception) {
            1080
        }
    }

    override fun onInterrupt() {
        RuntimeEngineState.updateOnShortVideoFeed(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        RuntimeEngineState.setAccessibilityConnected(false)
        scope.cancel()
    }

    companion object {
        private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

        private val YOUTUBE_SHORTS_ID_TOKENS = listOf(
            "reel_recycler",
            "reel_watch_fragment",
            "reel_watch_player",
            "reel_watch_root",
            "reel_player_page_container",
            "reel_player_overlay",
            "reel_dyn_",
            "reel_progress_bar",
            "reel_vod_link",
            "shorts_pivot_button",
            "shorts_player"
        )

        private val INSTAGRAM_REELS_ID_TOKENS = listOf(
            "clips_viewer_view_pager",
            "clips_video_container",
            "clips_swipe_refresh_container",
            "clips_viewer_fragment",
            "clips_ufi_component",
            "clips_author_info_component",
            "clips_media_interactivity_container",
            "clips_viewer_video_layout",
            "clips_media_container"
        )

        private val CHAT_CAPABLE_PACKAGES = setOf(
            "com.instagram.android",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.snapchat.android",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill"
        )

        private val UNINSTALLER_PACKAGES = setOf(
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.permissioncontroller"
        )

        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.sec.android.app.sbrowser",
            "org.mozilla.firefox",
            "com.brave.browser",
            "com.microsoft.emmx",
            "com.opera.browser",
            "com.opera.mini.native"
        )
    }
}
