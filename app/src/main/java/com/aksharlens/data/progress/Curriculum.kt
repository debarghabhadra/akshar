package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/**
 * Everything a lesson can teach, in path order: letter shapes, look-alikes, letter sounds,
 * matras, then words. A new item is taken from the earliest unit that still has one.
 */
object Curriculum {
    val englishLetters: List<String> = ('a'..'z').map { it.toString() }
    val hindiVowels: List<String> = listOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ऋ", "ए", "ऐ", "ओ", "औ")
    val hindiConsonants: List<String> = listOf(
        "क", "ख", "ग", "घ", "ङ", "च", "छ", "ज", "झ", "ञ",
        "ट", "ठ", "ड", "ढ", "ण", "त", "थ", "द", "ध", "न",
        "प", "फ", "ब", "भ", "म", "य", "र", "ल", "व",
        "श", "ष", "स", "ह", "क्ष", "त्र", "ज्ञ",
    )

    fun letters(lang: Lang): List<String> = if (lang == Lang.HINDI) hindiVowels + hindiConsonants else englishLetters

    /** Simple consonants to carry a matra in Matra match (कि / की, पु / पू …). */
    val matraCarriers: List<String> = listOf("क", "म", "प", "न", "ल", "र", "स", "त")

    /** Starter words for Build the word until the child's own tricky words arrive from the lens. */
    val starterWords: Map<Lang, List<String>> = mapOf(
        Lang.HINDI to listOf("कमल", "किताब", "पानी", "दीदी", "मछली", "चिड़िया", "गुड़िया", "बादल"),
        Lang.ENGLISH to listOf("bed", "dog", "pen", "map", "bus", "sun", "frog", "duck"),
    )

    /**
     * Words to practise an English sound-spelling pattern from writing ("ph|f" = wrote f for ph).
     * Key = the spelling in the word.
     */
    val soundWords: Map<String, List<String>> = mapOf(
        "ph" to listOf("phone", "photo", "elephant"), "ck" to listOf("duck", "back", "sock"),
        "c" to listOf("cat", "cup", "city"), "k" to listOf("kite", "milk", "book"), "s" to listOf("sun", "bus", "sit"),
        "sch" to listOf("school"), "ch" to listOf("school", "chair", "lunch"), "ee" to listOf("tree", "see", "green"),
        "ea" to listOf("eat", "sea", "read"), "oo" to listOf("moon", "book", "food"), "ai" to listOf("rain", "train", "tail"),
        "ay" to listOf("day", "play", "say"), "igh" to listOf("night", "light", "high"), "wh" to listOf("when", "what", "white"),
        "x" to listOf("box", "fox", "six"), "qu" to listOf("queen", "quick"), "y" to listOf("happy", "my"),
        "ie" to listOf("pie", "tie"), "ou" to listOf("out", "house"), "ow" to listOf("cow", "now", "snow"),
        "ss" to listOf("dress", "glass"), "ll" to listOf("ball", "bell", "doll"), "silent e" to listOf("make", "cake", "bike", "home"),
    )

    /** Unit order for new items, per language. */
    fun newItems(lang: Lang): List<SkillId> = buildList {
        // Look-alike letters first: shape + pair (the core of the app), then other letters.
        // Letter Trace is English only for now, so Hindi letters are taught by sound, not shape.
        val trace = lang == Lang.ENGLISH
        Lookalikes.pairs.filter { Lookalikes.langOf(it.first) == lang }.forEach { (a, b) ->
            if (trace) add(SkillId(SkillKind.LETTER_SHAPE, a, lang))
            add(SkillId(SkillKind.LOOKALIKE, "$a|$b", lang))
            if (trace) add(SkillId(SkillKind.LETTER_SHAPE, b, lang))
        }
        // Hearing sounds in words comes early: it is where many children who find reading hard need help.
        add(SkillId(SkillKind.FIRST_SOUND, "first sound", lang))
        add(SkillId(SkillKind.RHYME, "rhyme", lang))
        letters(lang).forEach { add(SkillId(SkillKind.LETTER_SOUND, it, lang)) }
        if (lang == Lang.HINDI) MatraPairs.pairs.forEach { add(SkillId(SkillKind.MATRA, MatraPairs.key(it), lang)) }
        if (trace) letters(lang).forEach { add(SkillId(SkillKind.LETTER_SHAPE, it, lang)) }
        starterWords[lang].orEmpty().forEach { add(SkillId(SkillKind.WORD, it, lang)) }
    }.distinct()
}
