package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class StillwaterThemeId(val displayName: String, val subtitle: String) {
    SENTINEL("Sentinel", "Calm deep forest dark (default)"),
    FOLLOW_SYSTEM("Follow system", "Paper by day, Sentinel by night"),
    PAPER("Paper", "Warm parchment light"),
    OCEAN("Ocean", "Calm coastal teal light"),
    EMBER("Ember", "Warm hearth dark"),
    MIDNIGHT("Midnight", "True AMOLED black"),
    DYNAMIC("Material You", "Follows wallpaper (Android 12+)")
}

@Immutable
data class StillwaterPalette(
    val bg: Color,
    val bgGradientTop: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val navBarBg: Color,
    val navSelectedCapsule: Color,
    val onSurface: Color,
    val muted: Color,
    val primary: Color,
    val primaryPressed: Color,
    val primaryGlow: Color,
    val accent: Color,
    val ctaBg: Color,
    val ctaContent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val hairline: Color,
    val isDark: Boolean
)

val SentinelPalette = StillwaterPalette(
    bg = Color(0xFF0A0F0D),
    bgGradientTop = Color(0xFF0F1B15),
    surface = Color(0xFF131A17),
    surfaceAlt = Color(0xFF1B2520),
    navBarBg = Color(0xFF151D19),
    navSelectedCapsule = Color(0xFF0B110E),
    onSurface = Color(0xFFEAF2EE),
    muted = Color(0xFF8A9A92),
    primary = Color(0xFF58C468),
    primaryPressed = Color(0xFF3FA652),
    primaryGlow = Color(0x3358C468),
    accent = Color(0xFFF2EEE3),
    ctaBg = Color(0xFFF2EEE3),
    ctaContent = Color(0xFF101814),
    success = Color(0xFF58C468),
    warning = Color(0xFFE8B04A),
    danger = Color(0xFFF0616D),
    hairline = Color(0xFF22302A),
    isDark = true
)

val PaperPalette = StillwaterPalette(
    bg = Color(0xFFF7F2EA),
    bgGradientTop = Color(0xFFEFF5EF),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEFE8DC),
    navBarBg = Color(0xFFFFFFFF),
    navSelectedCapsule = Color(0xFFE7F2E8),
    onSurface = Color(0xFF1D2433),
    muted = Color(0xFF6B7385),
    primary = Color(0xFF2F8F4E),
    primaryPressed = Color(0xFF23703C),
    primaryGlow = Color(0x2E2F8F4E),
    accent = Color(0xFF2F5BEA),
    ctaBg = Color(0xFF1D2433),
    ctaContent = Color(0xFFF7F2EA),
    success = Color(0xFF2F8F4E),
    warning = Color(0xFFD9A441),
    danger = Color(0xFFC93C4A),
    hairline = Color(0x1F1D2433),
    isDark = false
)

val OceanPalette = StillwaterPalette(
    bg = Color(0xFFEEF6F7),
    bgGradientTop = Color(0xFFE2F1F3),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFDFEEF0),
    navBarBg = Color(0xFFFFFFFF),
    navSelectedCapsule = Color(0xFFD8ECEE),
    onSurface = Color(0xFF12313A),
    muted = Color(0xFF587780),
    primary = Color(0xFF0E7C86),
    primaryPressed = Color(0xFF0A6068),
    primaryGlow = Color(0x2E0E7C86),
    accent = Color(0xFFFF9F43),
    ctaBg = Color(0xFF12313A),
    ctaContent = Color(0xFFEEF6F7),
    success = Color(0xFF2E8B6E),
    warning = Color(0xFFD9A441),
    danger = Color(0xFFC93C4A),
    hairline = Color(0x1F12313A),
    isDark = false
)

val EmberPalette = StillwaterPalette(
    bg = Color(0xFF1A1210),
    bgGradientTop = Color(0xFF241814),
    surface = Color(0xFF261A17),
    surfaceAlt = Color(0xFF352420),
    navBarBg = Color(0xFF221714),
    navSelectedCapsule = Color(0xFF140D0B),
    onSurface = Color(0xFFF6ECE7),
    muted = Color(0xFFB39B91),
    primary = Color(0xFFFF7A59),
    primaryPressed = Color(0xFFD95F42),
    primaryGlow = Color(0x33FF7A59),
    accent = Color(0xFFFFC857),
    ctaBg = Color(0xFFF6ECE7),
    ctaContent = Color(0xFF1A1210),
    success = Color(0xFF5BC49A),
    warning = Color(0xFFE8BC63),
    danger = Color(0xFFFF6B78),
    hairline = Color(0xFF3A2924),
    isDark = true
)

val MidnightPalette = StillwaterPalette(
    bg = Color(0xFF000000),
    bgGradientTop = Color(0xFF080D0A),
    surface = Color(0xFF0B0D0C),
    surfaceAlt = Color(0xFF151917),
    navBarBg = Color(0xFF0E1110),
    navSelectedCapsule = Color(0xFF000000),
    onSurface = Color(0xFFEDEDED),
    muted = Color(0xFF8C92A4),
    primary = Color(0xFF58C468),
    primaryPressed = Color(0xFF3FA652),
    primaryGlow = Color(0x3358C468),
    accent = Color(0xFF8AB4FF),
    ctaBg = Color(0xFFF2EEE3),
    ctaContent = Color(0xFF0B0B0F),
    success = Color(0xFF58C468),
    warning = Color(0xFFE8BC63),
    danger = Color(0xFFFF6B78),
    hairline = Color(0xFF1F2723),
    isDark = true
)

val SubjectSwatchColors = listOf(
    0xFF58C468L,
    0xFF3FA652L,
    0xFFE8B04AL,
    0xFF5B8DEFL,
    0xFFF0616DL,
    0xFF0E7C86L,
    0xFF9E7BFFL,
    0xFFFF8A65L
)
