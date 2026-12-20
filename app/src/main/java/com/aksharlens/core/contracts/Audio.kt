package com.aksharlens.core.contracts

import kotlinx.coroutines.flow.StateFlow

enum class SpeechRate(val value: Float) {
    /** Default for the child: soft and a little slow. */
    SOFT(0.8f),
    /** Syllable-by-syllable. */
    SLOW(0.6f),
    NORMAL(1.0f),
}

enum class SpeakerStatus { INITIALISING, READY, SPEAKING, VOICE_MISSING, UNAVAILABLE }

/** Offline TTS wrapper (Track B: Android TextToSpeech with hi-IN / en-IN). */
interface Speaker {
    val status: StateFlow<SpeakerStatus>
    fun isVoiceAvailable(lang: Lang): Boolean
    /** Speaks [text], replacing anything currently speaking. */
    fun speak(text: String, lang: Lang, rate: SpeechRate = SpeechRate.SOFT)
    /** Speaks parts one by one with a short gap, e.g. ["कि", "ता", "ब"]. */
    fun speakParts(parts: List<String>, lang: Lang, gapMs: Long = 250, rate: SpeechRate = SpeechRate.SLOW)
    fun stop()
    fun shutdown()
    /** Frees loaded voice models (the app went to the background or Android needs memory). They reload on next use. */
    fun releaseModels() {}
}

/**
 * STRETCH. Checks whether the child said ONE expected word. Never says "wrong":
 * the UI maps anything but MATCHED to "Let's listen once more together".
 */
enum class ReadAloudOutcome { MATCHED, CLOSE, TRY_AGAIN, NOTHING_HEARD, UNAVAILABLE }

interface ReadAloudChecker {
    fun isAvailable(lang: Lang): Boolean
    suspend fun check(expected: String, lang: Lang, maxListenMs: Long = 4_000): ReadAloudOutcome
    fun cancel()
    /** Frees the speech models (screen left, app in background). They reload on next use. */
    fun release() {}
}
