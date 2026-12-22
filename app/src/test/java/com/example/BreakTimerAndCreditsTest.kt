package com.example

import com.example.data.AllowanceSnapshot
import com.example.data.db.ReelLoan
import com.example.data.prefs.BreakCountingMode
import com.example.service.RuntimeEngineState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BreakTimerAndCreditsTest {

    @Test
    fun tenMinuteBreak_expiresExactlyAtDeadline_evenAfterDozeJump() {
        val startMs = 1_700_000_000_000L
        val loan = ReelLoan(
            id = 1L,
            startAt = startMs,
            grantedSeconds = 600,
            usedSeconds = 0,
            reason = "Taking a break",
            packageName = "com.instagram.android",
            active = true
        )

        assertEquals(startMs + 600_000L, loan.endAtMs)
        assertEquals(600, loan.remainingSecondsAt(startMs))
        assertEquals(0, loan.elapsedSecondsAt(startMs))
        assertFalse(loan.isExpiredAt(startMs + 599_999L))
        assertEquals(1, loan.remainingSecondsAt(startMs + 599_999L))

        // Simulate phone sleeping/Doze jumping directly to 10m00s (or even 11m later)
        assertTrue(loan.isExpiredAt(startMs + 600_000L))
        assertEquals(0, loan.remainingSecondsAt(startMs + 600_000L))
        assertEquals(600, loan.elapsedSecondsAt(startMs + 660_000L))
    }

    @Test
    fun runtimeEngineState_clearsBreakImmediatelyAtDeadline() {
        val startMs = 1_700_000_000_000L
        val loan = ReelLoan(
            id = 42L,
            startAt = startMs,
            grantedSeconds = 600,
            usedSeconds = 0,
            reason = "Test",
            packageName = "com.instagram.android",
            active = true
        )
        RuntimeEngineState.updateActiveBreak(loan, BreakCountingMode.WALL_CLOCK)

        assertNotNull(RuntimeEngineState.isBreakCurrentlyActive(startMs + 300_000L))
        assertFalse(RuntimeEngineState.checkAndClearExpiredWallBreak(startMs + 599_000L))

        // At exact 10m mark, break is expired and cleared with zero delay
        assertTrue(RuntimeEngineState.checkAndClearExpiredWallBreak(startMs + 600_000L))
        assertNull(RuntimeEngineState.isBreakCurrentlyActive(startMs + 600_000L))
    }

    @Test
    fun dailyCredits_startAtThree_andBlockAfterThreeUses() {
        val fresh = AllowanceSnapshot(
            dateKey = "2026-12-20",
            grantedSeconds = 1800,
            usedSeconds = 0,
            debtSeconds = 0,
            creditsUsed = 0
        )
        assertEquals(3, fresh.creditsRemaining)
        assertTrue(fresh.hasCreditsRemaining)

        val afterOne = fresh.copy(creditsUsed = 1)
        assertEquals(2, afterOne.creditsRemaining)
        assertTrue(afterOne.hasCreditsRemaining)

        val afterThree = fresh.copy(creditsUsed = 3)
        assertEquals(0, afterThree.creditsRemaining)
        assertFalse(afterThree.hasCreditsRemaining)

        val clamped = fresh.copy(creditsUsed = 5)
        assertEquals(0, clamped.creditsRemaining)
        assertFalse(clamped.hasCreditsRemaining)
    }
}
