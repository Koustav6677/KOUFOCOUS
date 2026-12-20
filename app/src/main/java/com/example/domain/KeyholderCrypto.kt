package com.example.domain

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * Fully offline HMAC-SHA256 6-digit one-time Keyholder code generator & verifier.
 * Codes rotate every 10 minutes (600_000 ms). Both the user and their trusted Keyholder
 * share a secret locally (no server). Verification accepts the current 10-minute window
 * and the immediately preceding window so hand-off across a minute boundary stays smooth.
 */
object KeyholderCrypto {
    private const val WINDOW_MS = 10 * 60 * 1000L
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generateSharedSecret(length: Int = 16): String {
        val rng = SecureRandom()
        return buildString(length) {
            repeat(length) {
                append(ALPHABET[rng.nextInt(ALPHABET.length)])
            }
        }
    }

    fun currentCode(sharedSecret: String, nowMs: Long = System.currentTimeMillis()): String {
        val window = nowMs / WINDOW_MS
        return computeCodeForWindow(sharedSecret, window)
    }

    fun remainingSecondsInWindow(nowMs: Long = System.currentTimeMillis()): Int {
        val elapsed = nowMs % WINDOW_MS
        return ((WINDOW_MS - elapsed) / 1000L).toInt().coerceAtLeast(1)
    }

    fun verifyCode(sharedSecret: String, inputCode: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val cleaned = inputCode.filter { it.isDigit() }
        if (cleaned.length != 6 || sharedSecret.isBlank()) return false
        val window = nowMs / WINDOW_MS
        return cleaned == computeCodeForWindow(sharedSecret, window) ||
            cleaned == computeCodeForWindow(sharedSecret, window - 1)
    }

    private fun computeCodeForWindow(secret: String, window: Long): String {
        val normalized = secret.trim().uppercase()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(normalized.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val msg = ByteBuffer.allocate(8).putLong(window).array()
        val hash = mac.doFinal(msg)
        val offset = hash.last().toInt() and 0x0F
        val binary =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
        val code = abs(binary) % 1_000_000
        return String.format("%06d", code)
    }
}
