package com.aksharlens.ui.stars

import org.junit.Assert.assertEquals
import org.junit.Test

class StarPathTest {
    @Test fun oneStarPerPracticeDayThenAFreshPath() {
        assertEquals(0, StarPath.lit(0))
        assertEquals(1, StarPath.lit(1))
        assertEquals(12, StarPath.lit(12))
        assertEquals(1, StarPath.lit(13))
        assertEquals(StarPath.STARS, StarPath.points.size)
    }
}
