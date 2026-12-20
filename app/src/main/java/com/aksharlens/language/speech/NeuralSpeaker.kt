package com.aksharlens.language.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.contracts.SpeakerStatus
import com.aksharlens.core.contracts.SpeechRate
import com.aksharlens.core.debug.DevLog
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Natural offline voices bundled in the app: Piper voices (English "Lessac", Hindi "Rohan") run on
 * the phone by sherpa-onnx. Nothing is downloaded and no system voice needs installing.
 *
 * - Both voices load in the background when the speaker is created, with a short warm-up so the
 *   child's first word is quick. Requests made meanwhile wait and then play.
 * - One worker thread does all loading, synthesis and playback (espeak-ng is not thread safe).
 *   A new request replaces the one playing, like QUEUE_FLUSH: older jobs see a newer generation
 *   number and stop at the next check, and stop() cuts the audio at once.
 * - Model silence is trimmed to a fixed short lead-in and tail, edges are faded, and both voices
 *   are evened out in loudness ([PcmShaper]). speakParts() joins syllables with exact gaps.
 * - If a voice cannot load (missing assets, an old phone), that language falls back to Android's
 *   TextToSpeech ([fallbackFactory], created only if needed), so the app is never silent because
 *   of this class.
 * - The same text asked again within 600 ms is dropped (one speech per dwell), as before.
 * - Logs to DevLog tag "language". Words from the book are fine to log; never a child's name.
 */
class NeuralSpeaker(
    context: Context,
    private val fallbackFactory: () -> Speaker,
    nowMs: () -> Long = { System.currentTimeMillis() },
    /** Languages in the order their voices load (the family's language first). */
    loadOrder: List<Lang> = Lang.entries,
) : Speaker {

    private val app = context.applicationContext
    private val _status = MutableStateFlow(SpeakerStatus.INITIALISING)
    override val status: StateFlow<SpeakerStatus> = _status.asStateFlow()

    private val guard = RepeatGuard(now = nowMs)
    private val generation = AtomicInteger()
    private val engines = ConcurrentHashMap<Lang, OfflineTts>()
    /** When each loaded voice last spoke (uptime ms), so a voice nobody uses can be freed. */
    private val lastUsed = ConcurrentHashMap<Lang, Long>()
    private val failed: MutableSet<Lang> = ConcurrentHashMap.newKeySet()
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "akshar-voice").apply { priority = Thread.NORM_PRIORITY + 1 }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var shutDown = false
    @Volatile private var track: AudioTrack? = null
    @Volatile private var fallbackSpeaker: Speaker? = null
    @Volatile private var neuralPlaying = false
    private val fallbackLock = Any()

    init {
        val order = NeuralVoices.loadOrder(loadOrder)
        // The first voice loads alone. The others are queued only after it is ready, so a word
        // asked for meanwhile plays as soon as the first voice can say it, instead of waiting
        // for every voice. A word in a language not loaded yet loads its voice on the spot.
        submit {
            engine(order.first())
            submit {
                order.drop(1).forEach { engine(it) }
                if (_status.value == SpeakerStatus.INITIALISING) _status.value = SpeakerStatus.READY
            }
        }
    }

    // ---- Speaker -------------------------------------------------------------------------

    override fun isVoiceAvailable(lang: Lang): Boolean =
        lang !in failed || fallback().isVoiceAvailable(lang)

    /** Name of the voice used for [lang], for the parent's voice check. */
    fun voiceNameFor(lang: Lang): String? =
        if (lang !in failed) NeuralVoices.forLang(lang).displayName
        else (fallbackSpeaker as? AndroidTtsSpeaker)?.voiceNameFor(lang)

    override fun speak(text: String, lang: Lang, rate: SpeechRate) {
        val say = SpeakableText.forTts(text, lang)
        if (say.isBlank() || shutDown) return
        if (!guard.allow(say, lang)) return
        if (lang in failed) {
            stopNeural()
            fallback().speak(text, lang, rate)
            return
        }
        fallbackSpeaker?.stop()
        val job = generation.incrementAndGet()
        submit { play(job, listOf(SpeechStep.Say(say)), lang, rate) }
    }

    override fun speakParts(parts: List<String>, lang: Lang, gapMs: Long, rate: SpeechRate) {
        val plan = SpeechPlanner.plan(parts, lang, gapMs)
        if (plan.isEmpty() || shutDown) return
        guard.reset()
        if (lang in failed) {
            stopNeural()
            fallback().speakParts(parts, lang, gapMs, rate)
            return
        }
        fallbackSpeaker?.stop()
        val job = generation.incrementAndGet()
        submit { play(job, plan, lang, rate) }
    }

    override fun stop() {
        stopNeural()
        fallbackSpeaker?.stop()
        guard.reset()
    }

    /**
     * Frees both loaded voices (about 60 MB of native memory each) on the voice thread, so never
     * during synthesis. The next word reloads its voice; [failed] languages stay on the phone's voice.
     */
    override fun releaseModels() {
        if (shutDown) return
        // The app is hidden or Android needs memory: cut any sentence now, so the free below does
        // not wait behind it on the voice thread (audit3).
        stopNeural()
        submit {
            val freed = engines.keys.toList()
            freed.forEach { l -> engines.remove(l)?.let { runCatching { it.release() } } }
            lastUsed.clear()
            if (freed.isNotEmpty()) DevLog.i(TAG, "voices freed: ${freed.joinToString { it.bcp47 }}")
        }
    }

    /**
     * Frees every voice except [keep] that has not spoken for [IDLE_FREE_MS] (audit3). Both voices
     * load at start; a family that only uses one language gives the other one's memory back after
     * a short while instead of keeping it for the whole session. Voice thread only.
     */
    private fun freeIdle(keep: Lang) {
        val now = SystemClock.uptimeMillis()
        for (l in engines.keys.toList()) {
            if (l == keep || !VoiceIdle.shouldFree(lastUsed[l], now, IDLE_FREE_MS)) continue
            engines.remove(l)?.let { runCatching { it.release() } }
            lastUsed.remove(l)
            DevLog.i(TAG, "${l.bcp47} voice freed after ${IDLE_FREE_MS / 1000} s unused")
        }
    }

    override fun shutdown() {
        shutDown = true
        generation.incrementAndGet()
        cutAudio()
        fallbackSpeaker?.shutdown()
        scope.cancel()
        runCatching {
            worker.execute {
                runCatching { track?.release() }
                track = null
                engines.values.forEach { runCatching { it.release() } }
                engines.clear()
            }
            worker.shutdown()
        }
        _status.value = SpeakerStatus.UNAVAILABLE
        DevLog.i(TAG, "voices shut down")
    }

    // ---- Work on the voice thread ---------------------------------------------------------

    private fun submit(block: () -> Unit) {
        try {
            worker.execute {
                try {
                    block()
                } catch (t: Throwable) {
                    DevLog.e(TAG, "voice job failed", t)
                    if (_status.value == SpeakerStatus.SPEAKING) _status.value = SpeakerStatus.READY
                }
            }
        } catch (_: RejectedExecutionException) {
            // Shut down: nothing to say.
        }
    }

    private fun current(job: Int) = !shutDown && generation.get() == job

    /** Synthesises every step, joins them, and plays the result unless a newer request came in. */
    private fun play(job: Int, plan: List<SpeechStep>, lang: Lang, rate: SpeechRate) {
        try {
            synthesiseAndPlay(job, plan, lang, rate)
        } finally {
            // Whatever happened (nothing to say, an error), the latest request must not leave
            // the status stuck at SPEAKING from the one it replaced.
            if (current(job) && !neuralPlaying && _status.value == SpeakerStatus.SPEAKING) {
                _status.value = SpeakerStatus.READY
            }
        }
    }

    private fun synthesiseAndPlay(job: Int, plan: List<SpeechStep>, lang: Lang, rate: SpeechRate) {
        if (!current(job)) return
        val tts = engine(lang)
        if (tts != null) {
            lastUsed[lang] = SystemClock.uptimeMillis()
            freeIdle(keep = lang)
        }
        if (tts == null) {
            // The voice failed to load after this request was queued: hand it over.
            if (!current(job)) return
            val parts = plan.filterIsInstance<SpeechStep.Say>().map { it.text }
            val gap = plan.filterIsInstance<SpeechStep.Pause>().firstOrNull()?.ms ?: 0L
            if (parts.size == 1) fallback().speak(parts[0], lang, rate) else fallback().speakParts(parts, lang, gap, rate)
            return
        }
        val spec = NeuralVoices.forLang(lang)
        val speed = spec.speedFor[rate] ?: 1f
        val started = SystemClock.uptimeMillis()
        val pieces = ArrayList<FloatArray>()
        var gapMs = 0L
        for (step in plan) {
            if (!current(job)) return
            when (step) {
                is SpeechStep.Pause -> gapMs = step.ms
                is SpeechStep.Say -> {
                    // The callback lets a newer request stop a long synthesis early (0 = stop).
                    // It must be a SynthesisCallback, not a lambda: see that class.
                    val audio = tts.generateWithCallback(step.text, 0, speed, SynthesisCallback { current(job) })
                    pieces += PcmShaper.shape(audio.samples, audio.sampleRate)
                }
            }
        }
        val pcm = PcmShaper.join(pieces, gapMs, tts.sampleRate())
        if (!current(job) || pcm.isEmpty()) return
        DevLog.d(TAG, "speak ${lang.bcp47} rate=${rate.name.lowercase()} in ${SystemClock.uptimeMillis() - started} ms: " +
            plan.filterIsInstance<SpeechStep.Say>().joinToString(" | ") { it.text })
        output(job, pcm, tts.sampleRate())
    }

    /**
     * Streams [pcm] to the speaker in small non-blocking writes, so a newer request or stop() can
     * cut in at once (a blocking write on a paused track would never return).
     */
    private fun output(job: Int, pcm: FloatArray, sampleRate: Int) {
        val t = audioTrack(sampleRate) ?: return
        t.pause()
        t.flush()
        t.play()
        neuralPlaying = true
        _status.value = SpeakerStatus.SPEAKING
        try {
            val startHead = t.playbackHeadPosition
            // Silence after the speech pushes the last samples through the buffer: some phones
            // only start a stream once its buffer is full, which a very short sound never does.
            val out = pcm.copyOf(pcm.size + t.bufferSizeInFrames)
            val chunk = sampleRate / 20 // 50 ms
            var at = 0
            val writeDeadline = SystemClock.uptimeMillis() + out.size * 1000L / sampleRate + 1_000
            while (at < out.size && current(job) && SystemClock.uptimeMillis() < writeDeadline) {
                // Stop feeding once the speech itself has been heard; the padding is only a push.
                if (at >= pcm.size && t.playbackHeadPosition - startHead >= pcm.size) break
                val n = t.write(out, at, minOf(chunk, out.size - at), AudioTrack.WRITE_NON_BLOCKING)
                if (n < 0) {
                    DevLog.w(TAG, "audio write error $n")
                    break
                }
                if (n == 0) SystemClock.sleep(10) else at += n
            }
            // Wait until the last sample has actually been heard before saying READY.
            val playDeadline = SystemClock.uptimeMillis() + pcm.size * 1000L / sampleRate + 500
            while (current(job) && t.playbackHeadPosition - startHead < pcm.size && SystemClock.uptimeMillis() < playDeadline) {
                SystemClock.sleep(15)
            }
        } finally {
            neuralPlaying = false
            if (current(job)) {
                t.pause()
                if (_status.value == SpeakerStatus.SPEAKING) _status.value = SpeakerStatus.READY
            }
        }
    }

    private fun audioTrack(sampleRate: Int): AudioTrack? {
        track?.let { if (it.sampleRate == sampleRate) return it else it.release() }
        return runCatching {
            val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(minBuf, sampleRate * 4 / 5)) // >= 200 ms of float samples
                .build()
        }.onFailure { DevLog.e(TAG, "audio output failed", it) }.getOrNull().also { track = it }
    }

    /**
     * The loaded voice for [lang], loading it on first use. Null if it cannot load; that language
     * then uses the fallback for the rest of the session. Voice thread only.
     */
    private fun engine(lang: Lang): OfflineTts? {
        engines[lang]?.let { return it }
        if (lang in failed || shutDown) return null
        val spec = NeuralVoices.forLang(lang)
        // sherpa-onnx ends the whole process on some native errors (e.g. espeak-ng failing to
        // start). A marker that outlives such a crash keeps the app from crashing on every start:
        // after two loads in a row that never finished, this language uses the phone's voice.
        // A load is also cut short when the app is simply closed or swiped away while it runs, so
        // the block is not forever: a new install of the app, or a day later, tries again.
        val unfinished = File(app.noBackupFilesDir, "voices/loading-${lang.name.lowercase()}")
        val installedAt = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        var crashes = runCatching { unfinished.readText().trim().toInt() }.getOrDefault(0)
        if (crashes > 0 && VoiceLoadGuard.retryAgain(unfinished.lastModified(), installedAt, System.currentTimeMillis())) {
            DevLog.i(TAG, "${lang.bcp47} built-in voice: trying again after $crashes unfinished loads")
            crashes = 0
        }
        if (crashes >= MAX_UNFINISHED_LOADS) {
            failed += lang
            DevLog.w(TAG, "${lang.bcp47} built-in voice stopped the app $crashes times while loading; using the phone's voice")
            return null
        }
        runCatching { unfinished.parentFile?.mkdirs(); unfinished.writeText("${crashes + 1}") }
        return runCatching {
            val started = SystemClock.uptimeMillis()
            val data = espeakData()
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = spec.modelAsset,
                        tokens = spec.tokensAsset,
                        dataDir = data.absolutePath,
                    ),
                    numThreads = THREADS,
                    debug = false,
                    provider = "cpu",
                ),
            )
            OfflineTts(app.assets, config).also { tts ->
                // Warm-up: ONNX Runtime's first run is several times slower than the rest.
                tts.generate(if (lang == Lang.HINDI) "अ" else "a", 0, 1f)
                engines[lang] = tts
                lastUsed[lang] = SystemClock.uptimeMillis()
                DevLog.i(TAG, "${lang.bcp47} voice ${spec.displayName} ready in ${SystemClock.uptimeMillis() - started} ms")
            }
        }.onFailure {
            failed += lang
            DevLog.e(TAG, "${lang.bcp47} built-in voice failed, using the phone's voice", it)
        }.getOrNull().also {
            // Finished (loaded or failed cleanly): not a crash.
            unfinished.delete()
            DevLog.metric("language.voices", Lang.entries.joinToString { l -> "${l.bcp47}=${if (l in failed) "phone" else "built-in"}" })
        }
    }

    /**
     * Copies the trimmed espeak-ng-data from assets to app files once (espeak-ng reads files, not
     * assets). Checks every file afterwards: sherpa-onnx ends the whole process if espeak-ng
     * cannot start, so a half-copied folder must never reach it.
     */
    private fun espeakData(): File {
        val root = File(app.noBackupFilesDir, "voices/${NeuralVoices.ESPEAK_DIR}")
        val marker = File(root, ".ready-${NeuralVoices.ESPEAK_VERSION}")
        if (!marker.exists() || !complete(root)) {
            root.deleteRecursively()
            for (name in NeuralVoices.ESPEAK_FILES) {
                val out = File(root, name)
                out.parentFile?.mkdirs()
                app.assets.open("${NeuralVoices.ASSET_ROOT}/${NeuralVoices.ESPEAK_DIR}/$name").use { input ->
                    out.outputStream().use { input.copyTo(it, 64 * 1024) }
                }
            }
            check(complete(root)) { "espeak-ng-data incomplete after copy" }
            marker.createNewFile()
        }
        return root
    }

    private fun complete(root: File) = NeuralVoices.ESPEAK_FILES.all { File(root, it).length() > 0 }

    // ---- Stopping and the fallback --------------------------------------------------------

    private fun stopNeural() {
        generation.incrementAndGet()
        cutAudio()
        if (_status.value == SpeakerStatus.SPEAKING) _status.value = SpeakerStatus.READY
    }

    /** Silences the current sound at once (safe from any thread). */
    private fun cutAudio() {
        track?.let { t -> runCatching { t.pause(); t.flush() } }
    }

    /** Android TextToSpeech, created the first time a built-in voice is missing. */
    private fun fallback(): Speaker = fallbackSpeaker ?: synchronized(fallbackLock) {
        fallbackSpeaker ?: fallbackFactory().also { fb ->
            fallbackSpeaker = fb
            // While the fallback talks, our status follows it.
            scope.launch {
                fb.status.collect { s ->
                    when {
                        s == SpeakerStatus.SPEAKING -> _status.value = SpeakerStatus.SPEAKING
                        !neuralPlaying && _status.value == SpeakerStatus.SPEAKING -> _status.value = SpeakerStatus.READY
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "language"

        /** Two threads: synthesis of a word takes ~0.1 s, and the camera and OCR need the rest. */
        const val THREADS = 2

        /** Loads that ended the process before finishing, after which a voice is not tried again. */
        const val MAX_UNFINISHED_LOADS = 2

        /** A loaded voice that has not spoken for this long is freed when the other one speaks. */
        const val IDLE_FREE_MS = 90_000L
    }
}
