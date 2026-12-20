package com.aksharlens.data.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Developer mode's 4 days of practice fill every part of the parent report. */
class DemoPracticeTest {
    @Test fun fourDaysFillTheReport() {
        val now = 20441L * SkillRules.DAY_MS + 12 * 3_600_000L
        val f = DemoPractice.build(now)
        val c = ProgressChartsBuilder.build(f.skills.associateBy { it.id }, f.days, f.log, now)
        assertEquals(4, c.days.thisWeek)
        assertTrue(c.features.size >= 4)
        assertTrue(c.words.any { it.status == WordStatus.ALONE })
        assertEquals(2, c.silent.size)
        assertTrue(c.letters.getValue(com.aksharlens.core.contracts.Lang.ENGLISH).count { it.band != null } >= 10)
        assertTrue(f.skills.all { s -> s.history.all { it.atMs <= now } })
    }

    @Test fun justAfterMidnightNothingIsInTheFuture() {
        val now = 20441L * SkillRules.DAY_MS + 60_000L // one minute into the day
        val f = DemoPractice.build(now)
        assertTrue(f.skills.all { s -> s.history.all { it.atMs <= now } && s.lastMs <= now })
    }
}
