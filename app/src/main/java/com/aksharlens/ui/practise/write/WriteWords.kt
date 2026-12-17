package com.aksharlens.ui.practise.write

import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.progress.Curriculum

/**
 * Words for Write what you hear when nothing weak is due: everyday Class 1–3 words, short and
 * easy to hear, plus the curriculum's starter words. Hindi words keep to letters with matras and
 * a few common joined letters, so every box has a hand-drawn shape ([HindiInkTemplates]).
 * Only this game uses the list; lessons still use [Curriculum.starterWords].
 */
object WriteWords {
    private val english = listOf(
        "cat", "bat", "hat", "mat", "man", "fan", "pan", "van", "bag", "jam",
        "red", "hen", "ten", "net", "jet", "leg", "big", "pig", "pin", "lip",
        "hot", "pot", "top", "box", "fox", "dog", "cup", "nut", "sun", "run",
        "fish", "ship", "milk", "book", "ball", "bell", "cake", "kite", "tree", "star",
        "moon", "rain", "frog", "duck", "sock", "egg", "ant", "owl", "bird", "hand",
    )
    private val hindi = listOf(
        "घर", "जल", "फल", "नल", "कमल", "मटर", "बतख", "आम", "नाव", "दाल",
        "माला", "गाय", "मामा", "नानी", "चाचा", "दादी", "रोटी", "टोपी", "घड़ी", "केला",
        "मोर", "सेब", "आलू", "गाजर", "तितली", "पतंग", "हाथी", "बकरी", "मेज़", "कुर्सी",
        "पेड़", "फूल", "दूध", "चाय", "नदी", "पानी", "किताब", "मछली", "बादल", "दीदी",
    )

    fun forLang(lang: Lang): List<String> =
        (Curriculum.starterWords[lang].orEmpty() + if (lang == Lang.HINDI) hindi else english).distinct()
}
