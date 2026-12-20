package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.db.ActiveDeepSessionState
import com.example.ui.theme.StillwaterThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.stillwaterDataStore: DataStore<Preferences> by preferencesDataStore(name = "stillwater_prefs")

enum class BreakCountingMode(val label: String, val description: String) {
    WALL_CLOCK("Wall clock", "Break ticks down every second from start until 0."),
    ONLY_WATCHING("Only while watching", "Break ticks only while a short-video feed is on screen.")
}

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val userName: String = "",
    val biggestProblem: String = "",
    val studyChallenge: String = "",
    val dailyPhoneHours: String = "",
    val themeId: StillwaterThemeId = StillwaterThemeId.SENTINEL,
    val reduceMotion: Boolean = false,
    val masterProtectionEnabled: Boolean = true,
    val feedGuardEnabled: Boolean = true,
    val dailyGoalHours: Int = 3,
    val newDayHour: Int = 4,

    // Daily Break Allowance (Feed Limit)
    val dailyBreakAllowanceMinutes: Int = 30,
    val breakCountingMode: BreakCountingMode = BreakCountingMode.WALL_CLOCK,
    val borrowFromTomorrowEnabled: Boolean = false,
    val breakFrictionEnabled: Boolean = false,

    // 5 Second Pause
    val breathGateEnabled: Boolean = true,
    val breathGateSeconds: Int = 5,
    val pauseReminderSentence: String = "Stop scrolling, start living.",
    val pauseWizardCompleted: Boolean = false,

    // Scroll Limit
    val scrollBudgetEnabled: Boolean = false,
    val scrollBudgetMinutes: Int = 5,
    val scrollBreakSeconds: Int = 30,
    val scrollResetSeconds: Int = 60,

    // Notification Blocker & Monk Mode
    val quietAlertsEnabled: Boolean = false,
    val bareModeEnabled: Boolean = false,

    // Clean Net (4 layers) & Website Blocker
    val cleanNetEnabled: Boolean = false,
    val cleanNetDnsConfirmed: Boolean = false,
    val cleanNetKeywordsEnabled: Boolean = true,
    val cleanNetCustomWebsitesEnabled: Boolean = true,
    val cleanNetKeywords: List<String> = listOf("porn", "xxx", "nsfw", "adult-video", "onlyfans"),
    val cleanNetDomains: List<String> = listOf("example-adult.test", "scroll-trap.example"),
    val websiteBlockerEnabled: Boolean = false,
    val websiteBlockerDomains: List<String> = listOf("reddit.com/r/popular", "tiktok.com"),

    // Tamper Guard
    val tamperGuardEnabled: Boolean = true,

    // Optional Wren Coach (user-pasted Gemini API key)
    val geminiApiKey: String = "",

    // Detection Rules override
    val customDetectionRulesJson: String? = null,

    // Streak, Journey & XP
    val streakDays: Int = 1,
    val lastStreakDate: String = "",
    val journeyStartMs: Long = 0L,
    val xpPoints: Int = 120,

    // Active Study Mode session
    val activeDeepSession: ActiveDeepSessionState? = null,

    // Lock My Phone recurring toggle
    val sealedRegularEnabled: Boolean = false,
    val sealedRegularStartMin: Int = 23 * 60,
    val sealedRegularEndMin: Int = 7 * 60,
    val sealedRegularDaysMask: Int = 0b1111111,

    // Emergency & Chat allowances during Lock My Phone / Commit / Monk Mode / Lockdown
    val allowWhatsAppDuringLock: Boolean = true,
    val allowInstagramChatDuringLock: Boolean = true,

    // To-Do reminder while scrolling / using phone
    val todoScrollReminderEnabled: Boolean = true,
    val todoScrollReminderIntervalMin: Int = 10,

    // Class Routine & Gentle Slide-Down Notification Reminders
    val classReminderEnabled: Boolean = true,
    val classReminderMinutesBefore: Int = 10,
    val classReminderAtStart: Boolean = true,
    val classRoutineSeeded: Boolean = false,
    val lastClassNotifKey: String = "",

    // Daily Screen Time Guard (keep total daily screen time low)
    val dailyScreenTimeCapEnabled: Boolean = true,
    val dailyScreenTimeCapMinutes: Int = 180,
    val dailyScreenTimeLockOverCap: Boolean = true,
    val lastScreenTimeAlertKey: String = ""
) {
    val journeyDayNumber: Int
        get() {
            if (journeyStartMs <= 0L) return 1
            val diffDays = ((System.currentTimeMillis() - journeyStartMs) / (24L * 60L * 60L * 1000L)).toInt()
            return (diffDays + 1).coerceAtLeast(1)
        }

    val level: Int
        get() = (xpPoints / 250) + 1

    val xpInCurrentLevel: Int
        get() = xpPoints % 250

    val cleanNetLayersCount: Int
        get() {
            if (!cleanNetEnabled) return 0
            var c = 0
            if (cleanNetDnsConfirmed) c++
            if (cleanNetCustomWebsitesEnabled && cleanNetDomains.isNotEmpty()) c++
            if (cleanNetKeywordsEnabled && cleanNetKeywords.isNotEmpty()) c++
            if (tamperGuardEnabled) c++
            return c
        }
}

class SettingsStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val USER_NAME = stringPreferencesKey("user_name")
        val BIGGEST_PROBLEM = stringPreferencesKey("biggest_problem")
        val STUDY_CHALLENGE = stringPreferencesKey("study_challenge")
        val DAILY_HOURS = stringPreferencesKey("daily_hours")
        val THEME_ID = stringPreferencesKey("theme_id")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val MASTER_PROTECTION = booleanPreferencesKey("master_protection")
        val FEED_GUARD_ENABLED = booleanPreferencesKey("feed_guard_enabled")
        val DAILY_GOAL_HOURS = intPreferencesKey("daily_goal_hours")
        val NEW_DAY_HOUR = intPreferencesKey("new_day_hour")

        val DAILY_BREAK_ALLOWANCE_MIN = intPreferencesKey("daily_break_allowance_min")
        val BREAK_COUNTING_MODE = stringPreferencesKey("break_counting_mode")
        val BORROW_FROM_TOMORROW = booleanPreferencesKey("borrow_from_tomorrow")
        val BREAK_FRICTION_ENABLED = booleanPreferencesKey("break_friction_enabled")

        val BREATH_GATE_ENABLED = booleanPreferencesKey("breath_gate_enabled")
        val BREATH_GATE_SEC = intPreferencesKey("breath_gate_sec")
        val PAUSE_REMINDER_SENTENCE = stringPreferencesKey("pause_reminder_sentence")
        val PAUSE_WIZARD_COMPLETED = booleanPreferencesKey("pause_wizard_completed")

        val SCROLL_BUDGET_ENABLED = booleanPreferencesKey("scroll_budget_enabled")
        val SCROLL_BUDGET_MIN = intPreferencesKey("scroll_budget_min")
        val SCROLL_BREAK_SEC = intPreferencesKey("scroll_break_sec")
        val SCROLL_RESET_SEC = intPreferencesKey("scroll_reset_sec")

        val QUIET_ALERTS_ENABLED = booleanPreferencesKey("quiet_alerts_enabled")
        val BARE_MODE_ENABLED = booleanPreferencesKey("bare_mode_enabled")

        val CLEAN_NET_ENABLED = booleanPreferencesKey("clean_net_enabled")
        val CLEAN_NET_DNS_CONFIRMED = booleanPreferencesKey("clean_net_dns_confirmed")
        val CLEAN_NET_KEYWORDS_ENABLED = booleanPreferencesKey("clean_net_keywords_enabled")
        val CLEAN_NET_DOMAINS_ENABLED = booleanPreferencesKey("clean_net_domains_enabled")
        val CLEAN_NET_KEYWORDS = stringPreferencesKey("clean_net_keywords")
        val CLEAN_NET_DOMAINS = stringPreferencesKey("clean_net_domains")
        val WEBSITE_BLOCKER_ENABLED = booleanPreferencesKey("website_blocker_enabled")
        val WEBSITE_BLOCKER_DOMAINS = stringPreferencesKey("website_blocker_domains")

        val TAMPER_GUARD_ENABLED = booleanPreferencesKey("tamper_guard_enabled")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val CUSTOM_RULES_JSON = stringPreferencesKey("custom_rules_json")
        val STREAK_DAYS = intPreferencesKey("streak_days")
        val LAST_STREAK_DATE = stringPreferencesKey("last_streak_date")
        val JOURNEY_START_MS = longPreferencesKey("journey_start_ms")
        val XP_POINTS = intPreferencesKey("xp_points")
        val ACTIVE_DEEP_SESSION = stringPreferencesKey("active_deep_session")
        val SEALED_REG_ENABLED = booleanPreferencesKey("sealed_reg_enabled")
        val SEALED_REG_START = intPreferencesKey("sealed_reg_start")
        val SEALED_REG_END = intPreferencesKey("sealed_reg_end")
        val SEALED_REG_DAYS = intPreferencesKey("sealed_reg_days")
        val LAST_PROTECTION_ON_MS = longPreferencesKey("last_protection_on_ms")
        val ALLOW_WHATSAPP_DURING_LOCK = booleanPreferencesKey("allow_whatsapp_during_lock")
        val ALLOW_INSTAGRAM_CHAT_DURING_LOCK = booleanPreferencesKey("allow_instagram_chat_during_lock")
        val TODO_SCROLL_REMINDER_ENABLED = booleanPreferencesKey("todo_scroll_reminder_enabled")
        val TODO_SCROLL_REMINDER_INTERVAL_MIN = intPreferencesKey("todo_scroll_reminder_interval_min")
        val CLASS_REMINDER_ENABLED = booleanPreferencesKey("class_reminder_enabled")
        val CLASS_REMINDER_MINUTES_BEFORE = intPreferencesKey("class_reminder_minutes_before")
        val CLASS_REMINDER_AT_START = booleanPreferencesKey("class_reminder_at_start")
        val CLASS_ROUTINE_SEEDED = booleanPreferencesKey("class_routine_seeded")
        val LAST_CLASS_NOTIF_KEY = stringPreferencesKey("last_class_notif_key")
        val DAILY_SCREEN_CAP_ENABLED = booleanPreferencesKey("daily_screen_cap_enabled")
        val DAILY_SCREEN_CAP_MIN = intPreferencesKey("daily_screen_cap_min")
        val DAILY_SCREEN_LOCK_OVER_CAP = booleanPreferencesKey("daily_screen_lock_over_cap")
        val LAST_SCREEN_ALERT_KEY = stringPreferencesKey("last_screen_alert_key")
    }

    val settingsFlow: Flow<UserSettings> = context.stillwaterDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_ID] ?: StillwaterThemeId.SENTINEL.name
        val theme = runCatching { StillwaterThemeId.valueOf(themeName) }.getOrDefault(StillwaterThemeId.SENTINEL)
        val countingName = prefs[Keys.BREAK_COUNTING_MODE] ?: BreakCountingMode.WALL_CLOCK.name
        val countingMode = runCatching { BreakCountingMode.valueOf(countingName) }.getOrDefault(BreakCountingMode.WALL_CLOCK)
        val deepSessionRaw = prefs[Keys.ACTIVE_DEEP_SESSION]
        val deepSession = if (!deepSessionRaw.isNullOrBlank()) {
            runCatching { json.decodeFromString<ActiveDeepSessionState>(deepSessionRaw) }.getOrNull()
        } else null

        UserSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            userName = prefs[Keys.USER_NAME] ?: "",
            biggestProblem = prefs[Keys.BIGGEST_PROBLEM] ?: "",
            studyChallenge = prefs[Keys.STUDY_CHALLENGE] ?: "",
            dailyPhoneHours = prefs[Keys.DAILY_HOURS] ?: "",
            themeId = theme,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            masterProtectionEnabled = prefs[Keys.MASTER_PROTECTION] ?: true,
            feedGuardEnabled = prefs[Keys.FEED_GUARD_ENABLED] ?: true,
            dailyGoalHours = prefs[Keys.DAILY_GOAL_HOURS] ?: 3,
            newDayHour = prefs[Keys.NEW_DAY_HOUR] ?: 4,

            dailyBreakAllowanceMinutes = prefs[Keys.DAILY_BREAK_ALLOWANCE_MIN] ?: 30,
            breakCountingMode = countingMode,
            borrowFromTomorrowEnabled = prefs[Keys.BORROW_FROM_TOMORROW] ?: false,
            breakFrictionEnabled = prefs[Keys.BREAK_FRICTION_ENABLED] ?: false,

            breathGateEnabled = prefs[Keys.BREATH_GATE_ENABLED] ?: true,
            breathGateSeconds = prefs[Keys.BREATH_GATE_SEC] ?: 5,
            pauseReminderSentence = prefs[Keys.PAUSE_REMINDER_SENTENCE] ?: "Stop scrolling, start living.",
            pauseWizardCompleted = prefs[Keys.PAUSE_WIZARD_COMPLETED] ?: false,

            scrollBudgetEnabled = prefs[Keys.SCROLL_BUDGET_ENABLED] ?: false,
            scrollBudgetMinutes = prefs[Keys.SCROLL_BUDGET_MIN] ?: 5,
            scrollBreakSeconds = prefs[Keys.SCROLL_BREAK_SEC] ?: 30,
            scrollResetSeconds = prefs[Keys.SCROLL_RESET_SEC] ?: 60,

            quietAlertsEnabled = prefs[Keys.QUIET_ALERTS_ENABLED] ?: false,
            bareModeEnabled = prefs[Keys.BARE_MODE_ENABLED] ?: false,

            cleanNetEnabled = prefs[Keys.CLEAN_NET_ENABLED] ?: false,
            cleanNetDnsConfirmed = prefs[Keys.CLEAN_NET_DNS_CONFIRMED] ?: false,
            cleanNetKeywordsEnabled = prefs[Keys.CLEAN_NET_KEYWORDS_ENABLED] ?: true,
            cleanNetCustomWebsitesEnabled = prefs[Keys.CLEAN_NET_DOMAINS_ENABLED] ?: true,
            cleanNetKeywords = prefs[Keys.CLEAN_NET_KEYWORDS]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?: listOf("porn", "xxx", "nsfw", "adult-video", "onlyfans"),
            cleanNetDomains = prefs[Keys.CLEAN_NET_DOMAINS]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?: listOf("example-adult.test", "scroll-trap.example"),
            websiteBlockerEnabled = prefs[Keys.WEBSITE_BLOCKER_ENABLED] ?: false,
            websiteBlockerDomains = prefs[Keys.WEBSITE_BLOCKER_DOMAINS]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?: listOf("reddit.com/r/popular", "tiktok.com"),

            tamperGuardEnabled = prefs[Keys.TAMPER_GUARD_ENABLED] ?: true,
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
            customDetectionRulesJson = prefs[Keys.CUSTOM_RULES_JSON],
            streakDays = prefs[Keys.STREAK_DAYS] ?: 1,
            lastStreakDate = prefs[Keys.LAST_STREAK_DATE] ?: "",
            journeyStartMs = prefs[Keys.JOURNEY_START_MS] ?: 0L,
            xpPoints = prefs[Keys.XP_POINTS] ?: 120,
            activeDeepSession = deepSession,
            sealedRegularEnabled = prefs[Keys.SEALED_REG_ENABLED] ?: false,
            sealedRegularStartMin = prefs[Keys.SEALED_REG_START] ?: (23 * 60),
            sealedRegularEndMin = prefs[Keys.SEALED_REG_END] ?: (7 * 60),
            sealedRegularDaysMask = prefs[Keys.SEALED_REG_DAYS] ?: 0b1111111,
            allowWhatsAppDuringLock = prefs[Keys.ALLOW_WHATSAPP_DURING_LOCK] ?: true,
            allowInstagramChatDuringLock = prefs[Keys.ALLOW_INSTAGRAM_CHAT_DURING_LOCK] ?: true,
            todoScrollReminderEnabled = prefs[Keys.TODO_SCROLL_REMINDER_ENABLED] ?: true,
            todoScrollReminderIntervalMin = prefs[Keys.TODO_SCROLL_REMINDER_INTERVAL_MIN] ?: 10,
            classReminderEnabled = prefs[Keys.CLASS_REMINDER_ENABLED] ?: true,
            classReminderMinutesBefore = prefs[Keys.CLASS_REMINDER_MINUTES_BEFORE] ?: 10,
            classReminderAtStart = prefs[Keys.CLASS_REMINDER_AT_START] ?: true,
            classRoutineSeeded = prefs[Keys.CLASS_ROUTINE_SEEDED] ?: false,
            lastClassNotifKey = prefs[Keys.LAST_CLASS_NOTIF_KEY] ?: "",
            dailyScreenTimeCapEnabled = prefs[Keys.DAILY_SCREEN_CAP_ENABLED] ?: true,
            dailyScreenTimeCapMinutes = prefs[Keys.DAILY_SCREEN_CAP_MIN] ?: 180,
            dailyScreenTimeLockOverCap = prefs[Keys.DAILY_SCREEN_LOCK_OVER_CAP] ?: true,
            lastScreenTimeAlertKey = prefs[Keys.LAST_SCREEN_ALERT_KEY] ?: ""
        )
    }

    suspend fun getSnapshot(): UserSettings = settingsFlow.first()

    suspend fun completeOnboarding(name: String, problem: String, studyHabit: String, hours: String) {
        context.stillwaterDataStore.edit {
            it[Keys.ONBOARDING_DONE] = true
            it[Keys.USER_NAME] = name.trim()
            it[Keys.BIGGEST_PROBLEM] = problem
            it[Keys.STUDY_CHALLENGE] = studyHabit
            it[Keys.DAILY_HOURS] = hours
            if ((it[Keys.JOURNEY_START_MS] ?: 0L) == 0L) {
                it[Keys.JOURNEY_START_MS] = System.currentTimeMillis()
            }
        }
    }

    suspend fun ensureJourneyStart() = edit {
        if ((it[Keys.JOURNEY_START_MS] ?: 0L) == 0L) {
            it[Keys.JOURNEY_START_MS] = System.currentTimeMillis()
        }
    }

    suspend fun setTheme(themeId: StillwaterThemeId) = edit { it[Keys.THEME_ID] = themeId.name }
    suspend fun setReduceMotion(enabled: Boolean) = edit { it[Keys.REDUCE_MOTION] = enabled }
    suspend fun setMasterProtection(enabled: Boolean) = edit {
        it[Keys.MASTER_PROTECTION] = enabled
        if (enabled) it[Keys.LAST_PROTECTION_ON_MS] = System.currentTimeMillis()
    }
    suspend fun setFeedGuardEnabled(enabled: Boolean) = edit { it[Keys.FEED_GUARD_ENABLED] = enabled }
    suspend fun setDailyGoalHours(hours: Int) = edit { it[Keys.DAILY_GOAL_HOURS] = hours.coerceIn(1, 12) }
    suspend fun setNewDayHour(hour: Int) = edit { it[Keys.NEW_DAY_HOUR] = hour.coerceIn(0, 6) }

    suspend fun setDailyBreakAllowance(minutes: Int) = edit {
        it[Keys.DAILY_BREAK_ALLOWANCE_MIN] = minutes.coerceIn(0, 180)
    }
    suspend fun setBreakCountingMode(mode: BreakCountingMode) = edit {
        it[Keys.BREAK_COUNTING_MODE] = mode.name
    }
    suspend fun setBorrowFromTomorrow(enabled: Boolean) = edit {
        it[Keys.BORROW_FROM_TOMORROW] = enabled
    }
    suspend fun setBreakFriction(enabled: Boolean) = edit {
        it[Keys.BREAK_FRICTION_ENABLED] = enabled
    }

    suspend fun setBreathGate(enabled: Boolean, seconds: Int) = edit {
        it[Keys.BREATH_GATE_ENABLED] = enabled
        it[Keys.BREATH_GATE_SEC] = seconds.coerceIn(3, 30)
    }
    suspend fun setPauseReminderSentence(sentence: String) = edit {
        it[Keys.PAUSE_REMINDER_SENTENCE] = sentence.trim().ifBlank { "Stop scrolling, start living." }
    }
    suspend fun setPauseWizardCompleted(done: Boolean) = edit {
        it[Keys.PAUSE_WIZARD_COMPLETED] = done
    }

    suspend fun setScrollLimitSettings(enabled: Boolean, minutes: Int, breakSec: Int = 30, resetSec: Int = 60) = edit {
        it[Keys.SCROLL_BUDGET_ENABLED] = enabled
        it[Keys.SCROLL_BUDGET_MIN] = minutes.coerceIn(1, 30)
        it[Keys.SCROLL_BREAK_SEC] = breakSec.coerceIn(10, 180)
        it[Keys.SCROLL_RESET_SEC] = resetSec.coerceIn(15, 300)
    }

    suspend fun setQuietAlertsEnabled(enabled: Boolean) = edit { it[Keys.QUIET_ALERTS_ENABLED] = enabled }
    suspend fun setBareModeEnabled(enabled: Boolean) = edit { it[Keys.BARE_MODE_ENABLED] = enabled }

    suspend fun setCleanNet(
        enabled: Boolean,
        keywords: List<String>,
        domains: List<String>,
        dnsConfirmed: Boolean? = null,
        keywordsEnabled: Boolean? = null,
        domainsEnabled: Boolean? = null
    ) = edit {
        it[Keys.CLEAN_NET_ENABLED] = enabled
        it[Keys.CLEAN_NET_KEYWORDS] = keywords.joinToString(",")
        it[Keys.CLEAN_NET_DOMAINS] = domains.joinToString(",")
        if (dnsConfirmed != null) it[Keys.CLEAN_NET_DNS_CONFIRMED] = dnsConfirmed
        if (keywordsEnabled != null) it[Keys.CLEAN_NET_KEYWORDS_ENABLED] = keywordsEnabled
        if (domainsEnabled != null) it[Keys.CLEAN_NET_DOMAINS_ENABLED] = domainsEnabled
    }

    suspend fun setWebsiteBlocker(enabled: Boolean, domains: List<String>) = edit {
        it[Keys.WEBSITE_BLOCKER_ENABLED] = enabled
        it[Keys.WEBSITE_BLOCKER_DOMAINS] = domains.joinToString(",")
    }

    suspend fun setTamperGuardEnabled(enabled: Boolean) = edit { it[Keys.TAMPER_GUARD_ENABLED] = enabled }
    suspend fun setGeminiApiKey(key: String) = edit { it[Keys.GEMINI_API_KEY] = key.trim() }
    suspend fun setCustomDetectionRulesJson(raw: String?) = edit {
        if (raw.isNullOrBlank()) it.remove(Keys.CUSTOM_RULES_JSON) else it[Keys.CUSTOM_RULES_JSON] = raw
    }
    suspend fun setUserName(name: String) = edit { it[Keys.USER_NAME] = name.trim() }
    suspend fun updateStreak(days: Int, dateKey: String) = edit {
        it[Keys.STREAK_DAYS] = days.coerceAtLeast(0)
        it[Keys.LAST_STREAK_DATE] = dateKey
    }
    suspend fun addXp(delta: Int) = edit {
        val current = it[Keys.XP_POINTS] ?: 120
        it[Keys.XP_POINTS] = (current + delta).coerceAtLeast(0)
    }
    suspend fun saveActiveDeepSession(state: ActiveDeepSessionState?) = edit {
        if (state == null) it.remove(Keys.ACTIVE_DEEP_SESSION)
        else it[Keys.ACTIVE_DEEP_SESSION] = json.encodeToString(state)
    }
    suspend fun setSealedRegular(enabled: Boolean, startMin: Int, endMin: Int, daysMask: Int) = edit {
        it[Keys.SEALED_REG_ENABLED] = enabled
        it[Keys.SEALED_REG_START] = startMin
        it[Keys.SEALED_REG_END] = endMin
        it[Keys.SEALED_REG_DAYS] = daysMask
    }

    suspend fun setAllowWhatsAppDuringLock(enabled: Boolean) = edit {
        it[Keys.ALLOW_WHATSAPP_DURING_LOCK] = enabled
    }

    suspend fun setAllowInstagramChatDuringLock(enabled: Boolean) = edit {
        it[Keys.ALLOW_INSTAGRAM_CHAT_DURING_LOCK] = enabled
    }

    suspend fun setTodoScrollReminder(enabled: Boolean, intervalMinutes: Int? = null) = edit {
        it[Keys.TODO_SCROLL_REMINDER_ENABLED] = enabled
        if (intervalMinutes != null) {
            it[Keys.TODO_SCROLL_REMINDER_INTERVAL_MIN] = intervalMinutes.coerceIn(2, 60)
        }
    }

    suspend fun setClassReminderConfig(
        enabled: Boolean? = null,
        minutesBefore: Int? = null,
        atStart: Boolean? = null
    ) = edit {
        if (enabled != null) it[Keys.CLASS_REMINDER_ENABLED] = enabled
        if (minutesBefore != null) it[Keys.CLASS_REMINDER_MINUTES_BEFORE] = minutesBefore.coerceIn(1, 120)
        if (atStart != null) it[Keys.CLASS_REMINDER_AT_START] = atStart
    }

    suspend fun markClassRoutineSeeded() = edit {
        it[Keys.CLASS_ROUTINE_SEEDED] = true
    }

    suspend fun setLastClassNotifKey(key: String) = edit {
        it[Keys.LAST_CLASS_NOTIF_KEY] = key
    }

    suspend fun setDailyScreenTimeCap(
        enabled: Boolean? = null,
        minutes: Int? = null,
        lockOverCap: Boolean? = null
    ) = edit {
        if (enabled != null) it[Keys.DAILY_SCREEN_CAP_ENABLED] = enabled
        if (minutes != null) it[Keys.DAILY_SCREEN_CAP_MIN] = minutes.coerceIn(30, 600)
        if (lockOverCap != null) it[Keys.DAILY_SCREEN_LOCK_OVER_CAP] = lockOverCap
    }

    suspend fun setLastScreenTimeAlertKey(key: String) = edit {
        it[Keys.LAST_SCREEN_ALERT_KEY] = key
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.stillwaterDataStore.edit(block)
    }
}
