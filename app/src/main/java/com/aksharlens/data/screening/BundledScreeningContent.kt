package com.aksharlens.data.screening

import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningContent
import com.aksharlens.core.contracts.ScreeningItem
import com.aksharlens.core.contracts.ScreeningOption
import com.aksharlens.core.contracts.ScreeningRound

/**
 * Quick Check items bundled with the app (TASKS C4): 3 rounds x 3 items, Hindi and English.
 * Prompts are child-safe (no "test", no "wrong"). Icon keys map to pictures in ui.components.
 * The expected answer is never in the same position twice in a row, so tapping one spot is not rewarded.
 */
class BundledScreeningContent : ScreeningContent {
    override fun itemsFor(lang: Lang): List<ScreeningItem> = when (lang) {
        Lang.HINDI -> HINDI
        Lang.ENGLISH -> ENGLISH
    }

    private companion object {
        private const val LETTER = "Which letter makes this sound?"
        private const val MATCH = "Which word matches the sound?"
        private const val START = "Which word starts with this sound?"

        val HINDI = listOf(
            item(Lang.HINDI, "hi-ln1", ScreeningRound.LETTER_NAMING, LETTER, "क", listOf("क" to null, "ख" to null, "ग" to null), 0),
            item(Lang.HINDI, "hi-ln2", ScreeningRound.LETTER_NAMING, LETTER, "म", listOf("न" to null, "म" to null, "भ" to null), 1),
            item(Lang.HINDI, "hi-ln3", ScreeningRound.LETTER_NAMING, LETTER, "ध", listOf("घ" to null, "द" to null, "ध" to null), 2),
            item(Lang.HINDI, "hi-rh1", ScreeningRound.RHYME, "Which word rhymes with 'मोर'?", "मोर", listOf("चोर" to null, "मछली" to "fish", "घर" to "house"), 0),
            item(Lang.HINDI, "hi-rh2", ScreeningRound.RHYME, "Which word rhymes with 'नाना'?", "नाना", listOf("पानी" to "water", "गाना" to "song", "कमल" to "lotus"), 1),
            item(Lang.HINDI, "hi-rh3", ScreeningRound.RHYME, "Which word rhymes with 'पेड़'?", "पेड़", listOf("बिल्ली" to "cat", "आम" to null, "भेड़" to null), 2),
            item(Lang.HINDI, "hi-sm1", ScreeningRound.SOUND_MATCH, MATCH, "किताब", listOf("किताब" to "book", "सितार" to "sitar", "किसान" to "farmer"), 0),
            item(Lang.HINDI, "hi-sm2", ScreeningRound.SOUND_MATCH, START, "म", listOf("कमल" to "lotus", "मछली" to "fish", "नल" to "water"), 1),
            item(Lang.HINDI, "hi-sm3", ScreeningRound.SOUND_MATCH, MATCH, "दीया", listOf("दिया" to null, "दया" to null, "दीया" to null), 2),
        )

        val ENGLISH = listOf(
            item(Lang.ENGLISH, "en-ln1", ScreeningRound.LETTER_NAMING, LETTER, "b", listOf("b" to null, "d" to null, "p" to null), 0),
            item(Lang.ENGLISH, "en-ln2", ScreeningRound.LETTER_NAMING, LETTER, "m", listOf("n" to null, "m" to null, "w" to null), 1),
            item(Lang.ENGLISH, "en-ln3", ScreeningRound.LETTER_NAMING, LETTER, "s", listOf("c" to null, "z" to null, "s" to null), 2),
            item(Lang.ENGLISH, "en-rh1", ScreeningRound.RHYME, "Which word rhymes with 'cat'?", "cat", listOf("hat" to null, "cup" to null, "sun" to "sun"), 0),
            item(Lang.ENGLISH, "en-rh2", ScreeningRound.RHYME, "Which word rhymes with 'tree'?", "tree", listOf("boat" to "boat", "bee" to null, "house" to "house"), 1),
            item(Lang.ENGLISH, "en-rh3", ScreeningRound.RHYME, "Which word rhymes with 'ball'?", "ball", listOf("fish" to "fish", "moon" to "moon", "wall" to null), 2),
            item(Lang.ENGLISH, "en-sm1", ScreeningRound.SOUND_MATCH, MATCH, "book", listOf("book" to "book", "look" to null, "cook" to null), 0),
            item(Lang.ENGLISH, "en-sm2", ScreeningRound.SOUND_MATCH, START, "fish", listOf("dish" to null, "fan" to null, "van" to null), 1),
            item(Lang.ENGLISH, "en-sm3", ScreeningRound.SOUND_MATCH, MATCH, "moon", listOf("spoon" to null, "noon" to null, "moon" to "moon"), 2),
        )

        fun item(
            lang: Lang, id: String, round: ScreeningRound, prompt: String, spoken: String,
            options: List<Pair<String, String?>>, expected: Int,
        ) = ScreeningItem(
            id = id, round = round, lang = lang, prompt = prompt, spokenPrompt = spoken,
            options = options.mapIndexed { i, (label, icon) -> ScreeningOption("$id-$i", label, icon) },
            expectedOptionId = "$id-$expected",
        )
    }
}
