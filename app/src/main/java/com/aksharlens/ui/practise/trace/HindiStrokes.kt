package com.aksharlens.ui.practise.trace

import com.aksharlens.core.contracts.Lang

/**
 * Hindi letters for Letter Trace, from Akshar Stroke Studio's "Akshar JSON" export
 * (format `akshar-strokes-v1`), bundled as `assets/trace/hi_strokes.json`. Pure Kotlin.
 *
 * Stroke Studio already does the cleaning (task 15): every stroke follows the centre line of
 * the printed letter (Noto Sans Devanagari), a writer's tracings decide only the stroke split,
 * order and direction, and each stroke carries its exact piece of the font outline. Here we
 * take the first (main) way of writing each letter, keep only strokes that follow the letter,
 * and put the shirorekha (role "headline") last, the way it is taught.
 */
object HindiStrokes {
    const val FORMAT = "akshar-strokes-v1"
    const val ASSET = "trace/hi_strokes.json"

    /** Groups traced as letters, in this order. Matras and conjuncts wait for a later set. */
    private val letterGroups = listOf("vowel", "consonant", "nukta", "digit")

    data class Parsed(val headline: Float, val base: Float, val cards: List<TraceCard>)

    fun parse(text: String): Parsed {
        val root = MiniJson.parse(text) as? Map<*, *> ?: error("not a JSON object")
        require(root["format"] == FORMAT) { "expected $FORMAT, got ${root["format"]}" }
        val box = (root["box"] as? Number)?.toFloat()?.takeIf { it > 0f } ?: 1f
        val guides = (root["script"] as? Map<*, *>)?.get("guides") as? Map<*, *>
        val headline = ((guides?.get("headline") as? Number)?.toFloat() ?: 0.33f * box) / box
        val base = ((guides?.get("base") as? Number)?.toFloat() ?: 0.70f * box) / box
        val units = root["units"] as? List<*> ?: emptyList<Any>()
        val cards = units.mapNotNull { u -> (u as? Map<*, *>)?.let { card(it, box, headline, base) } }
            .sortedBy { c -> letterGroups.indexOf(c.group).let { if (it < 0) letterGroups.size else it } }
        return Parsed(headline, base, cards)
    }

    private fun card(u: Map<*, *>, box: Float, headline: Float, base: Float): TraceCard? {
        val text = u["text"] as? String ?: return null
        val group = u["group"] as? String ?: ""
        if (group !in letterGroups) return null
        val variant = (u["variants"] as? List<*>)?.firstOrNull() as? Map<*, *> ?: return null
        val raw = (variant["strokes"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
        if (raw.isEmpty() || raw.any { it["followsLetter"] == false }) return null
        data class S(val role: String, val tol: Float, val pts: List<GuidePoint>, val shape: List<List<GuidePoint>>)
        val strokes = raw.map { s ->
            S(
                role = s["role"] as? String ?: "body",
                tol = ((s["tolerance"] as? Number)?.toFloat() ?: (0.07f * box)) / box,
                pts = points(s["points"], box),
                shape = rings(s["shape"], box),
            )
        }.filter { it.pts.isNotEmpty() }
        if (strokes.isEmpty()) return null
        // Body strokes first, the shirorekha last.
        val ordered = strokes.filter { it.role != "headline" } + strokes.filter { it.role == "headline" }
        val outline = rings(u["outline"], box).ifEmpty { ordered.flatMap { it.shape } }
        val width = (variant["strokeWidth"] as? Number)?.toFloat()?.div(box)
        return TraceCard(
            letter = text,
            lookalike = null,
            lang = Lang.HINDI,
            sound = text,
            strokes = ordered.map { s -> StrokeGuide(if (s.pts.size == 1) listOf(s.pts[0], s.pts[0]) else s.pts) },
            outline = outline,
            pieces = ordered.map { it.shape },
            strokeWidth = width,
            tolerances = ordered.map { it.tol },
            lines = TraceLines.Hindi(headline, base),
            group = group,
        )
    }

    private fun points(v: Any?, box: Float): List<GuidePoint> = (v as? List<*>).orEmpty().mapNotNull { p ->
        val xy = p as? List<*> ?: return@mapNotNull null
        val x = (xy.getOrNull(0) as? Number)?.toFloat() ?: return@mapNotNull null
        val y = (xy.getOrNull(1) as? Number)?.toFloat() ?: return@mapNotNull null
        GuidePoint(x / box, y / box)
    }

    private fun rings(v: Any?, box: Float): List<List<GuidePoint>> =
        (v as? List<*>).orEmpty().map { points(it, box) }.filter { it.size >= 3 }
}

/**
 * A very small JSON reader (objects, arrays, strings, numbers, true/false/null), so the stroke
 * file needs no new library. Objects become [Map], arrays [List], numbers [Double].
 */
internal object MiniJson {
    fun parse(text: String): Any? {
        val r = Reader(text)
        val v = r.value()
        r.ws()
        require(r.i == text.length) { "trailing text at ${r.i}" }
        return v
    }

    private class Reader(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            require(i < s.length) { "unexpected end" }
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else error("unexpected '$c' at $i")
            }
        }
        fun lit(word: String, v: Any?): Any? {
            require(s.startsWith(word, i)) { "bad literal at $i" }
            i += word.length
            return v
        }
        fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(start, i).toDouble()
        }
        fun str(): String {
            i++ // opening quote
            val b = StringBuilder()
            while (true) {
                require(i < s.length) { "unterminated string" }
                val c = s[i++]
                when (c) {
                    '"' -> return b.toString()
                    '\\' -> {
                        when (val e = s[i++]) {
                            'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r')
                            'b' -> b.append('\b'); 'f' -> b.append('\u000C')
                            'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> b.append(e)
                        }
                    }
                    else -> b.append(c)
                }
            }
        }
        fun arr(): List<Any?> {
            i++
            val out = ArrayList<Any?>()
            ws()
            if (s[i] == ']') { i++; return out }
            while (true) {
                out += value()
                ws()
                when (s[i++]) { ',' -> continue; ']' -> return out; else -> error("expected , or ] at ${i - 1}") }
            }
        }
        fun obj(): Map<String, Any?> {
            i++
            val out = LinkedHashMap<String, Any?>()
            ws()
            if (s[i] == '}') { i++; return out }
            while (true) {
                ws()
                val k = str()
                ws()
                require(s[i++] == ':') { "expected : at ${i - 1}" }
                out[k] = value()
                ws()
                when (s[i++]) { ',' -> continue; '}' -> return out; else -> error("expected , or } at ${i - 1}") }
            }
        }
    }
}
