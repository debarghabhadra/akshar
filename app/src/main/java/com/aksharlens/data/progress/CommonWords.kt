package com.aksharlens.data.progress

/**
 * Everyday English words a 6–10-year-old writes (the Dolch sight words plus common nouns).
 * Used to guess what a child meant in free writing: a written word that is already one of
 * these is taken as meant, and word endings (-s, -ed, -ing) are allowed.
 */
object CommonWords {
    private const val LIST = """
a and away big blue can come down find for funny go help here i in is it jump little look make me my
not one play red run said see the three to two up we where yellow you
all am are at ate be black brown but came did do eat four get good have he into like must new no now
on our out please pretty ran ride saw say she so soon that there they this too under want was well went
what white who will with yes
after again an any as ask by could every fly from give going had has her him his how just know let live
may of old once open over put round some stop take thank them then think walk were when
always around because been before best both buy call cold does don't fast first five found gave goes green
its made many off or pull read right sing sit sleep tell their these those upon us use very wash which why
wish work would write your
about better bring carry clean cut done draw drink eight fall far full got grow hold hot hurt if keep kind
laugh light long much myself never only own pick seven shall show six small start ten today together try warm
apple baby back ball bear bed bell bird birthday boat box boy bread brother cake car cat chair chicken
children christmas coat corn cow day dog doll door duck egg eye farm farmer father feet fire fish floor
flower game garden girl goodbye grass ground hand head hill home horse house kitty leg letter man men milk
money morning mother name nest night paper party picture pig rabbit rain ring robin school seed sheep shoe
sister snow song squirrel stick street sun table thing time top toy tree watch water way wind window wood
friend teacher book pen pencil class mango rice tea train bus road park river city village family
"""

    val words: Set<String> = LIST.split(Regex("\\s+")).filter { it.isNotBlank() }.map { it.replace("'", "") }.toSet()

    /** [w] is a common word or a common word with -s, -es, -ed, -d or -ing. */
    fun knows(w: String): Boolean = w in words || forms(w).any { it in words }

    private fun forms(w: String): List<String> = buildList {
        if (w.endsWith("ing") && w.length > 4) { add(w.dropLast(3)); add(w.dropLast(3) + "e") }
        if (w.endsWith("ed") && w.length > 3) { add(w.dropLast(2)); add(w.dropLast(1)) }
        if (w.endsWith("es") && w.length > 3) add(w.dropLast(2))
        if (w.endsWith("s") && w.length > 2) add(w.dropLast(1))
    }

    /** Every word plus its -s, -ed and -ing forms (for matching a misspelling to a meant word). */
    val withForms: Set<String> by lazy {
        words.flatMap { w ->
            if (w.length < 3) listOf(w) else listOf(w, w + "s", if (w.endsWith("e")) w + "d" else w + "ed", if (w.endsWith("e")) w.dropLast(1) + "ing" else w + "ing")
        }.toSet()
    }
}
