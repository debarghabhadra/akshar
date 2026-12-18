package com.aksharlens.data.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WayUpTest {
    @Test
    fun clearWordsBeatManyUnsureOnes() {
        val upright = listOf(4 to 0.9, 5 to 0.8, 2 to 0.95)
        val upsideDown = listOf(2 to 0.3, 1 to 0.2, 3 to 0.4, 2 to 0.35, 6 to 0.5)
        assertTrue(WayUp.confidence(upright) > WayUp.confidence(upsideDown))
    }

    @Test
    fun nothingReadScoresZero() = assertEquals(0.0, WayUp.confidence(emptyList()), 0.0)
}
