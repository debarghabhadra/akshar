package com.aksharlens.lens.hand

import com.aksharlens.core.contracts.NPoint

/**
 * Backup fingertip finder for when MediaPipe sees no hand (RISKS R4). With the phone on a stand
 * over the page, often only a finger and part of the hand enter the picture from the bottom, and
 * the palm detector then finds nothing. Here, skin-coloured pixels that reach into the picture
 * from an edge are taken as the finger, and its far end as the tip.
 *
 * Pure Kotlin on a small upright ARGB frame. Cheap enough for every frame.
 */
class SkinFingerFinder(
    private val minArea: Float = 0.004f,   // share of the frame: smaller blobs are noise
    private val maxArea: Float = 0.45f,    // larger: the page itself is skin-coloured (bad light)
    private val minReach: Float = 0.08f,   // the finger must reach this far in from its edge
) {
    /** Normalised fingertip, or null when no finger-like blob touches an edge. */
    fun find(width: Int, height: Int, argb: IntArray): NPoint? {
        val n = width * height
        if (n == 0 || argb.size < n) return null
        // Close small gaps (shadows across the finger, nail, knuckle lines) before grouping.
        val skin = dilate(BooleanArray(n) { isSkin(argb[it]) }, width, height, maxOf(1, width / 80))
        val seen = BooleanArray(n)
        val queue = IntArray(n)
        var best: Blob? = null
        for (start in 0 until n) {
            if (!skin[start] || seen[start]) continue
            // Flood fill one blob.
            var head = 0
            var tail = 0
            queue[tail++] = start
            seen[start] = true
            var bottom = 0; var top = 0; var left = 0; var right = 0
            while (head < tail) {
                val i = queue[head++]
                val x = i % width
                val y = i / width
                // "At the edge" includes a thin margin: the hand near the frame edge is often in shadow.
                if (y >= height - 1 - edgeBand(height)) bottom++
                if (y <= edgeBand(height)) top++
                if (x <= edgeBand(width)) left++
                if (x >= width - 1 - edgeBand(width)) right++
                if (x > 0) tail = push(i - 1, skin, seen, queue, tail)
                if (x < width - 1) tail = push(i + 1, skin, seen, queue, tail)
                if (y > 0) tail = push(i - width, skin, seen, queue, tail)
                if (y < height - 1) tail = push(i + width, skin, seen, queue, tail)
            }
            val area = tail.toFloat() / n
            if (area < minArea || area > maxArea) continue
            val edge = maxOf(bottom, top, left, right)
            if (edge == 0) continue // must come in from an edge, like a hand does
            val side = when (edge) { bottom -> Side.BOTTOM; left -> Side.LEFT; right -> Side.RIGHT; else -> Side.TOP }
            val blob = Blob(queue.copyOf(tail), side)
            if (best == null || blob.pixels.size > best.pixels.size) best = blob
        }
        val b = best ?: return null
        return tipOf(b, width, height)
    }

    private fun tipOf(b: Blob, width: Int, height: Int): NPoint? {
        // Distance in from the entry edge; the tip is the far end (averaged over its last rows).
        fun depth(i: Int): Int {
            val x = i % width
            val y = i / width
            return when (b.side) {
                Side.BOTTOM -> height - 1 - y
                Side.TOP -> y
                Side.LEFT -> x
                Side.RIGHT -> width - 1 - x
            }
        }
        var maxDepth = 0
        for (i in b.pixels) maxDepth = maxOf(maxDepth, depth(i))
        val span = if (b.side == Side.BOTTOM || b.side == Side.TOP) height else width
        if (maxDepth < minReach * span) return null
        val band = maxOf(1, span / 60)
        var sx = 0f; var sy = 0f; var c = 0
        for (i in b.pixels) {
            if (depth(i) >= maxDepth - band) {
                sx += i % width; sy += i / width; c++
            }
        }
        if (c == 0) return null
        return NPoint((sx / c + 0.5f) / width, (sy / c + 0.5f) / height)
    }

    private fun edgeBand(size: Int) = size / 15

    private fun dilate(m: BooleanArray, w: Int, h: Int, r: Int): BooleanArray {
        // Separable: rows then columns.
        val a = BooleanArray(m.size)
        for (y in 0 until h) {
            var last = -10_000
            for (x in 0 until w) { if (m[y * w + x]) last = x; if (x - last <= r) a[y * w + x] = true }
            last = 10_000
            for (x in w - 1 downTo 0) { if (m[y * w + x]) last = x; if (last - x <= r) a[y * w + x] = true }
        }
        val out = BooleanArray(m.size)
        for (x in 0 until w) {
            var last = -10_000
            for (y in 0 until h) { if (a[y * w + x]) last = y; if (y - last <= r) out[y * w + x] = true }
            last = 10_000
            for (y in h - 1 downTo 0) { if (a[y * w + x]) last = y; if (last - y <= r) out[y * w + x] = true }
        }
        return out
    }

    private fun push(j: Int, skin: BooleanArray, seen: BooleanArray, queue: IntArray, tail: Int): Int {
        if (!skin[j] || seen[j]) return tail
        seen[j] = true
        queue[tail] = j
        return tail + 1
    }

    private enum class Side { BOTTOM, TOP, LEFT, RIGHT }
    private class Blob(val pixels: IntArray, val side: Side)

    companion object {
        /** Classic YCrCb skin range, widened a little for Indian skin tones under indoor light. */
        fun isSkin(argb: Int): Boolean {
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            if (y < 25f || y > 240f) return false
            val cr = 128f + 0.5f * r - 0.4187f * g - 0.0813f * b
            val cb = 128f - 0.1687f * r - 0.3313f * g + 0.5f * b
            return cr in 136f..178f && cb in 77f..127f && r > g && r > b
        }
    }
}

/**
 * Lets a backup fingertip through only if it has moved recently. A skin-coloured picture on
 * the page never moves; a child's finger always arrives from somewhere.
 */
class MotionGate(private val windowMs: Long = 4_000L, private val minMove: Float = 0.04f) {
    private val history = ArrayDeque<Pair<Long, NPoint>>()
    private var lastMovedMs = Long.MIN_VALUE / 2

    fun accept(tip: NPoint?, nowMs: Long): NPoint? {
        if (tip == null) {
            history.clear()
            return null
        }
        while (history.isNotEmpty() && nowMs - history.first().first > windowMs) history.removeFirst()
        if (history.any { dist(it.second, tip) > minMove }) lastMovedMs = nowMs
        history.addLast(nowMs to tip)
        return if (nowMs - lastMovedMs <= windowMs) tip else null
    }

    private fun dist(a: NPoint, b: NPoint): Float = kotlin.math.hypot(a.x - b.x, a.y - b.y)
}
