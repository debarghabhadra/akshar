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

/** Hindi passages. The first one keeps the original three lines as its first paragraph. */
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
)

/** English passages. The first one keeps the original three lines as its first paragraph. */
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
)
