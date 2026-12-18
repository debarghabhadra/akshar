package com.aksharlens.language

import android.app.Application
import com.aksharlens.core.contracts.AksharaSplitter
import com.aksharlens.core.contracts.EnglishSyllableSplitter
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadAloudChecker
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.contracts.WordDecoder
import com.aksharlens.language.akshara.DevanagariAksharaSplitter
import com.aksharlens.language.matra.MatraWordDecoder
import com.aksharlens.language.readaloud.VoskReadAloudChecker
import com.aksharlens.language.speech.AndroidTtsSpeaker
import com.aksharlens.language.speech.NeuralSpeaker
import com.aksharlens.language.speech.RecordedVoiceSpeaker
import com.aksharlens.language.syllable.HeuristicEnglishSyllableSplitter

/**
 * TRACK B owns this file. Swap each fake for the real implementation here, and nowhere else.
 *  - aksharaSplitter()  -> language/akshara/DevanagariAksharaSplitter        (real)
 *  - syllableSplitter() -> language/syllable/HeuristicEnglishSyllableSplitter (real)
 *  - wordDecoder()      -> language/matra/MatraWordDecoder                   (real)
 *  - speaker()          -> language/speech/RecordedVoiceSpeaker: natural recorded clips (assets/voice) for fixed
 *                          lines, else NeuralSpeaker: built-in Piper voices (English Lessac, Hindi Rohan),
 *                          falling back to AndroidTtsSpeaker per language if a voice cannot load  (real)
 *  - readAloudChecker() -> language/readaloud/VoskReadAloudChecker (Hindi + English models bundled, offline)  (real)
 */
object LanguageModule {
    fun aksharaSplitter(): AksharaSplitter = DevanagariAksharaSplitter()
    fun syllableSplitter(): EnglishSyllableSplitter = HeuristicEnglishSyllableSplitter()
    fun wordDecoder(): WordDecoder = MatraWordDecoder(aksharaSplitter(), syllableSplitter())
    fun speaker(app: Application): Speaker = RecordedVoiceSpeaker(
        app,
        inner = NeuralSpeaker(
            app,
            fallbackFactory = { AndroidTtsSpeaker(app, wordDecoder()) },
            loadOrder = voiceOrder(com.aksharlens.data.settings.LocalSettings.get(app).appLanguage.value?.langs),
        ),
        clips = RecordedVoiceSpeaker.loadClips(app),
    )

    /**
     * English-only families hear English first; everyone else keeps Hindi first, as before.
     * (The family's choice is read once at start, from the grown-up settings.)
     */
    fun voiceOrder(chosen: Set<Lang>?): List<Lang> =
        if (chosen == setOf(Lang.ENGLISH)) listOf(Lang.ENGLISH, Lang.HINDI) else listOf(Lang.HINDI, Lang.ENGLISH)
    fun readAloudChecker(app: Application): ReadAloudChecker = VoskReadAloudChecker(app)
}
