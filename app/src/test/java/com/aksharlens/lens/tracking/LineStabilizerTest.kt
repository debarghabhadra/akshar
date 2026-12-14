package com.aksharlens.lens.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class LineStabilizerTest {
    @Test
    fun firstLineShowsImmediately() {
        val s = LineStabilizer(150)
        assertEquals(2, s.update(2, 0))
    }

    @Test
    fun newLineOnlyAfterHoldTime() {
        val s = LineStabilizer(150)
        s.update(1, 0)
        assertEquals(1, s.update(2, 50))
        assertEquals(1, s.update(2, 150))
        assertEquals(2, s.update(2, 200))
    }

    @Test
    fun briefFlickerIsIgnored() {
        val s = LineStabilizer(150)
        s.update(1, 0)
        s.update(2, 50)
        assertEquals(1, s.update(1, 100))
        assertEquals(1, s.update(2, 130))
        assertEquals(1, s.update(2, 250))
        assertEquals(2, s.update(2, 300))
    }

    @Test
    fun losingTheLineAlsoWaits() {
        val s = LineStabilizer(150)
        s.update(1, 0)
        assertEquals(1, s.update(null, 50))
        assertEquals(null, s.update(null, 210))
        assertEquals(3, s.update(3, 220)) // nothing shown: next line appears at once
    }
}
