package com.aksharlens.lens.demo

import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.NRect
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.Script
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordBox

/**
 * Reads and writes the demo safe mode files (docs/RISKS.md):
 *  - page_text.json: the pre-computed PageText for page.jpg
 *  - finger_path.json: `[{"t":0},{"t":800,"x":0.31,"y":0.44}, ...]` (no x/y = no hand)
 * A tiny hand-written JSON reader keeps this pure Kotlin (org.json is stubbed in JVM tests)
 * and avoids a new dependency.
 */
object DemoJson {

    fun pageToJson(page: PageText): String = buildString {
        append("{\"imageWidth\":").append(page.imageWidth)
        append(",\"imageHeight\":").append(page.imageHeight)
        append(",\"lines\":[")
        page.lines.forEachIndexed { i, line ->
            if (i > 0) append(',')
            append("{\"index\":").append(line.index)
            append(",\"text\":").append(quote(line.text))
            append(",\"box\":").append(box(line.box))
            append(",\"words\":[")
            line.words.forEachIndexed { j, w ->
                if (j > 0) append(',')
                append("{\"id\":").append(w.id)
                append(",\"text\":").append(quote(w.text))
                append(",\"box\":").append(box(w.box))
                append(",\"script\":\"").append(w.script.name).append("\"}")
            }
            append("]}")
        }
        append("]}")
    }

    fun pageFromJson(json: String, pageId: Long = 1L): PageText {
        val root = Parser(json).parse() as Map<*, *>
        val lines = (root["lines"] as List<*>).map { l ->
            l as Map<*, *>
            val index = (l["index"] as Number).toInt()
            TextLine(
                index = index,
                text = l["text"] as String,
                box = rect(l["box"]),
                words = (l["words"] as List<*>).map { w ->
                    w as Map<*, *>
                    WordBox(
                        id = (w["id"] as Number).toInt(),
                        text = w["text"] as String,
                        box = rect(w["box"]),
                        lineIndex = index,
                        script = (w["script"] as? String)?.let { runCatching { Script.valueOf(it) }.getOrNull() } ?: Script.UNKNOWN,
                    )
                },
            )
        }
        return PageText(pageId, lines, 0L, (root["imageWidth"] as Number).toInt(), (root["imageHeight"] as Number).toInt())
    }

    fun pathToJson(path: List<Pair<Long, FingerTip?>>): String = path.joinToString(",", "[", "]") { (t, tip) ->
        if (tip == null) "{\"t\":$t}" else "{\"t\":$t,\"x\":${tip.position.x},\"y\":${tip.position.y}}"
    }

    fun pathFromJson(json: String): List<Pair<Long, FingerTip?>> =
        (Parser(json).parse() as List<*>).map { e ->
            e as Map<*, *>
            val t = (e["t"] as Number).toLong()
            val x = e["x"] as? Number
            val y = e["y"] as? Number
            t to if (x != null && y != null) FingerTip(NPoint(x.toFloat(), y.toFloat()), 1f, t) else null
        }

    private fun box(r: NRect) = "[${r.left},${r.top},${r.right},${r.bottom}]"

    private fun rect(v: Any?): NRect {
        val a = (v as List<*>).map { (it as Number).toFloat() }
        return NRect(a[0], a[1], a[2], a[3])
    }

    private fun quote(s: String) = buildString {
        append('"')
        for (c in s) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
        }
        append('"')
    }

    /** Minimal JSON reader: objects, arrays, strings, numbers, true/false/null. */
    private class Parser(private val s: String) {
        private var i = 0

        fun parse(): Any? = value().also {
            ws()
            require(i == s.length) { "trailing data at $i" }
        }

        private fun value(): Any? {
            ws()
            require(i < s.length) { "unexpected end" }
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> if (c == '-' || c.isDigit()) num() else error("unexpected '$c' at $i")
            }
        }

        private fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++
            ws()
            if (s[i] == '}') { i++; return m }
            while (true) {
                ws()
                val k = str()
                ws()
                require(s[i] == ':') { "expected : at $i" }
                i++
                m[k] = value()
                ws()
                when (s[i++]) {
                    ',' -> continue
                    '}' -> return m
                    else -> error("expected , or } at ${i - 1}")
                }
            }
        }

        private fun arr(): List<Any?> {
            val l = ArrayList<Any?>()
            i++
            ws()
            if (s[i] == ']') { i++; return l }
            while (true) {
                l += value()
                ws()
                when (s[i++]) {
                    ',' -> continue
                    ']' -> return l
                    else -> error("expected , or ] at ${i - 1}")
                }
            }
        }

        private fun str(): String {
            require(s[i] == '"') { "expected string at $i" }
            i++
            val b = StringBuilder()
            while (true) {
                val c = s[i++]
                when (c) {
                    '"' -> return b.toString()
                    '\\' -> when (val e = s[i++]) {
                        'n' -> b.append('\n')
                        'r' -> b.append('\r')
                        't' -> b.append('\t')
                        'b' -> b.append('\b')
                        'f' -> b.append('\u000C')
                        'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        else -> b.append(e)
                    }
                    else -> b.append(c)
                }
            }
        }

        private fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(start, i).toDouble()
        }

        private fun word(w: String, v: Any?): Any? {
            require(s.startsWith(w, i)) { "expected $w at $i" }
            i += w.length
            return v
        }

        private fun ws() {
            while (i < s.length && s[i].isWhitespace()) i++
        }
    }
}
