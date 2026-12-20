package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalStillwaterPalette = staticCompositionLocalOf { SentinelPalette }
val LocalReduceMotion = staticCompositionLocalOf { false }

val StillwaterShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun StillwaterPalette.toColorScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = primary,
        onPrimary = Color(0xFF0A140D),
        primaryContainer = primary.copy(alpha = 0.20f),
        onPrimaryContainer = onSurface,
        secondary = accent,
        onSecondary = Color(0xFF101814),
        secondaryContainer = surfaceAlt,
        onSecondaryContainer = onSurface,
        tertiary = success,
        onTertiary = Color(0xFF0A140D),
        background = bg,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = muted,
        outline = hairline,
        outlineVariant = hairline,
        error = danger,
        onError = Color.White
    )
} else {
    lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primary.copy(alpha = 0.14f),
        onPrimaryContainer = primary,
        secondary = accent,
        onSecondary = Color.White,
        secondaryContainer = surfaceAlt,
        onSecondaryContainer = onSurface,
        tertiary = success,
        onTertiary = Color.White,
        background = bg,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = muted,
        outline = hairline,
        outlineVariant = hairline,
        error = danger,
        onError = Color.White
    )
}

fun isSystemReduceMotionEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f
    } catch (_: Exception) {
        false
    }
}

@Composable
fun StillwaterTheme(
    themeId: StillwaterThemeId = StillwaterThemeId.SENTINEL,
    userReduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val effectiveReduceMotion = userReduceMotion || isSystemReduceMotionEnabled(context)

    val dynamicScheme: ColorScheme? =
        if (themeId == StillwaterThemeId.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            null
        }

    val palette = when (themeId) {
        StillwaterThemeId.SENTINEL -> SentinelPalette
        StillwaterThemeId.FOLLOW_SYSTEM -> if (systemDark) SentinelPalette else PaperPalette
        StillwaterThemeId.PAPER -> PaperPalette
        StillwaterThemeId.OCEAN -> OceanPalette
        StillwaterThemeId.EMBER -> EmberPalette
        StillwaterThemeId.MIDNIGHT -> MidnightPalette
        StillwaterThemeId.DYNAMIC -> {
            if (dynamicScheme != null) {
                StillwaterPalette(
                    bg = dynamicScheme.background,
                    bgGradientTop = dynamicScheme.surfaceVariant,
                    surface = dynamicScheme.surface,
                    surfaceAlt = dynamicScheme.surfaceVariant,
                    navBarBg = dynamicScheme.surface,
                    navSelectedCapsule = dynamicScheme.primaryContainer,
                    onSurface = dynamicScheme.onSurface,
                    muted = dynamicScheme.onSurfaceVariant,
                    primary = dynamicScheme.primary,
                    primaryPressed = dynamicScheme.primary.copy(alpha = 0.85f),
                    primaryGlow = dynamicScheme.primary.copy(alpha = 0.22f),
                    accent = dynamicScheme.secondary,
                    ctaBg = if (systemDark) Color(0xFFF2EEE3) else dynamicScheme.primary,
                    ctaContent = if (systemDark) Color(0xFF101814) else Color.White,
                    success = if (systemDark) SentinelPalette.success else PaperPalette.success,
                    warning = if (systemDark) SentinelPalette.warning else PaperPalette.warning,
                    danger = dynamicScheme.error,
                    hairline = dynamicScheme.outlineVariant,
                    isDark = systemDark
                )
            } else {
                if (systemDark) SentinelPalette else PaperPalette
            }
        }
    }

    val colorScheme = dynamicScheme ?: palette.toColorScheme()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !palette.isDark
                    isAppearanceLightNavigationBars = !palette.isDark
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalStillwaterPalette provides palette,
        LocalReduceMotion provides effectiveReduceMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StillwaterTypography,
            shapes = StillwaterShapes,
            content = content
        )
    }
}

object StillwaterTokens {
    val palette: StillwaterPalette
        @Composable get() = LocalStillwaterPalette.current

    val reduceMotion: Boolean
        @Composable get() = LocalReduceMotion.current
}
