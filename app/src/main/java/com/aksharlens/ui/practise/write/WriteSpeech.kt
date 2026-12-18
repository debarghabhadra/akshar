package com.aksharlens.ui.practise.write

/**
 * What Ollie says in Write what you hear: just the word, said twice ("cat, cat"). The built-in
 * voices blur a word said once on its own and often drop its first sound ("bat" heard as "that");
 * the second time, the voice has the first as context and says it clearly. Measured with an
 * offline speech recogniser as the listener on the game's 50 English words: 31 understood said
 * once, 40 said twice (the rest were mostly sound-alikes such as sun / son, nut / not).
 */
object WriteSpeech {
    fun prompt(word: String): String = "$word, $word"
}
