package com.aksharlens.ui

import com.aksharlens.ui.parent.ParentGate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentGateTest {
    @Test fun sumIsAlwaysTwoDigits() {
        val g = ParentGate(Random(1))
        repeat(500) {
            assertTrue("${g.a}+${g.b}", g.a + g.b in 11..18)
            g.press(0); g.press(0) // miss -> new sum
        }
    }

    @Test fun rightAnswerOpens() {
        val g = ParentGate(Random(7))
        val sum = g.a + g.b
        assertFalse(g.press(sum / 10))
        assertTrue(g.press(sum % 10))
    }

    @Test fun missGivesNewQuestionAndClears() {
        val g = ParentGate(Random(3))
        val wrong = (g.a + g.b + 1).let { if (it > 99) 10 else it }
        g.press(wrong / 10); g.press(wrong % 10)
        assertEquals("", g.typed)
        assertEquals(1, g.misses)
    }

    @Test fun backspaceRemovesADigit() {
        val g = ParentGate(Random(5))
        g.press(1); g.backspace()
        assertEquals("", g.typed)
    }

    @Test fun randomTappingRarelyOpens() {
        val g = ParentGate(Random(11))
        val taps = Random(99)
        var opened = 0
        repeat(10_000) { if (g.press(taps.nextInt(10))) opened++ }
        // 5,000 two-digit tries; chance per try is 1/100.
        assertTrue("opened $opened times", opened < 100)
    }
}
