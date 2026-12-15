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
    data class Template(val points: List<Pt>, val aspect: Float, val personal: Boolean = false, val length: Float = Float.NaN) {
        companion object {
            fun fromStrokes(strokes: List<List<Pt>>, personal: Boolean = false): Template {
                val (pts, aspect) = Ink.normalise(Ink.resample(strokes))
                return Template(pts, aspect, personal, Ink.normalisedLength(strokes))
            }
            fun fromPoints(points: List<Pt>, length: Float = Float.NaN): Template {
                val (pts, aspect) = Ink.normalise(points)
                return Template(pts, aspect, length = length)
            }
        }
    }

    data class Result(val best: String?, val second: String?, val bestScore: Float, val secondScore: Float, val sure: Boolean)

    data class Config(
        val maxScore: Float = 0.16f,    // above this nothing is close enough
        val minMargin: Float = 0.12f,   // (second - best) / second below this = not sure
        val aspectWeight: Float = 0.05f,
        val lengthWeight: Float = 0.06f, // a scribble has far more ink than any letter
        val personalBonus: Float = 0.9f, // the child's own letters count a little more
        val benefitOfDoubt: Float = 1.08f, // the expected letter wins when within 8 % of the best
    )

    var config = Config()

    fun score(input: Template, t: Template): Float {
        val chamfer = 0.5f * (Ink.meanNearest(input.points, t.points) + Ink.meanNearest(t.points, input.points))
        val aspect = abs(ln(input.aspect.coerceIn(0.05f, 20f) / t.aspect.coerceIn(0.05f, 20f)))
        val length = if (input.length.isNaN() || t.length.isNaN()) 0f else abs(ln(input.length.coerceAtLeast(0.1f) / t.length.coerceAtLeast(0.1f)))
        val s = chamfer + config.aspectWeight * aspect + config.lengthWeight * length
        return if (t.personal) s * config.personalBonus else s
    }

    /**
     * Reads one box. [candidates] limits the choice (null = every template). [expected] is the
     * letter the child meant: it wins a near tie, so a fair try is not counted as a swap.
     */
    fun recognise(strokes: List<List<Pt>>, candidates: Collection<String>? = null, expected: String? = null): Result {
        if (strokes.sumOf { it.size } < 2) return Result(null, null, 1f, 1f, false)
        val input = Template.fromStrokes(strokes)
        val keys = candidates?.filter { it in templates } ?: templates.keys
        val scored = keys.map { k -> k to templates.getValue(k).minOf { score(input, it) } }.sortedBy { it.second }
        if (scored.isEmpty()) return Result(null, null, 1f, 1f, false)
        var best = scored[0]
        var rest = scored.drop(1)
        if (expected != null && best.first != expected) {
            scored.firstOrNull { it.first == expected }?.let { e ->
                if (e.second <= best.second * config.benefitOfDoubt) {
                    rest = scored.filter { it.first != expected }
                    best = e
                }
            }
        }
        val second = rest.firstOrNull()
        val margin = if (second == null) 1f else (second.second - best.second) / second.second.coerceAtLeast(1e-4f)
        val sure = best.second <= config.maxScore && (margin >= config.minMargin || best.first == expected)
        return Result(best.first, second?.first, best.second, second?.second ?: 1f, sure)
    }

    /** A copy that also knows these extra templates (fonts, the child's own letters). */
    fun with(extra: Map<String, List<Template>>): HandwritingRecognizer {
        val merged = templates.toMutableMap()
        extra.forEach { (k, v) -> merged[k] = merged[k].orEmpty() + v }
        return HandwritingRecognizer(merged).also { it.config = config }
    }

    val letters: Set<String> get() = templates.keys
}
