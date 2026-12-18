package com.aksharlens.ui.practise.silent

/**
 * A Silent Reading passage: a short title and two or more paragraphs of short lines (Class 1 to 3).
 * Each line is one row on the card, so lines are kept short to fit the reading text size.
 * [lines] is every line in order: the eye tracker and the parent summary count these.
 */
data class SilentPassage(val title: String, val paragraphs: List<List<String>>) {
    val lines: List<String> get() = paragraphs.flatten()

    /** Index in [lines] of the first line of each paragraph. */
    val paragraphStarts: List<Int>
        get() = paragraphs.runningFold(0) { acc, p -> acc + p.size }.dropLast(1)
}

/** Hindi passages (12, shown in a random order, see [PassageRotation]). The first one keeps the original three lines as its first paragraph. */
val HINDI_PASSAGES = listOf(
    SilentPassage(
        "स्कूल",
        listOf(
            listOf("सुबह का समय था।", "बच्चे स्कूल जा रहे थे।", "अध्यापक ने किताब खोली।"),
            listOf("सबने पढ़ना शुरू किया।", "कक्षा में शांति थी।"),
        ),
    ),
    SilentPassage(
        "पतंग",
        listOf(
            listOf("आशा के पास पतंग है।", "पतंग का रंग लाल है।"),
            listOf("हवा तेज़ चल रही है।", "पतंग ऊपर उड़ गई।"),
        ),
    ),
    SilentPassage(
        "बारिश",
        listOf(
            listOf("आसमान में बादल आए।", "फिर बारिश होने लगी।"),
            listOf("तालाब में मेंढक बोले।", "हमने नाव चलाई।"),
        ),
    ),
    SilentPassage(
        "आम",
        listOf(
            listOf("हम बाज़ार गए।", "पापा ने आम खरीदे।"),
            listOf("माँ ने आम काटे।", "आम बहुत मीठे थे।"),
        ),
    ),
    SilentPassage(
        "बिल्ली",
        listOf(
            listOf("मेरी बिल्ली का नाम मिनी है।", "वह दूध पीती है।"),
            listOf("धूप में वह सो जाती है।", "मुझे मिनी प्यारी लगती है।"),
        ),
    ),
    SilentPassage(
        "बगीचा",
        listOf(
            listOf("घर के पास एक बगीचा है।", "उसमें फूल खिले हैं।"),
            listOf("तितली फूल पर बैठी।", "हम रोज़ पानी देते हैं।"),
        ),
    ),
    SilentPassage(
        "मेला",
        listOf(
            listOf("गाँव में मेला लगा।", "वहाँ बड़े झूले थे।"),
            listOf("रवि ने गुब्बारा लिया।", "सबने मिठाई खाई।"),
        ),
    ),
    SilentPassage(
        "चिड़िया",
        listOf(
            listOf("पेड़ पर एक चिड़िया है।", "वह तिनके लाती है।"),
            listOf("उसने घोंसला बनाया।", "अब उसके दो बच्चे हैं।"),
        ),
    ),
    SilentPassage(
        "खेल",
        listOf(
            listOf("शाम को हम मैदान गए।", "हमने गेंद से खेला।"),
            listOf("मीना ने गेंद पकड़ी।", "सब ताली बजाने लगे।"),
        ),
    ),
    SilentPassage(
        "रेलगाड़ी",
        listOf(
            listOf("हम रेलगाड़ी में बैठे।", "वह छुक-छुक चली।"),
            listOf("खिड़की से खेत दिखे।", "हम नानी के घर पहुँचे।"),
        ),
    ),
    SilentPassage(
        "चाँद",
        listOf(
            listOf("रात को चाँद निकला।", "आसमान में तारे थे।"),
            listOf("दादी ने कहानी सुनाई।", "फिर हम सो गए।"),
        ),
    ),
    SilentPassage(
        "नदी",
        listOf(
            listOf("गाँव के पास नदी है।", "उसका पानी ठंडा है।"),
            listOf("मछलियाँ तैर रही थीं।", "हमने किनारे पर खेला।"),
        ),
    ),
)

/** English passages (12, shown in a random order). The first one keeps the original three lines as its first paragraph. */
val ENGLISH_PASSAGES = listOf(
    SilentPassage(
        "School",
        listOf(
            listOf("It was early in the morning.", "The children walked to school.", "The teacher opened the book."),
            listOf("Everyone began to read.", "The class was quiet."),
        ),
    ),
    SilentPassage(
        "The kite",
        listOf(
            listOf("Asha has a red kite.", "The wind is strong."),
            listOf("Up goes the kite!", "Asha runs and smiles."),
        ),
    ),
    SilentPassage(
        "Rain",
        listOf(
            listOf("Dark clouds came.", "Then it began to rain."),
            listOf("Frogs sang in the pond.", "We sailed paper boats."),
        ),
    ),
    SilentPassage(
        "Mangoes",
        listOf(
            listOf("We went to the market.", "Papa got ripe mangoes."),
            listOf("At home, Ma cut them.", "They were very sweet."),
        ),
    ),
    SilentPassage(
        "My cat",
        listOf(
            listOf("My cat is called Mini.", "She likes warm milk."),
            listOf("She naps in the sun.", "I love my cat."),
        ),
    ),
    SilentPassage(
        "The garden",
        listOf(
            listOf("We have a small garden.", "Red flowers grow there."),
            listOf("A butterfly came by.", "We water the plants."),
        ),
    ),
    SilentPassage(
        "The fair",
        listOf(
            listOf("There was a fair in town.", "We rode on the swings."),
            listOf("Ravi got a balloon.", "We all ate sweets."),
        ),
    ),
    SilentPassage(
        "The bird",
        listOf(
            listOf("A bird sat on the tree.", "She brought some twigs."),
            listOf("She made a nest.", "Now she has two babies."),
        ),
    ),
    SilentPassage(
        "Play time",
        listOf(
            listOf("We went to the park.", "We played with a ball."),
            listOf("Meena caught the ball.", "Everyone clapped."),
        ),
    ),
    SilentPassage(
        "The train",
        listOf(
            listOf("We got on the train.", "It went chug, chug, chug."),
            listOf("We saw green fields.", "We reached Nani's home."),
        ),
    ),
    SilentPassage(
        "The moon",
        listOf(
            listOf("The moon came out.", "The sky was full of stars."),
            listOf("Dadi told us a story.", "Then we fell asleep."),
        ),
    ),
    SilentPassage(
        "The river",
        listOf(
            listOf("A river runs by the village.", "Its water is cool."),
            listOf("Fish swam in the river.", "We played on the bank."),
        ),
    ),
)

/**
 * Picks the next passage at random, so the child never has to choose. The passages shown most
 * recently (up to half the list) are skipped, so the same one doesn't come back soon.
 * [recent] is newest last. Pure Kotlin, for tests.
 */
object PassageRotation {
    fun next(count: Int, recent: List<Int>, random: kotlin.random.Random = kotlin.random.Random.Default): Int {
        require(count > 0)
        val avoid = recent.takeLast(count / 2).toSet()
        val pool = (0 until count).filter { it !in avoid }.ifEmpty { (0 until count).toList() }
        return pool[random.nextInt(pool.size)]
    }

    /** The recent list after showing [shown], kept to half the list. */
    fun remember(recent: List<Int>, shown: Int, count: Int): List<Int> =
        (recent.filter { it != shown } + shown).takeLast((count / 2).coerceAtLeast(1))

    fun encode(recent: List<Int>): String = recent.joinToString(",")
    fun decode(text: String?): List<Int> = text.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }
}
