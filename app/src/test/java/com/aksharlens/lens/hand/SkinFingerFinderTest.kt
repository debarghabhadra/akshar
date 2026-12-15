package com.aksharlens.lens.hand

import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.fakes.DemoPage
import com.aksharlens.lens.dwell.StableDwellDetector
import com.aksharlens.lens.pipeline.LensPipeline
import com.aksharlens.lens.tracking.AboveFingerWordLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * The colour-based backup fingertip: a finger coming in from the bottom edge (palm out of view,
 * which MediaPipe cannot see) on a printed page, in several skin tones and lights.
 */
class SkinFingerFinderTest {
    private val w = 120
    private val h = 160

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** A page: off-white paper, dark text lines, a blue band; optional brown picture blob. */
    private fun page(light: Float = 1f, picture: Pair<Int, Int>? = null, seed: Int = 1): IntArray {
        val rnd = Random(seed)
        return IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val noise = rnd.nextInt(-8, 9)
            var c = Triple(238 + noise, 236 + noise, 228 + noise)
            if (y % 12 in 5..7 && x in 8..110 && rnd.nextFloat() < 0.6f) c = Triple(40, 40, 50)
            if (y in 130..136) c = Triple(40, 110, 200)
            if (picture != null && hypot((x - picture.first).toFloat(), (y - picture.second).toFloat()) < 9f) c = Triple(200, 140, 110)
            rgb((c.first * light).toInt(), (c.second * light).toInt(), (c.third * light).toInt())
        }
    }

    /** Paints a finger from the bottom edge up to [tip] (normalised), [tone] its colour, darker toward the hand. */
    private fun finger(px: IntArray, tip: NPoint, tone: Triple<Int, Int, Int>, light: Float = 1f, widthN: Float = 0.11f) {
        val tx = tip.x * w; val ty = tip.y * h
        val half = widthN * w / 2f
        for (y in 0 until h) for (x in 0 until w) {
            if (y < ty) {
                // Rounded tip.
                if (hypot(x - tx, (y - ty) * 1.2f) > half) continue
            } else {
                // The finger leans a little as it goes down to the hand.
                val cx = tx + (y - ty) * 0.15f
                val hw = half + (y - ty) * 0.08f
                if (abs(x - cx) > hw) continue
            }
            val shade = (1f - 0.35f * ((y - ty).coerceAtLeast(0f) / (h - ty))) * light
            px[y * w + x] = rgb((tone.first * shade).toInt(), (tone.second * shade).toInt(), (tone.third * shade).toInt())
        }
    }

    private val tones = mapOf(
        "light" to Triple(228, 185, 160),
        "wheat" to Triple(205, 150, 115),
        "brown" to Triple(165, 110, 80),
        "dark brown" to Triple(120, 80, 58),
    )

    @Test fun findsTheTipInEverySkinToneAndLight() {
        val finder = SkinFingerFinder()
        for ((name, tone) in tones) for (light in listOf(1f, 0.75f, 0.55f)) {
            val px = page(light)
            val tip = NPoint(0.45f, 0.55f)
            finger(px, tip, tone, light)
            val found = finder.find(w, h, px)
            assertNotNull("$name at light $light", found)
            assertEquals("$name x at light $light", tip.x, found!!.x, 0.03f)
            assertTrue("$name y at light $light: ${found.y}", found.y in tip.y - 0.09f..tip.y + 0.01f)
        }
    }

    @Test fun noFingerNoTip() {
        val finder = SkinFingerFinder()
        assertNull(finder.find(w, h, page()))
        // A brown picture in the middle of the page is not a finger (it does not come from an edge).
        assertNull(finder.find(w, h, page(picture = 60 to 60)))
    }

    @Test fun aPictureAtTheEdgeIsStoppedBecauseItNeverMoves() {
        val finder = SkinFingerFinder()
        val gate = MotionGate()
        val px = page()
        finger(px, NPoint(0.8f, 0.85f), Triple(200, 140, 110), widthN = 0.2f) // a still brown shape at the bottom
        var passed = 0
        for (t in 0L..6_000L step 100) if (gate.accept(finder.find(w, h, px), t) != null) passed++
        assertEquals(0, passed)
    }

    @Test fun aMovingFingerPassesTheGateAndStaysWhileItRests() {
        val gate = MotionGate()
        var t = 0L
        // Comes in from the bottom over half a second...
        for (k in 0..5) { gate.accept(NPoint(0.45f, 0.95f - k * 0.08f), t); t += 100 }
        // ...then rests on a word for two seconds.
        for (k in 0..20) { assertNotNull("resting at $t", gate.accept(NPoint(0.45f, 0.55f), t)); t += 100 }
    }

    @Test fun endToEndAFingerOnlyPictureReadsTheWordAboveTheTip() {
        // The page from the demo, a finger resting just under word 2 of line 2, no MediaPipe at all.
        val page = DemoPage.page
        val target = page.lines[1].words[2]
        val tipAt = NPoint(target.box.centerX, target.box.bottom + 0.02f)
        val pipeline = LensPipeline(AboveFingerWordLocator(), StableDwellDetector())
        pipeline.setPage(page)
        val finder = SkinFingerFinder()
        val gate = MotionGate()
        var event: DwellEvent? = null
        var t = 0L
        // Finger slides up from the bottom, then rests.
        val path = (0..8).map { k -> NPoint(tipAt.x, 0.95f - (0.95f - tipAt.y) * k / 8f) } + List(60) { tipAt }
        for (p in path) {
            val px = page()
            finger(px, p, tones.getValue("wheat"))
            val tip = gate.accept(finder.find(w, h, px), t)
            val e = pipeline.onFinger(tip?.let { FingerTip(it, 0.5f, t) }, t)
            if (e is DwellEvent.Completed && event == null) event = e
            t += 33
        }
        assertTrue("dwell completed: $event", event is DwellEvent.Completed)
        assertEquals(target.text, (event as DwellEvent.Completed).word.text)
    }
}
