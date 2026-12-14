package com.aksharlens.lens

import com.aksharlens.core.contracts.DwellDetector
import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.fakes.DemoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TRACK A placeholder test. Replace/extend with StableDwellDetector tests (docs/TESTING.md §1.3).
 */
class DwellPlaceholderTest {
    private val word = DemoPage.kitaab
    private fun tip(t: Long) = FingerTip(NPoint(word.box.centerX, word.box.bottom + 0.03f), 0.9f, t)

    @Test
    fun completesAfterDwellTime() {
        val d = LensModule.dwellDetector()
        assertEquals(DwellDetector.DEFAULT_DWELL_MS, d.dwellMs)
        val events = (0L..2_000L step 50).mapNotNull { d.onSample(word, tip(it), it) }
        assertTrue(events.first() is DwellEvent.Started)
        assertEquals(1, events.count { it is DwellEvent.Completed })
    }

    @Test
    fun locatorPicksWordAboveFinger() {
        val found = LensModule.wordLocator().wordAbove(tip(0).position, DemoPage.page)
        assertNotNull(found)
        assertEquals("किताब", found!!.text)
    }
}
