package com.aksharlens.ui.practise.trace

import com.aksharlens.core.contracts.Lang

/**
 * Extra Letter Trace sets from the "hindi-letter-tracing" data, bundled as
 * `assets/trace/letters.json` (format `akshar-trace-letters-v1`, built by
 * `tools/build_trace_letters.py`). Pure Kotlin.
 *
 * Three sets: the Hindi letters (vowels, consonants, conjuncts, flaps, juktakhor), the
 * ready-made matra syllables (का, कि, …) and English capitals A–Z. Each card is drawn from its
 * stroke centre lines as a track, like a–z. Only finger movement inside that drawn track counts:
 * the finger band ([BAND]) is the track's half-width ([STROKE_WIDTH] / 2) plus a little
 * fingertip slack, and [StrokeFollower] does the rest (forward only, scribble guard, shape check).
 */
object TraceLetterData {
    const val FORMAT = "akshar-trace-letters-v1"
    const val ASSET = "trace/letters.json"

    /** Width of the drawn track, in box units (the same as a–z's default). */
    const val STROKE_WIDTH = 0.11f

    /** Finger band each side of the stroke: the drawn half-width (0.055) plus fingertip slack. */
    const val BAND = 0.06f

    data class Parsed(val hindi: List<TraceCard>, val matras: List<TraceCard>, val capitals: List<TraceCard>)

    fun parse(text: String): Parsed {
        val root = MiniJson.parse(text) as? Map<*, *> ?: error("not a JSON object")
        require(root["format"] == FORMAT) { "expected $FORMAT, got ${root["format"]}" }
        val box = (root["box"] as? Number)?.toFloat()?.takeIf { it > 0f } ?: error("no box")
        val sets = (root["sets"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
        fun set(id: String): List<TraceCard> = sets.firstOrNull { it["id"] == id }?.let { cards(it, box) }.orEmpty()
        return Parsed(hindi = set("hindi"), matras = set("matras"), capitals = set("capitals"))
    }

    private fun cards(set: Map<*, *>, box: Float): List<TraceCard> {
        val lang = when (set["lang"]) {
            "hi" -> Lang.HINDI
            "en" -> Lang.ENGLISH
            else -> return emptyList()
        }
        val lines: TraceLines = when (val l = set["lines"]) {
            "notebook" -> TraceLines.Notebook
            is Map<*, *> -> {
                val headline = (l["headline"] as? Number)?.toFloat() ?: return emptyList()
                val base = (l["base"] as? Number)?.toFloat() ?: return emptyList()
                TraceLines.Hindi(headline / box, base / box)
            }
            else -> return emptyList()
        }
        return (set["cards"] as? List<*>).orEmpty().mapNotNull { c -> (c as? Map<*, *>)?.let { card(it, box, lang, lines) } }
    }

    private fun card(c: Map<*, *>, box: Float, lang: Lang, lines: TraceLines): TraceCard? {
        val text = (c["text"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val roles = mutableListOf<String>()
        val strokes = (c["strokes"] as? List<*>).orEmpty().mapNotNull { s ->
            val pts = ((s as? Map<*, *>)?.get("points") as? List<*>).orEmpty().mapNotNull { p ->
                val xy = p as? List<*> ?: return@mapNotNull null
                val x = (xy.getOrNull(0) as? Number)?.toFloat() ?: return@mapNotNull null
                val y = (xy.getOrNull(1) as? Number)?.toFloat() ?: return@mapNotNull null
                GuidePoint(x / box, y / box)
            }
            when (pts.size) {
                0 -> null
                1 -> StrokeGuide(listOf(pts[0], pts[0]))
                else -> StrokeGuide(pts)
            }?.also { roles += ((s as? Map<*, *>)?.get("role") as? String).orEmpty() }
        }
        if (strokes.isEmpty()) return null
        return TraceCard(
            letter = text,
            lookalike = null,
            lang = lang,
            sound = text,
            strokes = strokes,
            strokeWidth = STROKE_WIDTH,
            tolerances = List(strokes.size) { BAND },
            lines = lines,
            group = c["group"] as? String ?: "",
            roles = roles,
        )
    }
}
