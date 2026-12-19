package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import java.text.Normalizer
import java.util.Locale

/**
 * Index of the recorded voice clips bundled in `assets/voice/` (pure Kotlin, so it is unit-tested).
 *
 * `voice/clips.tsv` has one line per clip: `lang <TAB> text <TAB> asset path`, lines starting with `#`
 * are comments. A line the app speaks finds its clip when the two texts match after [key]: case,
 * punctuation, quotes and extra spaces are ignored, so "Cat", "cat." and " cat " share one clip.
 */
class VoiceClips(entries: List<Entry>) {
    data class Entry(val lang: Lang, val text: String, val asset: String)

    /** Later entries win, so a list can be layered (recorded lines, then the alphabet bundle on top). */
    private val byKey: Map<String, String> = entries.associate { "${it.lang.bcp47}|${key(it.text)}" to it.asset }
    private val langs: Set<Lang> = entries.map { it.lang }.toSet()

    val size: Int get() = byKey.size

    /** The asset path of the clip for [text] in [lang], or null when it has none. */
    fun find(text: String, lang: Lang): String? {
        val k = key(text)
        return if (k.isEmpty()) null else byKey["${lang.bcp47}|$k"]
    }

    fun has(lang: Lang): Boolean = lang in langs

    /** Like [find], but a lone matra or half letter is looked up as the sound the voice says (ि -> इ, त् -> त). */
    fun findSayable(text: String, lang: Lang): String? = find(text, lang) ?: find(SpeakableText.forTts(text, lang), lang)

    /**
     * The clips for a word's coloured parts, as (part, asset) pairs, blank parts dropped; null when any part has no
     * clip, so the whole word then goes to the built-in voice (never two voices in one word).
     */
    fun forParts(parts: List<String>, lang: Lang): List<Pair<String, String>>? {
        val sayable = parts.filter { key(SpeakableText.forTts(it, lang)).isNotEmpty() }
        if (sayable.isEmpty()) return null
        return sayable.map { p -> p to (findSayable(p, lang) ?: return null) }
    }

    companion object {
        val EMPTY = VoiceClips(emptyList())

        fun parse(tsv: String): VoiceClips = VoiceClips(parseEntries(tsv))

        fun parseEntries(tsv: String): List<Entry> =
            tsv.lineSequence()
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val cols = line.split('\t')
                    val lang = when (cols.getOrNull(0)?.trim()) { "en" -> Lang.ENGLISH; "hi" -> Lang.HINDI; else -> null }
                    if (lang == null || cols.size < 3 || cols[1].isBlank() || cols[2].isBlank()) null
                    else Entry(lang, cols[1], cols[2].trim())
                }
                .toList()

        /** Lowercase letters, digits and Devanagari signs, single-spaced; everything else dropped. */
        fun key(text: String): String {
            val n = Normalizer.normalize(text, Normalizer.Form.NFC)
                .replace("\u200D", "").replace("\u200C", "")
                .lowercase(Locale.ROOT)
            val sb = StringBuilder(n.length)
            var space = false
            for (c in n) {
                val keep = c.isLetterOrDigit() || c in '\u0900'..'\u0963' || c in '\u0971'..'\u097F'
                if (keep) {
                    if (space && sb.isNotEmpty()) sb.append(' ')
                    sb.append(c); space = false
                } else if (c.isWhitespace()) {
                    space = true
                }
            }
            return sb.toString()
        }
    }
}
