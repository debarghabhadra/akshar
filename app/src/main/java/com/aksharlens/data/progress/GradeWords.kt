package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/**
 * A small bundled word list for Class 1 to 3, in Hindi and English, used by the lesson templates
 * (first sound, rhyme, matra in a real word, spot the look-alike) when the child's own words from
 * the lens and their tricky words do not have a fitting one. Everyday, picturable words only.
 */
object GradeWords {
    val hindi: List<String> = listOf(
        "कमल", "किताब", "पानी", "दीदी", "मछली", "बादल", "घर", "नल", "फल", "आम",
        "केला", "मोर", "गाय", "बकरी", "बिल्ली", "तितली", "पतंग", "गुलाब", "सूरज", "दूध",
        "रोटी", "चावल", "दाल", "माला", "नाव", "हाथी", "भालू", "बंदर", "शेर", "फूल",
        "पेड़", "खिड़की", "जूता", "टोपी", "गुड़िया", "गेंद", "कलम", "भाई", "बहन", "धूप",
        "नदी", "थाली", "घड़ी", "ढोल", "धनुष", "धागा", "भेड़", "मटर", "वन", "वर्षा",
        "बतख", "पपीता", "खीर", "चीनी", "सेब", "मेला", "तोता", "कोयल", "चाय", "बैल",
        "थैला", "पैसा", "पौधा", "कौआ", "नौका", "घोड़ा", "कुर्सी", "दवा", "रात", "बात",
    )

    val english: List<String> = listOf(
        "cat", "bat", "hat", "mat", "rat", "dog", "log", "frog", "pen", "hen",
        "ten", "men", "sun", "run", "fun", "bun", "pig", "big", "dig", "wig",
        "bed", "red", "bus", "cup", "pup", "box", "fox", "six", "map", "cap",
        "bag", "ball", "tall", "wall", "cake", "lake", "book", "look", "cook", "tree",
        "bee", "kite", "bird", "fish", "duck", "milk", "nest", "desk", "door", "rain",
        "boat", "goat", "moon", "star", "hand", "sand", "ant", "egg", "jam", "lamp",
        "net", "nut", "van", "web", "zip", "dad", "pot", "hot", "dot", "doll",
        "bell", "leg", "lip", "mud", "drum", "bud", "pond", "queen", "yak", "web",
    ).distinct()

    fun words(lang: Lang): List<String> = if (lang == Lang.HINDI) hindi else english

    /** Words that rhyme with each other, one family per list. */
    val rhymes: Map<Lang, List<List<String>>> = mapOf(
        Lang.ENGLISH to listOf(
            listOf("cat", "bat", "hat", "mat", "rat"),
            listOf("pen", "hen", "ten", "men"),
            listOf("sun", "run", "fun", "bun"),
            listOf("pig", "big", "dig", "wig"),
            listOf("dog", "log", "frog", "fog"),
            listOf("bed", "red", "fed"),
            listOf("cake", "lake", "bake"),
            listOf("book", "look", "cook"),
            listOf("map", "cap", "tap"),
            listOf("ball", "tall", "wall"),
            listOf("pot", "hot", "dot"),
            listOf("tree", "bee", "see"),
        ),
        Lang.HINDI to listOf(
            listOf("बाल", "गाल", "लाल", "डाल", "जाल"),
            listOf("मोर", "चोर", "शोर"),
            listOf("नाना", "गाना", "खाना", "दाना"),
            listOf("आम", "काम", "नाम", "दाम", "शाम"),
            listOf("पानी", "रानी", "नानी"),
            listOf("मेला", "केला", "ठेला"),
            listOf("घर", "डर", "पर"),
            listOf("रात", "बात", "लात"),
            listOf("गाय", "चाय"),
        ),
    )

    /** English words that begin with a two-letter sound, so their first letter is not their first sound. */
    private val englishDigraphs = setOf("sh", "ch", "th", "ph", "wh", "kn", "wr", "gn")

    /**
     * The letter a child hears first in [word], or null when it is not a clean single letter
     * (an English digraph like "sh", or a Hindi conjunct or nukta at the start).
     */
    fun firstLetter(word: String, lang: Lang): String? {
        if (word.isEmpty()) return null
        return if (lang == Lang.HINDI) {
            val c = word.substring(0, 1)
            val next = word.getOrNull(1)
            if (c !in Curriculum.letters(Lang.HINDI) || next == '्' || next == '़') null else c
        } else {
            val w = word.lowercase()
            if (!w[0].isLetter() || w.take(2) in englishDigraphs) null else w.substring(0, 1)
        }
    }

    /**
     * The first syllable in [word] that carries a matra of [pair] ("ि|ी"), as (index, consonant).
     * The consonant must not be half of a conjunct, so "कि" can be swapped for "की" cleanly.
     */
    fun matraSlot(word: String, pair: String): Pair<Int, String>? {
        val (a, b) = pair.split('|').let { p -> p[0] to p.getOrElse(1) { p[0] } }
        for (i in 1 until word.length) {
            val m = word.substring(i, i + 1)
            if (m != a && m != b) continue
            val c = word.substring(i - 1, i)
            val beforeIsVirama = i >= 2 && word[i - 2] == '्'
            if (c in Curriculum.hindiConsonants && !beforeIsVirama) return (i - 1) to c
        }
        return null
    }
}
