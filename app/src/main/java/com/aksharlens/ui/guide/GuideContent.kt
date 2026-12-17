package com.aksharlens.ui.guide

import com.aksharlens.ui.copy.Say

/**
 * First-time guides (plan tasks 34–36): 2–4 short steps per feature, read aloud by Ollie.
 * Pure Kotlin, so the child-safe copy check scans it like ChildCopy.
 *
 * [GuideStep.target] names the control to spotlight. For buttons it is the button's own text
 * (AksharButton registers itself); other controls use a tag set with Modifier.guideTarget.
 * A step with no target (or a target not on screen) shows Ollie's card alone.
 */
data class GuideStep(val say: Say, val target: String? = null)

enum class GuideFeature(val steps: List<GuideStep>, val forGrownUps: Boolean = false) {
    LIVE_LENS(
        listOf(
            GuideStep(Say("This is a practice page. Let's try it together first!", "यह अभ्यास वाला पन्ना है। पहले साथ में करके देखें!")),
            GuideStep(Say("Point just under a word with one finger.", "एक उंगली से शब्द के ठीक नीचे इशारा करो।")),
            GuideStep(Say("Keep your finger still for a moment. I'll show the word in colours and say it.", "उंगली थोड़ी देर रुकी रहे। मैं शब्द रंगों में दिखाऊँगा और बोलूँगा।")),
            GuideStep(Say("Tap a coloured part to hear it on its own. Now try your own book!", "रंगीन हिस्सा छुओ, वह अलग से सुनाई देगा। अब अपनी किताब से करो!")),
        ),
    ),
    QUICK_CHECK(
        listOf(
            GuideStep(Say("This is a listening game. I'll say a sound, and you tap the one you hear.", "यह सुनने वाला खेल है। मैं आवाज़ बोलूँगा, तुम सुनकर छूना।")),
            GuideStep(Say("Take your time. You can hear it again any time.", "आराम से करो। दोबारा भी सुन सकते हो।")),
            GuideStep(Say("Tap here when you're ready.", "तैयार हो तो यहाँ छुओ।"), target = "Let's play"),
        ),
    ),
    TODAY(
        listOf(
            GuideStep(Say("Every day I pick a few short games, just for you.", "हर दिन मैं तुम्हारे लिए कुछ छोटे खेल चुनता हूँ।")),
            GuideStep(Say("Tap here to begin. You can stop whenever you like.", "शुरू करने के लिए यहाँ छुओ। जब चाहो रुक सकते हो।"), target = "Let's start"),
        ),
    ),
    LETTER_TRACE(
        listOf(
            GuideStep(Say("Tap Show me and watch how the letter is written.", "\"Show me\" छुओ और देखो अक्षर कैसे लिखते हैं।"), target = "Show me"),
            GuideStep(Say("Then trace it with your finger. Start at the dot and follow the arrow.", "फिर उंगली से उस पर चलो। बिंदु से शुरू करो, तीर के साथ चलो।"), target = TARGET_TRACE_CANVAS),
            GuideStep(Say("Tap here to hear the letter's sound.", "अक्षर की आवाज़ सुनने के लिए यहाँ छुओ।"), target = "Hear sound"),
        ),
    ),
    SILENT_READING(
        listOf(
            GuideStep(Say("Read the page in your head, the way you like.", "पन्ना मन में पढ़ो, जैसे तुम्हें अच्छा लगे।")),
            GuideStep(Say("The front camera notices where you're reading. The camera picture is never saved.", "सामने का कैमरा देखता है तुम कहाँ पढ़ रहे हो। फ़ोटो कभी सेव नहीं होती।")),
            GuideStep(Say("Tap here to begin.", "शुरू करने के लिए यहाँ छुओ।"), target = "Let's start"),
        ),
    ),
    WRITE_HEAR(
        listOf(
            GuideStep(Say("I'll say a word. You write it with your finger.", "मैं एक शब्द बोलूँगा। तुम उसे उंगली से लिखना।")),
            GuideStep(Say("Tap here to hear the first word.", "पहला शब्द सुनने के लिए यहाँ छुओ।"), target = "Let's start"),
        ),
    ),
    WRITING_PHOTO(
        listOf(
            GuideStep(Say("Take a photo of your child's writing. Ollie finds the words to practise.", "बच्चे की लिखावट की फ़ोटो लें। ऑली अभ्यास के शब्द ढूँढेगा।")),
            GuideStep(Say("You check the words before anything is saved. The photo stays on this phone.", "सेव करने से पहले आप शब्द जाँचें। फ़ोटो इसी फ़ोन पर रहती है।")),
        ),
        forGrownUps = true,
    ),
    TEACH_OLLIE(
        listOf(
            GuideStep(Say("I don't know this word yet. Can you teach me?", "मुझे यह शब्द नहीं आता। क्या तुम सिखाओगे?")),
            GuideStep(Say("Tap the mic and say the word to me.", "माइक छुओ और मुझे शब्द बोलकर सुनाओ।"), target = TARGET_MIC),
            GuideStep(Say("Not sure? Tap Hear Hint and we'll say it together.", "पक्का नहीं? \"Hear Hint\" छुओ, साथ में बोलेंगे।"), target = "Hear Hint"),
        ),
    ),
    PARENT(
        listOf(
            GuideStep(Say("This page shows how reading is going, from practice on this phone. It is not a diagnosis.", "यह पन्ना दिखाता है पढ़ाई कैसी चल रही है। यह निदान नहीं है।")),
            GuideStep(Say("Share a card with your child's teacher. Nothing is sent online.", "बच्चे के शिक्षक के साथ कार्ड साझा करें। कुछ भी ऑनलाइन नहीं जाता।"), target = "Share Local QR"),
            GuideStep(Say("Turn guides on or off, or show them again, in Settings.", "गाइड चालू या बंद करें, या फिर से दिखाएँ, Settings में।"), target = "Settings"),
        ),
        forGrownUps = true,
    ),
}

const val TARGET_MIC = "guide:mic"
const val TARGET_TRACE_CANVAS = "guide:trace-canvas"
