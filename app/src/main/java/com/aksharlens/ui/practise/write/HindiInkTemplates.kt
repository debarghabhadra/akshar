package com.aksharlens.ui.practise.write

import com.aksharlens.ui.practise.trace.TraceCard
import com.aksharlens.ui.practise.trace.TraceLetterData
import java.text.Normalizer
import kotlin.math.abs

/**
 * Hand-drawn shapes for Hindi boxes in Write what you hear, from the Letter Trace data
 * (`assets/trace/letters.json`): stroke centre lines, which look much more like a child's
 * handwriting than a thinned printed letter. Pure Kotlin.
 *
 * - A letter or conjunct in the data (क, म, क्ष, …) uses its own strokes.
 * - A consonant with a matra (मा, कि, ते, …) is built from the consonant's strokes plus the matra
 *   strokes of the matching क example (का, कि, के, …). The matra is moved and stretched to fit the
 *   consonant's width, and the head line is stretched over both.
 * - Anything else has no shape here; the recogniser still has the printed letter.
 */
class HindiInkTemplates(letters: Map<String, List<List<Pt>>>, matras: Map<String, List<List<Pt>>>) {
    private val letters = letters.mapKeys { nfc(it.key) }
    private val matras = matras.mapKeys { nfc(it.key) }

    /** Strokes in the data's unit box for [unit]; empty when they cannot be built. */
    fun strokesFor(unit: String): List<List<Pt>> {
        val u = nfc(unit)
        letters[u]?.let { return it }
        matras[u]?.let { return it }
        // Longest consonant (or conjunct) first, so क्षा uses क्ष, not क.
        for (cut in u.length - 1 downTo 1) {
            val base = u.substring(0, cut)
            val rest = u.substring(cut)
            val c = letters[base] ?: continue
            val example = matras[nfc(BASE + rest)]
                ?: matras[nfc(BASE + rest.filter { it !in NASAL })].takeIf { rest.any { it in NASAL } }
                ?: continue
            return compose(c, example).takeIf { it.isNotEmpty() } ?: continue
        }
        return emptyList()
    }

    /** The consonant [c] put in place of क in the matra example [m]. */
    private fun compose(c: List<List<Pt>>, m: List<List<Pt>>): List<List<Pt>> {
        val k = letters[BASE] ?: return emptyList()
        val kBody = k.filterNot { isHeadLine(it, k) }
        if (kBody.isEmpty()) return emptyList()
        // Where क sits in the example: the same strokes, shifted sideways.
        // A matra can have a stroke shaped like one of क's (ि's stem), so the shift must fit all of क.
        val inK = m.mapNotNull { s -> shiftOf(kBody[0], s) }.firstNotNullOfOrNull { dx ->
            m.map { s -> kBody.any { kb -> shiftOf(kb, s)?.let { abs(it - dx) < EPS } == true } }
                .takeIf { flags -> flags.count { it } == kBody.size }
        } ?: return emptyList()
        val kPart = m.filterIndexed { i, _ -> inK[i] }
        val kx0 = kPart.minOf { s -> s.minOf { it.x } }
        val kx1 = kPart.maxOf { s -> s.maxOf { it.x } }

        val cBody = c.filterNot { isHeadLine(it, c) }.ifEmpty { c }
        val cx0 = cBody.minOf { s -> s.minOf { it.x } }
        val cx1 = cBody.maxOf { s -> s.maxOf { it.x } }
        val kw = (kx1 - kx0).coerceAtLeast(EPS)
        val cw = cx1 - cx0
        // Left of क: unchanged; over क: stretched to the consonant's width; right of क: shifted.
        fun mapX(x: Float) = when {
            x <= kx0 -> x
            x >= kx1 -> x + (cw - kw)
            else -> kx0 + (x - kx0) * cw / kw
        }
        val placed = cBody.map { s -> s.map { Pt(it.x - cx0 + kx0, it.y) } }
        val matra = m.filterIndexed { i, _ -> !inK[i] }.map { s -> s.map { Pt(mapX(it.x), it.y) } }
        return placed + matra
    }

    /** The sideways shift that turns [a] into [b], or null when [b] is not [a] moved sideways. */
    private fun shiftOf(a: List<Pt>, b: List<Pt>): Float? {
        if (a.size != b.size) return null
        val dx = b[0].x - a[0].x
        for (i in a.indices) {
            if (abs(b[i].x - a[i].x - dx) > EPS || abs(b[i].y - a[i].y) > EPS) return null
        }
        return dx
    }

    /** The head line (shirorekha): flat, at the top of the letter, and wide. */
    private fun isHeadLine(s: List<Pt>, all: List<List<Pt>>): Boolean {
        val top = all.minOf { st -> st.minOf { it.y } }
        val ys = s.map { it.y }
        val xs = s.map { it.x }
        return ys.max() - ys.min() < 0.02f && abs(ys.average().toFloat() - top) < 0.03f && xs.max() - xs.min() > 0.25f
    }

    companion object {
        private const val BASE = "क"
        private const val EPS = 0.002f
        private val NASAL = setOf('ं', 'ँ')

        fun nfc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)

        /** The trace data's Hindi letters and matra examples. */
        fun fromTraceData(parsed: TraceLetterData.Parsed): HindiInkTemplates {
            fun strokes(c: TraceCard) = c.strokes.map { s -> s.points.map { Pt(it.x, it.y) } }
            return HindiInkTemplates(
                parsed.hindi.associate { it.letter to strokes(it) },
                parsed.matras.associate { it.letter to strokes(it) },
            )
        }
    }
}
