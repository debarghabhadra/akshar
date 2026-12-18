package com.aksharlens.ui.practise.write

import com.aksharlens.core.contracts.Lang

/**
 * What Ollie says in Write what you hear. The built-in voices blur a word said on its own: the
 * first sound often goes missing ("bat" heard as "that", "pot" as "part"). Inside a short phrase
 * they say it clearly. Measured with an offline speech recogniser as the listener, on the game's
 * 50 English words: 26 to 28 understood alone, 46 inside "The word is …" (the rest were
 * sound-alikes such as sun / son). The word comes last, so it is what the child hears last.
 */
object WriteSpeech {
    fun prompt(word: String, lang: Lang): String = when (lang) {
        Lang.ENGLISH -> "The word is $word"
        Lang.HINDI -> "शब्द है $word"
    }
}
