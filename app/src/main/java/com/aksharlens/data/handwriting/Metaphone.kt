package com.aksharlens.data.handwriting

/**
 * Metaphone sound key, the same as the Python `jellyfish.metaphone` the meant-word guesser was
 * trained with (ml/handwriting-ocr/train_spell.py). Words that sound alike get the same key.
 */
object Metaphone {
    private fun vowel(c: Char) = c == 'A' || c == 'E' || c == 'I' || c == 'O' || c == 'U'
    private fun iey(c: Char) = c == 'I' || c == 'E' || c == 'Y'

    fun of(word: String): String {
        if (word.isEmpty()) return ""
        val s = word.uppercase()
        val v = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKD).toMutableList()
        if (s.startsWith("KN") || s.startsWith("GN") || s.startsWith("PN") || s.startsWith("WR") || s.startsWith("AE")) v.removeAt(0)
        val out = StringBuilder()
        var i = 0
        while (i < v.size) {
            val c = v[i]
            val next = if (i + 1 < v.size) v[i + 1] else '*'
            val nextnext = if (i + 2 < v.size) v[i + 2] else '*'
            if (c == next && c != 'C') { i++; continue } // doubled letters count once, except CC
            when (c) {
                'A', 'E', 'I', 'O', 'U' -> if (i == 0 || v[i - 1] == ' ') out.append(c)
                'B' -> if ((i == 0 || v[i - 1] != 'M') || next != '*') out.append('B')
                'C' -> when {
                    (next == 'I' && nextnext == 'A') || next == 'H' -> { i++; out.append('X') }
                    iey(next) -> { i++; out.append('S') }
                    else -> out.append('K')
                }
                'D' -> if (next == 'G' && iey(nextnext)) { i += 2; out.append('J') } else out.append('T')
                'F', 'J', 'L', 'M', 'N', 'R' -> out.append(c)
                'G' -> when {
                    iey(next) -> out.append('J')
                    (next == 'H' && !vowel(nextnext)) || (next == 'N' && nextnext == '*') -> i++
                    else -> out.append('K')
                }
                'H' -> if (i == 0 || vowel(next) || !vowel(v[i - 1])) out.append('H')
                'K' -> if (i == 0 || v[i - 1] != 'C') out.append('K')
                'P' -> if (next == 'H') { i++; out.append('F') } else out.append('P')
                'Q' -> out.append('K')
                'S' -> when {
                    next == 'H' -> { i++; out.append('X') }
                    next == 'I' && (nextnext == 'O' || nextnext == 'A') -> { i += 2; out.append('X') }
                    else -> out.append('S')
                }
                'T' -> when {
                    next == 'I' && (nextnext == 'O' || nextnext == 'A') -> out.append('X')
                    next == 'H' -> { i++; out.append('0') }
                    next != 'C' || nextnext != 'H' -> out.append('T')
                }
                'V' -> out.append('F')
                'W' -> when {
                    i == 0 && next == 'H' -> { i++; out.append('W') }
                    vowel(next) -> out.append('W')
                }
                'X' -> if (i == 0) {
                    if (next == 'H' || (next == 'I' && (nextnext == 'O' || nextnext == 'A'))) out.append('X') else out.append('S')
                } else out.append("KS")
                'Y' -> if (vowel(next)) out.append('Y')
                'Z' -> out.append('S')
                ' ' -> if (out.isNotEmpty() && out[out.length - 1] != ' ') out.append(' ')
                else -> Unit
            }
            i++
        }
        return out.toString()
    }
}
