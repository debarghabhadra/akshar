package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import java.text.Normalizer

/*
 * Pure logic behind AndroidTtsSpeaker, kept free of android.* so it is unit-tested on the JVM.
 */

/** Makes a word or a single block sayable by a TTS engine. */
object SpeakableText {
    /** Dependent vowel sign -> the independent vowel a TTS engine can say (ि -> इ). */
    private val MATRA_TO_VOWEL = mapOf(
        "ा" to "आ", "ि" to "इ", "ी" to "ई", "ु" to "उ", "ू" to "ऊ", "ृ" to "ऋ",
        "े" to "ए", "ै" to "ऐ", "ो" to "ओ", "ौ" to "औ", "ॅ" to "ऍ", "ॉ" to "ऑ",
    )
    private val MODIFIER_ALONE = mapOf("ं" to "अं", "ँ" to "अँ", "ः" to "अः")

    fun forTts(text: String, lang: Lang): String {
        val n = Normalizer.normalize(text, Normalizer.Form.NFC)
            .replace("\u200D", "").replace("\u200C", "")
            .replace("◌", "")
            .trim { !it.isLetterOrDigit() && !isDevanagariSign(it) }
        if (lang == Lang.HINDI) {
            MATRA_TO_VOWEL[n]?.let { return it }
            MODIFIER_ALONE[n]?.let { return it }
            // A lone final-halant block such as "त्" is said as its consonant.
            if (n.length >= 2 && n.endsWith('\u094D')) return n.dropLast(1)
        }
        return n
    }

    private fun isDevanagariSign(c: Char) = c in '\u0900'..'\u0963'
}

/** One installed TTS voice, copied out of android.speech.tts.Voice. */
data class VoiceInfo(
    val name: String,
    /** BCP-47 tag, e.g. "hi-IN". */
    val localeTag: String,
    val networkRequired: Boolean = false,
    val notInstalled: Boolean = false,
    /** android.speech.tts.Voice.QUALITY_* (higher is better). */
    val quality: Int = 300,
    /** android.speech.tts.Voice.LATENCY_* (lower is better). */
    val latency: Int = 300,
)

/** Picks an offline voice for a language. Never picks a network voice (privacy rule). */
object VoicePicker {
    /** Locales to try, best first. Any English voice beats silence; Hindi needs a Hindi voice. */
    fun localeCandidates(lang: Lang): List<String> = when (lang) {
        Lang.HINDI -> listOf("hi-IN", "hi")
        Lang.ENGLISH -> listOf("en-IN", "en-GB", "en-US", "en")
    }

    fun pick(voices: List<VoiceInfo>, lang: Lang): VoiceInfo? {
        val usable = voices.filter { !it.networkRequired && !it.notInstalled }
        for (tag in localeCandidates(lang)) {
            val matches = usable.filter { matches(it.localeTag, tag) }
            if (matches.isNotEmpty()) {
                return matches.sortedWith(compareByDescending<VoiceInfo> { it.quality }.thenBy { it.latency }.thenBy { it.name }).first()
            }
        }
        return null
    }

    /** "hi-IN" matches tag "hi-IN"; any "hi-*" matches the bare language "hi". Case and _/- ignored. */
    fun matches(voiceTag: String, wanted: String): Boolean {
        val v = voiceTag.replace('_', '-').lowercase()
        val w = wanted.replace('_', '-').lowercase()
        return v == w || v.startsWith("$w-")
    }
}

/** One step of a [Speaker.speakParts] plan. */
sealed interface SpeechStep {
    data class Say(val text: String) : SpeechStep
    data class Pause(val ms: Long) : SpeechStep
}

object SpeechPlanner {
    /** ["कि", "ता", "ब"] -> Say कि, Pause, Say ता, Pause, Say ब. Blank parts are dropped. */
    fun plan(parts: List<String>, lang: Lang, gapMs: Long): List<SpeechStep> {
        val sayable = parts.map { SpeakableText.forTts(it, lang) }.filter { it.isNotBlank() }
        val out = mutableListOf<SpeechStep>()
        sayable.forEachIndexed { i, p ->
            if (i > 0 && gapMs > 0) out += SpeechStep.Pause(gapMs)
            out += SpeechStep.Say(p)
        }
        return out
    }
}

/**
 * Speech plays once per dwell. If the lens or a double tap asks for the same text again within
 * [windowMs], the repeat is dropped so the child never hears a word twice in a row by accident.
 */
class RepeatGuard(private val windowMs: Long = 600, private val now: () -> Long) {
    private var lastKey: String? = null
    private var lastAt = Long.MIN_VALUE

    @Synchronized
    fun allow(text: String, lang: Lang): Boolean {
        val key = "${lang.bcp47}|$text"
        val t = now()
        val repeat = key == lastKey && t - lastAt < windowMs
        lastKey = key
        if (!repeat) lastAt = t
        return !repeat
    }

    @Synchronized
    fun reset() {
        lastKey = null
    }
}
