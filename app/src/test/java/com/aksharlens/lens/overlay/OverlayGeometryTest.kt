package com.aksharlens.lens.overlay

import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.NRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayGeometryTest {
    private val eps = 0.01f

    @Test
    fun sameAspectMapsStraight() {
        val m = ImageToViewMapper(960f, 1280f, 1080f, 1440f)
        val p = m.map(NPoint(0.5f, 0.25f))
        assertEquals(540f, p.x, eps)
        assertEquals(360f, p.y, eps)
    }

    @Test
    fun tallerViewCropsTheSides() {
        // 3:4 image into a 9:19.5 phone view: scale by height, crop left/right.
        val m = ImageToViewMapper(960f, 1280f, 1080f, 2340f)
        val scale = 2340f / 1280f
        val offX = (1080f - 960f * scale) / 2f
        assertTrue(offX < 0)
        val p = m.map(NPoint(0f, 0f))
        assertEquals(offX, p.x, eps)
        assertEquals(0f, p.y, eps)
        val c = m.map(NPoint(0.5f, 0.5f))
        assertEquals(540f, c.x, eps)
        assertEquals(1170f, c.y, eps)
    }

    @Test
    fun unmapIsTheInverse() {
        val m = ImageToViewMapper(960f, 1280f, 1080f, 2340f)
        val p = NPoint(0.31f, 0.77f)
        val v = m.map(p)
        val back = m.unmap(v.x, v.y)
        assertEquals(p.x, back.x, 1e-4f)
        assertEquals(p.y, back.y, 1e-4f)
    }

    @Test
    fun rectMapsBothCorners() {
        val m = ImageToViewMapper(100f, 100f, 200f, 200f)
        val r = m.map(NRect(0.1f, 0.2f, 0.3f, 0.4f))
        assertEquals(20f, r.left, eps)
        assertEquals(40f, r.top, eps)
        assertEquals(60f, r.right, eps)
        assertEquals(80f, r.bottom, eps)
    }

    @Test
    fun popoverSitsAboveTheWordAndCentred() {
        val p = PopoverPlacement.place(PxRect(400f, 800f, 600f, 850f), 300f, 200f, 1080f, 2000f, gap = 10f, margin = 16f)
        assertEquals(350f, p.x, eps)
        assertEquals(590f, p.y, eps)
    }

    @Test
    fun popoverIsKeptOnScreenAtTheEdges() {
        val left = PopoverPlacement.place(PxRect(0f, 800f, 40f, 850f), 300f, 200f, 1080f, 2000f, 10f, 16f)
        assertEquals(16f, left.x, eps)
        val right = PopoverPlacement.place(PxRect(1040f, 800f, 1080f, 850f), 300f, 200f, 1080f, 2000f, 10f, 16f)
        assertEquals(1080f - 300f - 16f, right.x, eps)
    }

    @Test
    fun popoverGoesBelowWhenNoRoomAboveOrBeside() {
        // A wide card (no room beside the word) and no finger in view.
        val p = PopoverPlacement.place(PxRect(400f, 100f, 600f, 150f), 900f, 200f, 1080f, 2000f, 10f, 16f, topInset = 80f)
        assertEquals(160f, p.y, eps)
    }

    @Test
    fun popoverGoesBesideTheWordWhenNoRoomAbove() {
        val p = PopoverPlacement.place(PxRect(400f, 100f, 600f, 150f), 300f, 200f, 1080f, 2000f, 10f, 16f, topInset = 80f)
        assertEquals(610f, p.x, eps)
    }

    @Test
    fun popoverNeverCoversTheFinger() {
        // Word near the top, finger just below it: the card may not go below the word.
        val word = PxRect(300f, 150f, 600f, 200f)
        val finger = PxRect(414f, 192f, 486f, 400f)
        val p = PopoverPlacement.place(word, 1000f, 400f, 1080f, 2000f, 10f, 16f, topInset = 120f, avoid = finger)
        val card = PxRect(p.x, p.y, p.x + 1000f, p.y + 400f)
        val overlaps = card.left < finger.right && card.right > finger.left && card.top < finger.bottom && card.bottom > finger.top
        assertEquals(false, overlaps)
        // Room above: the card stays above even with the finger in view.
        val high = PopoverPlacement.place(PxRect(300f, 900f, 600f, 950f), 1000f, 400f, 1080f, 2000f, 10f, 16f, avoid = PxRect(414f, 942f, 486f, 1150f))
        assertEquals(900f - 10f - 400f, high.y, eps)
    }

    @Test
    fun fitKeepsTheWholeImageVisible() {
        val m = ImageToViewMapper(1080f, 1440f, 1080f, 2340f, fill = false)
        val tl = m.map(NPoint(0f, 0f))
        val br = m.map(NPoint(1f, 1f))
        assertEquals(0f, tl.x, eps)
        assertEquals(1080f, br.x, eps)
        assertTrue(tl.y > 0f && br.y < 2340f)
        assertEquals(1170f, m.map(NPoint(0.5f, 0.5f)).y, eps)
    }
}
