package com.aksharlens.ui.stars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyPlanTest {
    @Test fun everyShapeHasTwelveStarsInTheBox() {
        assertEquals(6, SkyShapes.all.size)
        SkyShapes.all.forEach { s ->
            assertEquals(s.en, SkyShape.STARS, s.stars.size)
            s.stars.forEach { (x, y) -> assertTrue(s.en, x in 0f..SkyShape.WIDTH && y in 0f..SkyShape.HEIGHT) }
            // Every line lights with a star of the picture, so a finished picture is fully drawn.
            s.segments.forEach { assertTrue(s.en, it.litBy in 0 until SkyShape.STARS) }
        }
    }

    @Test fun linesLightOnlyAfterBothEndsAreJoined() {
        val kite = SkyShapes.all[0]
        // With one star, no line yet; with two stars, exactly the first line.
        assertEquals(0, kite.segments.count { it.litBy < 1 })
        assertEquals(1, kite.segments.count { it.litBy < 2 })
        assertEquals(kite.segments.size, kite.segments.count { it.litBy < SkyShape.STARS })
    }

    @Test fun noPracticeMeansAnEmptySky() {
        val p = SkyPlan.of(practiceDays = 0, joinedStars = 0)
        assertEquals(0, p.shapeNumber); assertEquals(0, p.lit)
        assertFalse(p.canJoin); assertFalse(p.done); assertFalse(p.showInProgress)
        assertTrue(p.finished.isEmpty())
    }

    @Test fun aPracticeDayMakesOneStarReady() {
        val p = SkyPlan.of(practiceDays = 3, joinedStars = 2)
        assertTrue(p.canJoin); assertEquals(2, p.lit); assertTrue(p.showInProgress)
        val q = SkyPlan.of(practiceDays = 3, joinedStars = 3)
        assertFalse(q.canJoin); assertEquals(3, q.lit)
    }

    @Test fun aFinishedPictureStaysUntilTheNextStarIsReady() {
        val done = SkyPlan.of(practiceDays = 12, joinedStars = 12)
        assertTrue(done.done); assertEquals(0, done.shapeNumber); assertEquals(listOf(0), done.finished)
        val next = SkyPlan.of(practiceDays = 13, joinedStars = 12)
        assertFalse(next.done); assertEquals(1, next.shapeNumber); assertEquals(0, next.lit); assertTrue(next.canJoin)
        assertEquals("Fish", next.shape.en)
    }

    @Test fun shapesTakeTurnsAndNothingIsLost() {
        val p = SkyPlan.of(practiceDays = 80, joinedStars = 75)
        assertEquals(6, p.shapeNumber); assertEquals("Kite", p.shape.en); assertEquals(3, p.lit)
        assertEquals((0 until 6).toList(), p.finished)
        // Stored stars beyond the practice days (after a reset) are never shown.
        assertEquals(2, SkyPlan.of(practiceDays = 2, joinedStars = 9).lit)
    }
}
