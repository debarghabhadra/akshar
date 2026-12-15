package com.aksharlens.language.readaloud

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadAloudChecker
import com.aksharlens.core.contracts.ReadAloudOutcome
import com.aksharlens.core.debug.DevLog
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * STRETCH (TASKS B8): listens once and checks the child said the ONE expected word.
 *
 * Privacy: only the ON-DEVICE recogniser is used (Android 12+, `createOnDeviceSpeechRecognizer`),
 * so the child's voice never leaves the phone. On older phones, or when no on-device recogniser
 * or language pack exists, [isAvailable] is false and [check] returns UNAVAILABLE; the UI hides the mic.
 * RECORD_AUDIO is asked for by the screen (Track C) when the child taps the mic; without it
 * [check] returns UNAVAILABLE.
 * DevLog gets the expected word and the outcome only, never what the recogniser heard.
 */
class OfflineReadAloudChecker(context: Context) : ReadAloudChecker {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    /** Timeouts of the current listen only, so clearing them never drops other posted work. */
    private val timers = Handler(Looper.getMainLooper())
    /** Ends the listen in progress (main thread only). */
    private var finishActive: ((ReadAloudOutcome) -> Unit)? = null

    /**
     * Whether this phone can check speech on-device. Does NOT require the mic permission yet, so the
     * screen can show the mic and ask for RECORD_AUDIO when the child taps it.
     */
    override fun isAvailable(lang: Lang): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(app) }.getOrDefault(false)

    private fun hasMicPermission() =
        app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override suspend fun check(expected: String, lang: Lang, maxListenMs: Long): ReadAloudOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isAvailable(lang) || !hasMicPermission()) {
            DevLog.i(TAG, "read-aloud unavailable for ${lang.bcp47} (mic permission: ${hasMicPermission()})")
            return ReadAloudOutcome.UNAVAILABLE
        }
        return withContext(Dispatchers.Main) { listenOnce(expected, lang, maxListenMs) }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun listenOnce(expected: String, lang: Lang, maxListenMs: Long): ReadAloudOutcome =
        suspendCancellableCoroutine { cont ->
            finishActive?.invoke(ReadAloudOutcome.NOTHING_HEARD) // only one listen at a time
            val r = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(app) }.getOrElse {
                DevLog.e(TAG, "on-device recogniser failed to start", it)
                cont.resume(ReadAloudOutcome.UNAVAILABLE)
                return@suspendCancellableCoroutine
            }
            var finished = false
            fun finish(outcome: ReadAloudOutcome) {
                if (finished) return
                finished = true
                timers.removeCallbacksAndMessages(null)
                finishActive = null
                DevLog.i(TAG, "read-aloud \"$expected\" -> $outcome")
                runCatching { r.cancel(); r.destroy() }
                if (cont.isActive) cont.resume(outcome)
            }
            finishActive = ::finish
            r.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    finish(ReadAloudMatcher.outcome(expected, heard, lang))
                }

                override fun onError(error: Int) = finish(outcomeForError(error))
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.bcp47)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            try {
                r.startListening(intent)
            } catch (t: Throwable) {
                DevLog.e(TAG, "startListening failed", t)
                finish(ReadAloudOutcome.UNAVAILABLE)
                return@suspendCancellableCoroutine
            }
            // Stop listening after maxListenMs; results still arrive. Hard stop a little later.
            timers.postDelayed({ runCatching { r.stopListening() } }, maxListenMs)
            timers.postDelayed({ finish(ReadAloudOutcome.NOTHING_HEARD) }, maxListenMs + 2_500)
            cont.invokeOnCancellation { main.post { finish(ReadAloudOutcome.NOTHING_HEARD) } }
        }

    /** Stops listening; a pending [check] returns NOTHING_HEARD. Safe from any thread. */
    override fun cancel() {
        main.post { finishActive?.invoke(ReadAloudOutcome.NOTHING_HEARD) }
    }

    companion object {
        private const val TAG = "language"

        /** Recogniser error → outcome. Never "wrong": missing pieces are UNAVAILABLE, silence is NOTHING_HEARD. */
        fun outcomeForError(error: Int): ReadAloudOutcome = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> ReadAloudOutcome.NOTHING_HEARD
            SpeechRecognizer.ERROR_AUDIO -> ReadAloudOutcome.TRY_AGAIN
            else -> ReadAloudOutcome.UNAVAILABLE // permissions, busy, language pack missing, network, client, server
        }
    }
}
