package com.aksharlens.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class ParentCodeSecurityTest {
    @Test fun newCodesUseStrongHashingAndMatch() {
        val s = ParentPassword.create("2580")
        assertEquals(ParentPassword.ITERATIONS, s.iterations)
        assertTrue(ParentPassword.ITERATIONS >= 200_000)
        assertTrue(ParentPassword.matches("2580", s))
        assertFalse(ParentPassword.matches("2581", s))
        assertFalse(ParentPassword.needsUpgrade(s))
    }

    @Test fun oldCodesStillOpenAndAreMarkedForUpgrade() {
        val old = ParentPassword.create("1234", SecureRandom(), ParentPassword.LEGACY_ITERATIONS)
        // Stored before the rounds were saved: no iterations field means the old count.
        val asLoaded = ParentPassword.Stored(old.salt, old.hash)
        assertTrue(ParentPassword.matches("1234", asLoaded))
        assertTrue(ParentPassword.needsUpgrade(asLoaded))
    }

    @Test fun saltsDiffer() {
        assertFalse(ParentPassword.create("1111").salt == ParentPassword.create("1111").salt)
    }

    @Test fun lockoutStartsAfterFiveWrongCodesAndDoubles() {
        for (n in 0 until CodeLockout.FREE_TRIES) assertEquals(0L, CodeLockout.waitAfter(n))
        assertEquals(30_000L, CodeLockout.waitAfter(5))
        assertEquals(60_000L, CodeLockout.waitAfter(6))
        assertEquals(120_000L, CodeLockout.waitAfter(7))
        assertEquals(CodeLockout.MAX_WAIT_MS, CodeLockout.waitAfter(40))
    }

    @Test fun remainingCountsDownAndSurvivesClockJumps() {
        val t = 1_000_000L
        assertEquals(30_000L, CodeLockout.remaining(5, t, t))
        assertEquals(10_000L, CodeLockout.remaining(5, t, t + 20_000))
        assertEquals(0L, CodeLockout.remaining(5, t, t + 31_000))
        assertEquals(0L, CodeLockout.remaining(2, t, t))
        // Clock moved backwards: wait the full time, never forever.
        assertEquals(30_000L, CodeLockout.remaining(5, t, t - 5_000))
    }

    @Test fun clockMovedForwardDoesNotEndTheWaitBeforeARestart() {
        val wall = 1_000_000L
        val boot = 50_000L
        // Clock set a day ahead 5 s after the 5th wrong code: still 25 s left (time since boot counts).
        assertEquals(25_000L, CodeLockout.remaining(5, wall, wall + 86_400_000L, boot, boot + 5_000))
        assertEquals(0L, CodeLockout.remaining(5, wall, wall, boot, boot + 31_000))
        // After a restart (time since boot is smaller again) the wall clock is used.
        assertEquals(20_000L, CodeLockout.remaining(5, wall, wall + 10_000, boot, 1_000))
        // Not known (saved by an older version): wall clock as before.
        assertEquals(10_000L, CodeLockout.remaining(5, wall, wall + 20_000, 0L, 999_999))
    }
}
