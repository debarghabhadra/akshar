package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang

/**
 * The offline alphabet and syllable audio bundle (`assets/audio/alphabet/`, docs/VOICES.md "Alphabet bundle").
 *
 * `manifest.json` is the single lookup source: `languages.<english|hindi>.char_to_asset` maps an NFC glyph (a–z,
 * letters, matras, every consonant or cluster with a matra) to its clip. Paths there start with `assets/`, which
 * Android's AssetManager does not want, so it is dropped. Clips the manifest marks `needs_regen` are left out, so
 * those glyphs fall back to the built-in voice until they are re-recorded. Pure Kotlin (tiny JSON reader), so the
 * same code runs in the unit tests.
 */
object AlphabetAudio {
    const val MANIFEST = "audio/alphabet/manifest.json"

    data class Manifest(val entries: List<VoiceClips.Entry>, val skipped: List<String>, val licenseStatus: String)

    fun parse(json: String): Manifest {
        val root = MiniJson(json).value() as? Map<*, *> ?: return Manifest(emptyList(), emptyList(), "")
        val languages = root["languages"] as? Map<*, *> ?: emptyMap<String, Any>()
        val out = mutableListOf<VoiceClips.Entry>()
        val skipped = mutableListOf<String>()
        for ((name, lang) in listOf("english" to Lang.ENGLISH, "hindi" to Lang.HINDI)) {
            val block = languages[name] as? Map<*, *> ?: continue
            val bad = (block["entries"] as? List<*>).orEmpty().mapNotNull { e ->
                val m = e as? Map<*, *> ?: return@mapNotNull null
                if (m["qa_status"] == "needs_regen") m["asset"] as? String else null
            }.toSet()
            for ((glyph, asset) in (block["char_to_asset"] as? Map<*, *>).orEmpty()) {
                val g = glyph as? String ?: continue
                val a = asset as? String ?: continue
                if (a in bad) { skipped += g; continue }
                out += VoiceClips.Entry(lang, g, a.removePrefix("assets/"))
            }
        }
        return Manifest(out, skipped, root["license_status"] as? String ?: "")
    }

    /** Just enough JSON for the manifest: objects, arrays, strings (with \u escapes), numbers, true/false/null. */
    private class MiniJson(private val s: String) {
        private var i = 0
        fun value(): Any? {
            ws()
            return when (s.getOrNull(i)) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> { i += 4; true }
                'f' -> { i += 5; false }
                'n' -> { i += 4; null }
                else -> num()
            }
        }
        private fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        private fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++; ws()
            if (s[i] == '}') { i++; return m }
            while (true) {
                ws(); val k = str(); ws(); i++ // ':'
                m[k] = value(); ws()
                if (s[i++] == '}') return m
            }
        }
        private fun arr(): List<Any?> {
            val l = mutableListOf<Any?>()
            i++; ws()
            if (s[i] == ']') { i++; return l }
            while (true) {
                l += value(); ws()
                if (s[i++] == ']') return l
            }
        }
        private fun str(): String {
            val sb = StringBuilder()
            i++ // opening quote
            while (true) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> when (val e = s[i++]) {
                        'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                        'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                        else -> sb.append(e)
                    }
                    else -> sb.append(c)
                }
            }
        }
        private fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(start, i).toDoubleOrNull() ?: 0.0
        }
    }
}
