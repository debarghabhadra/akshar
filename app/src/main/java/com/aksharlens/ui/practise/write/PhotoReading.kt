package com.aksharlens.ui.practise.write

/**
 * Helps Show Ollie my writing read a child's handwriting from a photo (pure Kotlin, testable).
 *
 * - [fixWord]: on-device text recognition often reads a handwritten o as 0, l as 1 or |, s as 5 in
 *   the middle of an English word ("d0g", "ba||"). Those are put back as letters. Words that are
 *   really numbers ("10") and Hindi words are left alone.
 * - [enhance]: pencil on a notebook is faint and grey. A second reading of a photo with its
 *   contrast stretched (darkest 2 % to black, lightest 2 % to white, in grey) often finds words the
 *   first reading missed. The reading with more letters is kept, so it can only help.
 */
object PhotoReading {
    private val digitToLetter = mapOf('0' to 'o', '1' to 'l', '5' to 's', '6' to 'b', '9' to 'g', '|' to 'l', '!' to 'i', '$' to 's', '@' to 'a')

    fun fixWord(word: String): String {
        val latin = word.count { it in 'a'..'z' || it in 'A'..'Z' }
        if (latin == 0) return word // a number, or a Hindi word
        val swappable = word.count { it in digitToLetter }
        // Only inside a word that is mostly letters: "d0g" yes, "2024" or "3pm" no.
        if (swappable == 0 || latin < 2 || swappable > latin) return word
        return word.map { digitToLetter[it] ?: it }.joinToString("")
    }

    fun fixAll(words: List<String>): List<String> = words.map(::fixWord)

    /** Grey, contrast-stretched copy of ARGB [pixels]. */
    fun enhance(pixels: IntArray): IntArray {
        if (pixels.isEmpty()) return pixels
        val grey = IntArray(pixels.size) { i ->
            val p = pixels[i]
            (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
        }
        val hist = IntArray(256)
        grey.forEach { hist[it]++ }
        val cut = (grey.size * 0.02).toInt()
        var lo = 0; var seen = 0
        while (lo < 255 && seen + hist[lo] <= cut) { seen += hist[lo]; lo++ }
        var hi = 255; seen = 0
        while (hi > 0 && seen + hist[hi] <= cut) { seen += hist[hi]; hi-- }
        if (hi - lo < 8) return IntArray(grey.size) { 0xFF000000.toInt() or (grey[it] * 0x010101) }
        return IntArray(grey.size) { i ->
            val v = ((grey[i] - lo) * 255 / (hi - lo)).coerceIn(0, 255)
            0xFF000000.toInt() or (v * 0x010101)
        }
    }

    /** Letters in word-like readings only: a sideways page read the wrong way gives bits of junk. */
    fun letters(words: List<String>): Int =
        words.filter { w -> w.count { it.isLetter() } >= maxOf(1, w.length - 1) }.sumOf { w -> w.count { it.isLetter() } }
}
