package com.aksharlens.language

import android.app.Application
import com.aksharlens.core.contracts.AksharaSplitter
import com.aksharlens.core.contracts.EnglishSyllableSplitter
import com.aksharlens.core.contracts.ReadAloudChecker
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.contracts.WordDecoder
import com.aksharlens.language.akshara.DevanagariAksharaSplitter
import com.aksharlens.language.matra.MatraWordDecoder
import com.aksharlens.language.readaloud.OfflineReadAloudChecker
import com.aksharlens.language.speech.AndroidTtsSpeaker
import com.aksharlens.language.syllable.HeuristicEnglishSyllableSplitter

/**
 * TRACK B owns this file. Swap each fake for the real implementation here, and nowhere else.
 *  - aksharaSplitter()  -> language/akshara/DevanagariAksharaSplitter        (real)
 *  - syllableSplitter() -> language/syllable/HeuristicEnglishSyllableSplitter (real)
 *  - wordDecoder()      -> language/matra/MatraWordDecoder                   (real)
 *  - speaker()          -> language/speech/AndroidTtsSpeaker (hi-IN, en-IN, rate 0.8)  (real)
 *  - readAloudChecker() -> language/readaloud/OfflineReadAloudChecker (STRETCH, on-device only)  (real)
 */
object LanguageModule {
    fun aksharaSplitter(): AksharaSplitter = DevanagariAksharaSplitter()
    fun syllableSplitter(): EnglishSyllableSplitter = HeuristicEnglishSyllableSplitter()
    fun wordDecoder(): WordDecoder = MatraWordDecoder(aksharaSplitter(), syllableSplitter())
    fun speaker(app: Application): Speaker = AndroidTtsSpeaker(app, wordDecoder())
    fun readAloudChecker(app: Application): ReadAloudChecker = OfflineReadAloudChecker(app)
}
