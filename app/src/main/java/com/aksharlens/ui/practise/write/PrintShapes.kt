package com.aksharlens.ui.practise.write

/**
 * Other common ways to write a letter, beside the stroke guides (which teach the school shape).
 * In the letter's own box: (0,0) top-left, (1,1) bottom-right. Many children copy the printed
 * "a" from their books (a hook over a bowl), so it is read as "a" too, not left to the font
 * outline alone.
 */
object PrintShapes {
    val all: Map<String, List<List<Pt>>> = mapOf(
        "a" to listOf(
            // Hook over the top, then down the right side.
            listOf(Pt(0.15f, 0.22f), Pt(0.3f, 0.07f), Pt(0.5f, 0.02f), Pt(0.7f, 0.07f), Pt(0.82f, 0.2f), Pt(0.85f, 0.4f), Pt(0.85f, 0.7f), Pt(0.87f, 0.9f), Pt(0.95f, 1f)),
            // The bowl, from the right side round to the bottom.
            listOf(Pt(0.85f, 0.48f), Pt(0.6f, 0.48f), Pt(0.35f, 0.53f), Pt(0.15f, 0.65f), Pt(0.08f, 0.8f), Pt(0.15f, 0.93f), Pt(0.35f, 0.99f), Pt(0.6f, 0.95f), Pt(0.85f, 0.82f)),
        ),
    )

    fun forLetter(letter: String): List<List<Pt>> = all[letter].orEmpty()
}
