package com.aksharlens.ui.practise.write

import kotlin.math.abs
import kotlin.math.ln

/**
 * On-device letter recogniser for Write what you hear (plan W6). No model download and no new
 * library: each written box is resampled, fitted into a unit box and compared with templates by
 * symmetric nearest-point distance (chamfer), plus a small penalty when the ink's shape
 * (tall / wide) differs.
 *
 * Templates come from the stroke guides, from the bundled fonts (thinned), and from this
 * child's own earlier letters ([PersonalInk]), so it gets closer to their handwriting over time.
 *
 * It never guesses: when the best two candidates are too close, or nothing is close at all,
 * the result is "not sure" and nothing is recorded.
 */
class HandwritingRecognizer(private val templates: Map<String, List<Template>>) {

    /** A normalised template: points in the unit box plus its width / height. */
    /** [length] = ink length in unit-box widths (NaN = unknown, e.g. a font skeleton). */
    /** [dots] = separate dots (i, j, nukta…); -1 = unknown, e.g. a font skeleton. */
    data class Template(val points: List<Pt>, val aspect: Float, val personal: Boolean = false, val length: Float = Float.NaN, val dots: Int = -1) {
        companion object {
            fun fromStrokes(strokes: List<List<Pt>>, personal: Boolean = false): Template {
                // A dot is a dot however it was drawn (tap, dash, little circle): see Ink.dotsToPoints.
                val dotted = Ink.dotsToPoints(strokes)
                val (pts, aspect) = Ink.normalise(Ink.resample(dotted))
                return Template(pts, aspect, personal, Ink.normalisedLength(dotted), dots = Ink.dotCount(strokes))
            }
            /**
             * The shape plus copies leaning right and left, as children's letters often do.
             * Measured on wobbly a–z: more letters read, and b/d, p/q swaps are still caught.
             */
            fun withSlants(strokes: List<List<Pt>>): List<Template> = SLANTS.map { k ->
                fromStrokes(if (k == 0f) strokes else strokes.map { s -> s.map { Pt(it.x - (it.y - 0.5f) * k, it.y) } })
            }

            /** Horizontal lean per unit of height: upright, right, left. */
            val SLANTS = listOf(0f, 0.2f, -0.15f)

            fun fromPoints(points: List<Pt>, length: Float = Float.NaN): Template {
                val (pts, aspect) = Ink.normalise(points)
                return Template(pts, aspect, length = length)
            }
        }
    }

    /** [sure]: count this reading. [clear]: also safe to learn the child's handwriting from it. */
    data class Result(val best: String?, val second: String?, val bestScore: Float, val secondScore: Float, val sure: Boolean, val clear: Boolean = sure)

    data class Config(
        val maxScore: Float = 0.16f,    // above this nothing is close enough
        val minMargin: Float = 0.12f,   // (second - best) / second below this = not sure
        val aspectWeight: Float = 0.05f,
        val lengthWeight: Float = 0.06f, // a scribble has far more ink than any letter
        val personalBonus: Float = 0.9f, // the child's own letters count a little more
        val benefitOfDoubt: Float = 1.08f, // the expected letter wins when within 8 % of the best
        val strongMargin: Float = 0.4f, // a non-look-alike letter must be this much closer to count
        // The meant letter wins a near tie only when it is itself a good match. Above this a near
        // tie is "not sure", so a wavy line or zigzag no longer passes as the meant letter.
        val doubtMax: Float = 0.10f,
        val dotWeight: Float = 0.06f,
    )

    var config = Config()

    fun score(input: Template, t: Template): Float {
        val chamfer = 0.5f * (Ink.meanNearest(input.points, t.points) + Ink.meanNearest(t.points, input.points))
        val aspect = abs(ln(input.aspect.coerceIn(0.05f, 20f) / t.aspect.coerceIn(0.05f, 20f)))
        val length = if (input.length.isNaN() || t.length.isNaN()) 0f else abs(ln(input.length.coerceAtLeast(0.1f) / t.length.coerceAtLeast(0.1f)))
        // A dot is easy to see and tells i from l, j from a hook: a missing or extra dot costs.
        val dots = if (input.dots < 0 || t.dots < 0) 0f else kotlin.math.abs(input.dots - t.dots).toFloat()
        val s = chamfer + config.aspectWeight * aspect + config.lengthWeight * length + config.dotWeight * dots
        return if (t.personal) s * config.personalBonus else s
    }

    /**
     * Reads one box. [candidates] limits the choice (null = every template). [expected] is the
     * letter the child meant: it wins a near tie when it is itself a good match ([Config.doubtMax]),
     * so a fair try is not counted as a swap; another letter is reported only when it is clearly
     * closer. A near tie with a poor match is not sure, so gibberish is not given the benefit.
     */
    fun recognise(strokes: List<List<Pt>>, candidates: Collection<String>? = null, expected: String? = null): Result {
        if (strokes.sumOf { it.size } < 2) return Result(null, null, 1f, 1f, false)
        val input = Template.fromStrokes(strokes)
        val keys = candidates?.filter { it in templates } ?: templates.keys
        val scored = keys.map { k -> k to templates.getValue(k).minOf { score(input, it) } }.sortedBy { it.second }
        if (scored.isEmpty()) return Result(null, null, 1f, 1f, false)
        val best = scored[0]
        val e = expected?.let { x -> scored.firstOrNull { it.first == x } }
        if (e != null && best.first != expected) {
            // Something else looks closer. Only say so when it is clearly closer than the letter
            // the child meant; a near tie goes to the meant letter when it is a good match (but is
            // not learned from).
            val margin = (e.second - best.second) / e.second.coerceAtLeast(1e-4f)
            // Children's handwriting often looks a bit like some other letter. That only counts
            // when it is a classic swap (b/d, p/q, …), when the meant letter isn't close at all,
            // or when the other letter is far closer; otherwise the meant letter is read.
            // Hindi keeps the plain rule: a left-out or different matra must still show.
            val swap = com.aksharlens.data.progress.Lookalikes.map[expected] == best.first || expected.any { it in 'ऀ'..'ॿ' }
            val clearlyOther = best.second <= config.maxScore &&
                margin >= config.minMargin &&
                e.second > best.second * config.benefitOfDoubt &&
                (swap || e.second > config.maxScore || margin >= config.strongMargin)
            return if (clearlyOther) Result(best.first, e.first, best.second, e.second, sure = true)
            else Result(e.first, best.first, e.second, best.second, sure = e.second <= config.doubtMax, clear = false)
        }
        val second = scored.getOrNull(1)
        val margin = if (second == null) 1f else (second.second - best.second) / second.second.coerceAtLeast(1e-4f)
        val clear = best.second <= config.maxScore && margin >= config.minMargin
        // The letter the child meant, close enough: it counts even when another letter is near.
        val sure = clear || (best.first == expected && best.second <= config.maxScore)
        return Result(best.first, second?.first, best.second, second?.second ?: 1f, sure, clear)
    }

    /** The best score of [strokes] against any of [candidates] (lower is closer; 1 = nothing to compare). */
    fun closest(strokes: List<List<Pt>>, candidates: Collection<String>): Float {
        if (strokes.sumOf { it.size } < 2) return 1f
        val input = Template.fromStrokes(strokes)
        return candidates.mapNotNull { templates[it] }.flatten().minOfOrNull { score(input, it) } ?: 1f
    }

    /** A copy that also knows these extra templates (fonts, the child's own letters). */
    fun with(extra: Map<String, List<Template>>): HandwritingRecognizer {
        val merged = templates.toMutableMap()
        extra.forEach { (k, v) -> merged[k] = merged[k].orEmpty() + v }
        return HandwritingRecognizer(merged).also { it.config = config }
    }

    val letters: Set<String> get() = templates.keys
}
