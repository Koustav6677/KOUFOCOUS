package com.example.data.rules

import android.content.Context
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DetectionRuleSet(
    val version: Int = 3,
    val comment: String = "",
    val apps: List<AppDetectionRule> = emptyList()
)

@Serializable
data class AppDetectionRule(
    @SerialName("package") val packageName: String,
    @SerialName("display_name") val displayName: String = "",
    val surface: String = "",
    @SerialName("chat_safe") val chatSafe: List<SignalMatcher> = emptyList(),
    val parts: List<AppPartRule> = emptyList(),
    // Legacy flat fields preserved so older user JSON overrides continue working seamlessly
    @SerialName("match_any") val matchAny: List<SignalMatcher> = emptyList(),
    val fallback: FallbackMatcher? = null
)

@Serializable
data class AppPartRule(
    val id: String,
    val label: String,
    @SerialName("default_enabled") val defaultEnabled: Boolean = false,
    @SerialName("match_any") val matchAny: List<SignalMatcher> = emptyList(),
    val fallback: FallbackMatcher? = null
)

@Serializable
data class SignalMatcher(
    val type: String, // "view_id" | "selected_tab_desc" | "text_contains" | "click_desc"
    val value: String
)

@Serializable
data class FallbackMatcher(
    val type: String = "fullscreen_vertical_pager",
    @SerialName("min_height_ratio") val minHeightRatio: Float = 0.72f
)

data class PartOption(
    val name: String,
    val subtitle: String,
    val defaultEnabled: Boolean = false
)

/**
 * Curated selectable parts for popular apps + quick suggestions for any installed app.
 * Blocking is strictly part-only — Chats, DMs, Messages, and normal app screens stay open.
 */
object AppPartCatalog {
    fun knownPartsFor(packageName: String): List<PartOption> = when (packageName) {
        "com.instagram.android" -> listOf(
            PartOption("Reels", "Strictly lock Reels mode only — Chats, DMs & Home stay open", defaultEnabled = true),
            PartOption("Explore", "Lock Search & Explore grid", defaultEnabled = false),
            PartOption("Stories", "Lock full-screen Stories viewer", defaultEnabled = false)
        )
        "com.google.android.youtube" -> listOf(
            PartOption("Shorts", "Strictly lock YouTube Shorts — normal videos & search stay open", defaultEnabled = true),
            PartOption("Explore", "Lock Trending / Explore shelf", defaultEnabled = false)
        )
        "com.facebook.katana" -> listOf(
            PartOption("Reels", "Strictly lock Facebook Reels — Messenger & groups stay open", defaultEnabled = true),
            PartOption("Video", "Lock Video / Watch tab", defaultEnabled = false),
            PartOption("Marketplace", "Lock Marketplace tab", defaultEnabled = false)
        )
        "com.facebook.lite" -> listOf(
            PartOption("Reels", "Strictly lock Facebook Lite Reels — messages stay open", defaultEnabled = true),
            PartOption("Video", "Lock Video tab", defaultEnabled = false)
        )
        "com.snapchat.android" -> listOf(
            PartOption("Spotlight", "Strictly lock Spotlight feed — Chats & Camera stay open", defaultEnabled = true),
            PartOption("Discover", "Lock Stories / Discover feed", defaultEnabled = false)
        )
        "com.whatsapp", "com.whatsapp.w4b" -> listOf(
            PartOption("Channels", "Lock Updates / Channels tab — Chats & Calls stay 100% open", defaultEnabled = true)
        )
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> listOf(
            PartOption("For You", "Lock For You short-video feed — Inbox/DMs stay open", defaultEnabled = true),
            PartOption("Live", "Lock Live streams", defaultEnabled = false)
        )
        "com.reddit.frontpage" -> listOf(
            PartOption("Popular", "Lock Popular / Watch feed — DMs & specific subreddits stay open", defaultEnabled = true),
            PartOption("Watch", "Lock vertical Watch video feed", defaultEnabled = false)
        )
        "com.twitter.android", "com.x.android" -> listOf(
            PartOption("For You", "Lock For You feed — Messages stay open", defaultEnabled = true),
            PartOption("Explore", "Lock Explore / Trending tab", defaultEnabled = false)
        )
        else -> emptyList()
    }

    val genericQuickParts: List<String> = listOf(
        "Reels",
        "Shorts",
        "Spotlight",
        "Explore",
        "Discover",
        "For You",
        "Stories",
        "Video",
        "Live",
        "Channels"
    )

    fun parsePartsCsv(csv: String): List<String> =
        csv.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

    fun toPartsCsv(parts: Collection<String>): String =
        parts.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.joinToString(", ")
}

object DetectionRulesLoader {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        isLenient = true
    }

    fun readAssetJson(context: Context): String {
        return runCatching {
            context.assets.open("detection_rules.json").bufferedReader().use { it.readText() }
        }.getOrDefault("""{"version":3,"apps":[]}""")
    }

    fun parse(rawJson: String): Result<DetectionRuleSet> {
        return runCatching { json.decodeFromString<DetectionRuleSet>(rawJson) }
    }

    fun loadEffective(context: Context, customOverride: String?): DetectionRuleSet {
        if (!customOverride.isNullOrBlank()) {
            val parsed = parse(customOverride).getOrNull()
            if (parsed != null && parsed.apps.isNotEmpty()) return parsed
        }
        val bundled = readAssetJson(context)
        return parse(bundled).getOrDefault(DetectionRuleSet())
    }
}
