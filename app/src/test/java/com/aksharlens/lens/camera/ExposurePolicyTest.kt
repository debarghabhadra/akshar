package com.aksharlens.lens.camera

import com.aksharlens.lens.camera.ExposurePolicy.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExposurePolicyTest {
    private fun run(p: ExposurePolicy, luma: Float, page: Boolean, from: Long, to: Long, step: Long = 33): List<Action> {
        val out = ArrayList<Action>()
        var t = from
        while (t <= to) {
            p.onFrame(luma, page, t)?.let { out += it }
            t += step
        }
        return out
    }

    @Test fun brightensStepByStepInDimLightAndStopsAtTheTop() {
        val p = ExposurePolicy(-2..2)
        val actions = run(p, luma = 30f, page = false, from = 0, to = 5_000)
        assertEquals(listOf(Action.Compensate(1), Action.Compensate(2)), actions)
        assertEquals(2, p.index)
    }

    @Test fun waitsForAutoExposureBetweenSteps() {
        val p = ExposurePolicy(0..4)
        val actions = run(p, luma = 30f, page = false, from = 0, to = 1_000)
        assertEquals(listOf(Action.Compensate(1), Action.Compensate(2)), actions) // at 0 and ~700 ms
    }

    @Test fun normalLightChangesNothing() {
        val p = ExposurePolicy(-2..2)
        assertTrue(run(p, luma = 110f, page = false, from = 0, to = 5_000).isEmpty())
    }

    @Test fun stepsBackDownWhenItGetsBright() {
        val p = ExposurePolicy(-2..2)
        run(p, luma = 30f, page = false, from = 0, to = 2_000)
        val down = run(p, luma = 220f, page = false, from = 2_100, to = 6_000)
        assertEquals(listOf(Action.Compensate(1), Action.Compensate(0)), down)
        assertEquals(0, p.index) // never darker than the camera's own choice
    }

    @Test fun locksOnceThePageIsTrackedForAMoment() {
        val p = ExposurePolicy(-2..2)
        assertNull(p.onFrame(110f, true, 0))
        assertNull(p.onFrame(110f, true, 500))
        assertEquals(Action.Lock, p.onFrame(110f, true, 800))
        assertNull(p.onFrame(110f, true, 900))
        assertTrue(p.locked)
    }

    @Test fun aBriefPageDoesNotLock() {
        val p = ExposurePolicy(-2..2)
        p.onFrame(110f, true, 0)
        p.onFrame(110f, false, 400)
        assertNull(p.onFrame(110f, true, 500))
        assertNull(p.onFrame(110f, true, 1_000)) // the clock restarted at 500
        assertEquals(Action.Lock, p.onFrame(110f, true, 1_300))
    }

    @Test fun lockedExposureIgnoresTheHandDarkeningTheFrame() {
        val p = ExposurePolicy(-2..2)
        run(p, luma = 110f, page = true, from = 0, to = 1_000)
        assertTrue(run(p, luma = 40f, page = true, from = 1_033, to = 4_000).isEmpty())
    }

    @Test fun unlocksWhenThePageIsLost() {
        val p = ExposurePolicy(-2..2)
        run(p, luma = 110f, page = true, from = 0, to = 1_000)
        assertEquals(Action.Unlock, p.onFrame(110f, false, 1_100))
        assertFalse(p.locked)
    }

    @Test fun resetUnlocksAndDropsTheBoost() {
        val p = ExposurePolicy(-2..2)
        run(p, luma = 30f, page = false, from = 0, to = 1_000)
        run(p, luma = 60f, page = true, from = 1_033, to = 2_500)
        assertEquals(listOf(Action.Unlock, Action.Compensate(0)), p.reset(3_000))
        assertTrue(p.reset(3_100).isEmpty())
    }

    @Test fun cameraWithoutCompensationOnlyLocks() {
        val p = ExposurePolicy(0..0)
        assertTrue(run(p, luma = 20f, page = false, from = 0, to = 3_000).isEmpty())
        assertEquals(listOf(Action.Lock), run(p, luma = 20f, page = true, from = 3_033, to = 4_000))
    }
}
