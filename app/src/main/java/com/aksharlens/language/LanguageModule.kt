package com.aksharlens.language

import android.app.Application
import com.aksharlens.core.contracts.AksharaSplitter
import com.aksharlens.core.contracts.EnglishSyllableSplitter
import com.aksharlens.core.contracts.ReadAloudChecker
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.contracts.WordDecoder
import com.aksharlens.core.fakes.FakeAksharaSplitter
import com.aksharlens.core.fakes.FakeEnglishSyllableSplitter
import com.aksharlens.core.fakes.FakeReadAloudChecker
import com.aksharlens.core.fakes.FakeSpeaker
import com.aksharlens.core.fakes.FakeWordDecoder

/**
 * TRACK B owns this file. Swap each fake for the real implementation here, and nowhere else.
 *  - aksharaSplitter()  -> language/akshara/DevanagariAksharaSplitter
 *  - syllableSplitter() -> language/syllable/HeuristicEnglishSyllableSplitter
 *  - wordDecoder()      -> language/matra/MatraWordDecoder (uses both splitters)
 *  - speaker()          -> language/speech/AndroidTtsSpeaker (hi-IN, en-IN, rate 0.8)
 *  - readAloudChecker() -> language/readaloud/OfflineReadAloudChecker (STRETCH)
 */
object LanguageModule {
    fun aksharaSplitter(): AksharaSplitter = FakeAksharaSplitter()
    fun syllableSplitter(): EnglishSyllableSplitter = FakeEnglishSyllableSplitter()
    fun wordDecoder(): WordDecoder = FakeWordDecoder()
    @Suppress("UNUSED_PARAMETER")
    fun speaker(app: Application): Speaker = FakeSpeaker()
    @Suppress("UNUSED_PARAMETER")
    fun readAloudChecker(app: Application): ReadAloudChecker = FakeReadAloudChecker()
}
