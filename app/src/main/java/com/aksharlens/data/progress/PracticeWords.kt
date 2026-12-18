package com.aksharlens.data.progress

import android.content.Context
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.debug.DevLog
import com.aksharlens.data.handwriting.SpellGuesser

/**
 * Ollie only ever teaches a correct spelling. Words the lens read can come from a child's own
 * writing ("I liek goeng"), so before an English word is used in a lesson or in Teach Ollie it
 * is checked against the bundled word list: a known word stays, a near miss becomes the word it
 * was meant to be (liek -> like, tha -> the), and anything else is left out.
 *
 * Hindi words come from printed books and are used as they are.
 */
object PracticeWords {
    /** Lowest word-list frequency (zipf) for a word kept as it was read (drops rare forms like "teh"). */
    const val MIN_ZIPF = 3.3
    /** A near miss (one slip, like frend or hapy) becomes the word it was meant to be. */
    const val NEAR_COST = 2.5
    /** A bigger slip (liek, wnet, skool) is fixed only towards a very common word. */
    const val FAR_COST = 6.0
    const val FAR_MIN_ZIPF = 5.0

    @Volatile private var guesser: SpellGuesser? = null

    /** The word list if it has loaded already. */
    fun loaded(): SpellGuesser? = guesser

    /** Loads the word list once (about half a second; call off the main thread). */
    fun load(context: Context): SpellGuesser? = guesser ?: synchronized(this) {
        guesser ?: runCatching {
            val am = context.assets
            fun lines(n: String) = am.open("handwriting/$n").bufferedReader().use { it.readLines() }
            SpellGuesser.load(lines("spell_costs.tsv").asSequence(), lines("lexicon.tsv").asSequence())
        }.onFailure { DevLog.w("data", "practice words: word list not loaded (${it.message})") }
            .getOrNull()?.also { guesser = it }
    }

    /** The spelling to practise for [raw], or null to leave it out. */
    fun correct(g: SpellGuesser, raw: String): String? {
        val w = raw.lowercase().trim()
        if (w.isEmpty() || w.any { !it.isLetter() }) return null
        if (CommonWords.knows(w)) return w
        val (cost, best) = g.bestScore(w)
        if (best == null || g.zipf(best) < MIN_ZIPF) return null
        if (best == w) return w
        return when {
            cost <= NEAR_COST -> best
            cost <= FAR_COST && g.zipf(best) >= FAR_MIN_ZIPF -> best
            else -> null
        }
    }

    /** A checker for [WordSource]: English through [g], other languages as they are. */
    fun checker(g: SpellGuesser?): (String, Lang) -> String? = { w, lang ->
        when {
            lang != Lang.ENGLISH -> w
            g == null -> if (CommonWords.knows(w.lowercase())) w.lowercase() else null
            else -> correct(g, w)
        }
    }

    fun fix(words: List<String>, lang: Lang, g: SpellGuesser?): List<String> =
        words.mapNotNull { checker(g)(it, lang) }.distinct()
}
