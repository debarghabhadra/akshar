package com.aksharlens.ui.copy

/**
 * All child-facing words in one place, in simple English with a simple Hindi line.
 * Child-safe rules (docs/TEAM_RULES.md): warm, short, sentence case; never "wrong", "incorrect", "fail",
 * "test", "score", "dyslexia" or "diagnosis". `ChildSafeCopyTest` scans this file.
 *
 * Pure Kotlin so the copy check runs as a JVM unit test.
 */
data class Say(val en: String, val hi: String? = null)

object ChildCopy {
    // Onboarding
    val meetOllie = Say("Hi! I'm Ollie. Let's read your own books together, one word at a time.", "नमस्ते! मैं ओली हूँ। चलो, साथ में पढ़ते हैं।")
    val askName = Say("What should I call you?", "मैं तुम्हें क्या बुलाऊँ?")
    val standTip = Say("Put your book under the phone. Point under a word and rest your finger. I'll help!", "किताब फ़ोन के नीचे रखो। शब्द के नीचे उंगली रखो। मैं मदद करूँगी!")

    // Home
    val homeHello = Say("Ready to read together today?", "आज साथ में पढ़ें?")

    // Quick Check (screening game). Same words for every answer.
    val quickCheckHello = Say("Let's play a sound game. Listen, then tap what you hear.", "चलो, आवाज़ वाला खेल खेलें। सुनो और छुओ।")
    val takeYourTime = Say("You're doing great! Take your time.", "कोई जल्दी नहीं, आराम से सोचो।")
    val niceListening = Say("Nice listening!", "बहुत अच्छे से सुना!")
    val listenAgain = Say("Let's listen once more together.", "चलो, एक बार और साथ में सुनें।")
    val tryAgain = Say("Let's listen and try again.", "चलो, फिर से सुनकर कोशिश करें।")
    val roundIntro = mapOf(
        "LETTER_NAMING" to Say("Listen to the sound, then find the letter.", "आवाज़ सुनो, फिर अक्षर ढूँढो।"),
        "RHYME" to Say("Listen, then find the word that sounds the same at the end.", "सुनो, फिर तुक वाला शब्द ढूँढो।"),
        "SOUND_MATCH" to Say("Listen, then find the word that matches the sound.", "सुनो, फिर वही आवाज़ वाला शब्द ढूँढो।"),
    )
    /** Hindi helper line under each English item prompt, by round. */
    val promptHindi = mapOf(
        "LETTER_NAMING" to "यह आवाज़ किस अक्षर की है?",
        "RHYME" to "कौन सा शब्द तुक मिलाता है?",
        "SOUND_MATCH" to "कौन सा शब्द इस आवाज़ से मिलता है?",
    )
    val chooseLanguage = Say("Which language shall we play in?", "किस भाषा में खेलें?")
    val allDone = Say("You did it! Thank you for playing with me.", "शाबाश! मेरे साथ खेलने के लिए धन्यवाद।")

    // Teach Ollie (stretch)
    val teachAsk = Say("Ooh, this word is tricky! Can you read it slowly for me?", "यह शब्द मुश्किल है! मुझे धीरे-धीरे पढ़कर सुनाओ।")
    val teachListening = Say("I'm listening…", "मैं सुन रही हूँ…")
    val teachLearned = Say("Ollie learned it! Thank you, teacher!", "ओली ने सीख लिया! धन्यवाद!")
    val teachNoMic = Say("Tap Hear Hint and we'll say it together.", "\"सुनो\" दबाओ, साथ में बोलेंगे।")
    // Teach Ollie button labels: Hindi when the family chose Hindi only.
    val teachHearHint = Say("Hear Hint", "सुनो")
    val teachNextWord = Say("Next Word", "अगला शब्द")
    val teachSkipWord = Say("Skip Word", "आगे बढ़ो")
    val teachExample = Say("For example", "जैसे")

    // Pitch screens
    val comingSoon = Say("Coming soon", "जल्द आ रहा है")

    /** Every child-facing line, for the copy check. */
    val all: List<Say> get() = listOf(
        meetOllie, askName, standTip, homeHello, quickCheckHello, takeYourTime, niceListening, listenAgain, tryAgain,
        allDone, teachAsk, teachListening, teachLearned, teachNoMic, teachHearHint, teachNextWord, teachSkipWord, teachExample, comingSoon, chooseLanguage,
    ) + roundIntro.values + promptHindi.values.map { Say(it) }
}

/** Parent-only copy. "Not a diagnosis" is allowed here and nowhere child-facing. */
object ParentCopy {
    const val NOT_A_DIAGNOSIS = "This is not a diagnosis. Talk to a teacher or specialist if you are worried."
    const val GATE_TITLE = "For grown-ups"
    const val GATE_HINT = "Grown-ups only. Type the answer."
    const val GATE_RETRY = "Let's try another one."
    const val CODE_CHOOSE = "Choose a 4-digit code"
    const val CODE_CHOOSE_NOTE = "A parent sets this, not the child."
    const val CODE_AGAIN = "Type it once more"
    const val CODE_ENTER = "Enter the grown-up code"
    const val CODE_NOT_SAME = "Those two were different. Let's choose again."
    const val CODE_TRY_AGAIN = "Let's try that again."
    const val CODE_FORGOT = "Forgot the code?"
    /** The lockout note; "1 second", not "1 seconds". Both forms have Hindi in [HindiCopy]. */
    fun waitNote(seconds: Int): String =
        if (seconds == 1) "Please wait a little. Try again in 1 second." else "Please wait a little. Try again in $seconds seconds."
    const val CODE_RESET_HELP = "The code is kept only on this phone. To set a new one, open the phone's Settings, then Apps, then Akshar, then Storage, and tap Clear data. This also removes your child's progress on this phone."
    const val PASSWORD_ENTER = "Type the grown-up password."
    const val PASSWORD_SET = "Grown-ups only: a parent should set this password, not the child. Keep it to yourself, so your child can't change settings."
    const val PASSWORD_LABEL = "Password"
    const val PASSWORD_AGAIN_LABEL = "Type it again"
    const val PASSWORD_OPEN = "Open"
    const val PASSWORD_SAVE = "Save password"
    const val PASSWORD_NO_MATCH = "That password doesn't match. Please try again."
    const val PASSWORD_TOO_SHORT = "Use at least 4 letters or numbers."
    const val PASSWORD_NOT_SAME = "The two passwords are different. Please type them again."
    const val PASSWORD_FORGOT = "Forgot the password?"
    const val PASSWORD_RESET_HELP = "The password is kept only on this phone, so it can't be sent to you. To set a new one, open the phone's Settings, then Apps, then Akshar, then Storage, and tap Clear data. This also removes your child's progress on this phone. Next time, the app asks for a new password."
    const val NO_SCREENING_YET = "Play Quick Check together to see strengths and support areas."
    const val NO_TRICKY_WORDS = "Words your child asks Ollie about will show here."
    const val DELETE_CONFIRM = "Delete everything Akshar keeps on this phone: the child's name, Quick Check results, reading and practice history, handwriting, settings and the grown-up code. Teacher cards Akshar saved to Pictures are removed too. This cannot be undone."
    /** Teacher View badge (Stitch). Grown-up screen only. */
    const val NON_DIAGNOSTIC_BADGE = "Non-Diagnostic • Shared by Parent"
    const val PRIVATE_FOOTER = "100% Private • Stored Locally"
}
