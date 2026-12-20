package com.aksharlens.ui.copy

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android's regex engine (ICU) refuses a literal "}" that is not escaped, though desktop Java
 * accepts it, so tests pass and the phone crashes (Hindi app language, 2026-12-20).
 *
 * This finds every regex written in the app's Kotlin code, in all the ways it is written:
 * `Regex("…")`, `Regex("""…""")`, `"…".toRegex()` and `"""…""".toRegex()`. It decodes the Kotlin
 * string first, then walks the pattern like a regex engine: a "}" outside a character class must be
 * escaped, unless it closes a real quantifier such as {2}, {2,} or {2,5} (audit2 R2-MED-02).
 */
class AndroidRegexTest {
    @Test fun noUnescapedClosingBraceInAnyRegex() {
        val root = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
        val bad = root.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            regexSources(f.readText()).filter { unescapedBrace(it) }.map { "${f.name}: $it" }
        }.toList()
        assertTrue("unescaped } in: $bad", bad.isEmpty())
    }

    @Test fun checkerCatchesWhatTheOldOneMissed() {
        // Raw strings, .toRegex(), a lone "}" and an escaped backslash before "}" are all caught…
        assertEquals(1, regexSources("val a = Regex(\"\"\"\\{x}\"\"\")").count { unescapedBrace(it) })
        assertEquals(1, regexSources("val b = \"a}\".toRegex()").count { unescapedBrace(it) })
        assertEquals(1, regexSources("val c = Regex(\"\\\\{x\\\\\\\\}\")").count { unescapedBrace(it) })
        // …and real quantifiers or escaped braces are fine.
        assertEquals(0, regexSources("val d = Regex(\"\\\\{a{2}\\\\}\")").count { unescapedBrace(it) })
        assertEquals(0, regexSources("val e = Regex(\"x{2,5}[}]\")").count { unescapedBrace(it) })
        assertEquals(0, regexSources("val f = Regex(\"\"\"\\{(\\d)\\}\"\"\")").count { unescapedBrace(it) })
    }

    companion object {
        private val call = Regex("""Regex\(\s*("""+"\"\"\""+"""|")""")
        private val toRegex = Regex("""("""+"\"\"\""+"""|")\.toRegex\(""")

        /** The decoded pattern text of every regex literal in [code]. */
        fun regexSources(code: String): List<String> {
            val out = ArrayList<String>()
            for (m in call.findAll(code)) readString(code, m.range.last + 1, m.groupValues[1] == "\"\"\"")?.let { out += it }
            // "…".toRegex(): walk back from the call to the string's opening quote.
            for (m in toRegex.findAll(code)) {
                val raw = m.groupValues[1] == "\"\"\""
                val end = m.range.first // index of the closing quote(s)
                val start = if (raw) code.lastIndexOf("\"\"\"", end - 1) else openingQuote(code, end)
                if (start < 0) continue
                readString(code, start + if (raw) 3 else 1, raw)?.let { out += it }
            }
            return out
        }

        private fun openingQuote(code: String, closing: Int): Int {
            var i = closing - 1
            while (i >= 0) {
                if (code[i] == '"' && (i == 0 || code[i - 1] != '\\' || backslashesBefore(code, i) % 2 == 0)) return i
                if (code[i] == '\n') return -1
                i--
            }
            return -1
        }

        private fun backslashesBefore(s: String, i: Int): Int {
            var n = 0; var j = i - 1
            while (j >= 0 && s[j] == '\\') { n++; j-- }
            return n
        }

        /** Reads a Kotlin string starting at [from] (just after the quote) and decodes its escapes. */
        private fun readString(code: String, from: Int, raw: Boolean): String? {
            if (raw) {
                val end = code.indexOf("\"\"\"", from)
                return if (end < 0) null else code.substring(from, end)
            }
            val sb = StringBuilder()
            var i = from
            while (i < code.length) {
                val c = code[i]
                when {
                    c == '"' -> return sb.toString()
                    c == '\n' -> return null
                    c == '\\' && i + 1 < code.length -> {
                        when (val e = code[i + 1]) {
                            'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'u' -> { sb.append(code.substring(i, minOf(i + 6, code.length))); i += 4 }
                            else -> sb.append(e)
                        }
                        i += 2
                        continue
                    }
                    else -> sb.append(c)
                }
                i++
            }
            return null
        }

        private val quantifier = Regex("""\{\d+(,\d*)?}""")

        /** True if [pattern] has a "}" an ICU regex engine would refuse. */
        fun unescapedBrace(pattern: String): Boolean {
            var i = 0
            var inClass = false
            while (i < pattern.length) {
                val c = pattern[i]
                when {
                    c == '\\' -> { i += 2; continue }
                    inClass -> if (c == ']') inClass = false
                    c == '[' -> { inClass = true; if (pattern.getOrNull(i + 1) == ']') i++ }
                    c == '{' -> quantifier.matchAt(pattern, i)?.let { i = it.range.last }
                    c == '}' -> return true
                }
                i++
            }
            return false
        }
    }
}
