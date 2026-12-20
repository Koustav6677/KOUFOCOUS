package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.ui.theme.StillwaterTokens

/**
 * Displays the real installed Android launcher icon for [packageName] when installed on the device,
 * falling back cleanly to a recognizable branded monogram badge when not installed.
 */
@Composable
fun AppIconBadge(
    packageName: String,
    displayName: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val context = LocalContext.current
    val palette = StillwaterTokens.palette

    val iconBitmap = remember(packageName) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmap(width = 128, height = 128).asImageBitmap()
        }.getOrNull()
    }

    val shape = RoundedCornerShape(size * 0.28f)

    if (iconBitmap != null) {
        Surface(
            shape = shape,
            color = palette.surfaceAlt,
            border = BorderStroke(1.dp, palette.hairline),
            modifier = modifier.size(size)
        ) {
            Image(
                bitmap = iconBitmap,
                contentDescription = "$displayName icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
            )
        }
    } else {
        val accentBg = remember(packageName) {
            when (packageName) {
                "com.instagram.android" -> Color(0xFFE1306C)
                "com.google.android.youtube" -> Color(0xFFE53935)
                "com.facebook.katana", "com.facebook.lite" -> Color(0xFF1877F2)
                "com.snapchat.android" -> Color(0xFFD4BE00)
                "com.whatsapp", "com.whatsapp.w4b" -> Color(0xFF25D366)
                "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> Color(0xFF1C232B)
                else -> Color(0xFF2B3E36)
            }
        }
        val initials = remember(displayName) {
            displayName.trim()
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "?" }
        }
        Surface(
            shape = shape,
            color = accentBg.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, accentBg.copy(alpha = 0.55f)),
            modifier = modifier.size(size)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(accentBg.copy(alpha = 0.18f))
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = palette.onSurface
                )
            }
        }
    }
}
