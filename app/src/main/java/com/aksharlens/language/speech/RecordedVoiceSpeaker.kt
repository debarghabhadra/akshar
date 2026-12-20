package com.aksharlens.language.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.contracts.SpeakerStatus
import com.aksharlens.core.contracts.SpeechRate
import com.aksharlens.core.debug.DevLog
import kotlinx.coroutines.flow.StateFlow

/**
 * Natural recorded voices first, the built-in voice for everything else (docs/VOICES.md, "Recorded clips").
 *
 * Fixed lines (child guides, Quick Check, lesson words, everyday English words) were recorded once with
 * ElevenLabs and ship in `assets/voice/` (voices: "Devi, the engaging tutor" for English and "Devi,
 * encouraging and motivating" for Hindi). When [speak] is asked for a line that has a clip, the clip plays;
 * letters and syllables are recorded too, so [speakParts] plays the clips one after another when every part has
 * one. Any other line, or a part list with an unrecorded part, goes to [inner] exactly as before (never two voices
 * in one word).
 * Nothing is downloaded: the clips are plain files inside the APK.
 *
 * Same rules as the built-in voice: a new request replaces the one playing, [stop] cuts the sound at once,
 * and the same line within 600 ms is dropped (one speech per dwell).
 */
class RecordedVoiceSpeaker(
    context: Context,
    private val inner: Speaker,
    private val clips: VoiceClips,
    now: () -> Long = SystemClock::elapsedRealtime,
) : Speaker {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val guard = RepeatGuard(now = now)
    private var player: MediaPlayer? = null // touched on the main thread only
    @Volatile private var shutDown = false

    override val status: StateFlow<SpeakerStatus> get() = inner.status

    /**
     * Whether [lang] can be spoken: the voice that says every line without a recording. The
     * recordings only cover fixed lines, so they must not hide a voice that failed (audit3 CT-22).
     */
    override fun isVoiceAvailable(lang: Lang): Boolean = inner.isVoiceAvailable(lang)

    private var gen = 0 // bumped on every new request; a clip chain stops when it no longer matches (main thread)

    override fun speak(text: String, lang: Lang, rate: SpeechRate) {
        if (shutDown) return
        val asset = clips.findSayable(text, lang)
        if (asset == null) {
            onMain { gen++; release() }
            inner.speak(text, lang, rate)
            return
        }
        if (!guard.allow(VoiceClips.key(text), lang)) return
        inner.stop()
        onMain { gen++; play(asset, text, lang, rate) }
    }

    override fun speakParts(parts: List<String>, lang: Lang, gapMs: Long, rate: SpeechRate) {
        if (shutDown) return
        guard.reset()
        val chain = clips.forParts(parts, lang)
        if (chain == null) {
            onMain { release() }
            inner.speakParts(parts, lang, gapMs, rate)
            return
        }
        inner.stop()
        onMain {
            release()
            val mine = ++gen
            fun step(i: Int) {
                if (gen != mine || shutDown || i >= chain.size) return
                val (part, asset) = chain[i]
                play(asset, part, lang, rate) {
                    if (gen == mine) main.postDelayed({ step(i + 1) }, gapMs.coerceAtLeast(0))
                }
            }
            step(0)
        }
    }

    override fun stop() {
        onMain { gen++; release() }
        inner.stop()
        guard.reset()
    }

    override fun releaseModels() = inner.releaseModels()

    override fun shutdown() {
        shutDown = true
        onMain { gen++; release() }
        inner.shutdown()
    }

    private fun play(asset: String, text: String, lang: Lang, rate: SpeechRate, onDone: () -> Unit = {}) {
        release()
        if (shutDown) return
        val mp = MediaPlayer()
        player = mp
        try {
            app.assets.openFd(asset).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            mp.setOnPreparedListener { if (player === it) it.start() }
            mp.setOnCompletionListener { if (player === it) { release(); onDone() } }
            mp.setOnErrorListener { p, what, extra ->
                DevLog.w(TAG, "clip failed ($what/$extra), built-in voice instead: $text")
                if (player === p) { release(); inner.speak(text, lang, rate); onDone() }
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            DevLog.w(TAG, "clip missing ($asset), built-in voice instead: ${e.javaClass.simpleName}")
            release()
            inner.speak(text, lang, rate)
            onDone() // a syllable chain goes on instead of stopping at the missing clip (CT-22)
        }
    }

    private fun release() {
        val p = player ?: return
        player = null
        runCatching { p.stop() }
        runCatching { p.release() }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    companion object {
        private const val TAG = "language"
        const val MANIFEST = "voice/clips.tsv"

        /**
         * Reads the recorded clips: words, guides and sentences from `voice/clips.tsv`, then letters and syllables
         * from the alphabet bundle (`audio/alphabet/manifest.json`), which wins where both have a line. An app built
         * without either just gets fewer clips.
         */
        fun loadClips(context: Context): VoiceClips {
            val lines = try {
                context.assets.open(MANIFEST).bufferedReader(Charsets.UTF_8).use { VoiceClips.parseEntries(it.readText()) }
            } catch (e: Exception) {
                DevLog.w(TAG, "no recorded voice clips (${e.javaClass.simpleName})"); emptyList()
            }
            val alphabet = try {
                context.assets.open(AlphabetAudio.MANIFEST).bufferedReader(Charsets.UTF_8).use { AlphabetAudio.parse(it.readText()) }
                    .also { DevLog.i(TAG, "alphabet audio: ${it.entries.size} keys, ${it.skipped.size} left to the built-in voice (${it.licenseStatus})") }
                    .entries
            } catch (e: Exception) {
                DevLog.w(TAG, "no alphabet audio (${e.javaClass.simpleName})"); emptyList()
            }
            return VoiceClips(lines + alphabet).also { DevLog.i(TAG, "recorded voice clips: ${it.size}") }
        }
    }
}
