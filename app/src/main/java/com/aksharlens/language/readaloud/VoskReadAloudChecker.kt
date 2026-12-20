package com.aksharlens.language.readaloud

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadAloudChecker
import com.aksharlens.core.contracts.ReadAloudOutcome
import com.aksharlens.core.debug.DevLog
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer

/**
 * Read-aloud check with speech models bundled in the app (Vosk, Apache 2.0):
 * assets/vosk/hi = vosk-model-small-hi-0.22, assets/vosk/en = vosk-model-small-en-in-0.4.
 * Nothing is downloaded and the child's voice never leaves the phone; this works on every phone,
 * with no Google speech pack needed.
 *
 * Each listen feeds the same audio to two recognisers: a free one (what was said, checked with
 * [ReadAloudMatcher], top guess only) and one limited to the expected word. The limited one
 * guesses the word for almost any sound, so it only counts when the free one agrees.
 * The free recogniser also gives a confidence for each word; words it was unsure of (below
 * [VoskJson.MIN_WORD_CONF]) are left out, because a small model forces almost any sound into
 * some word it knows, and that word was sometimes the expected one. Listening stops when the child stops speaking, or after maxListenMs.
 * DevLog gets the expected word and the outcome only, never what was heard.
 */
class VoskReadAloudChecker(context: Context) : ReadAloudChecker {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val models = ConcurrentHashMap<Lang, CompletableDeferred<Model?>>()
    /** One listen at a time: a second tap (or a language switch) ends the first listen cleanly. */
    private val micLock = Mutex()
    /** Each listen holds a ticket; a newer listen or [cancel] makes every earlier ticket stale. */
    private val tickets = ListenTickets()

    /** Read once: whether the models were packed into this APK (prepareVoskAssets at build time). */
    private val modelsPacked: Boolean by lazy {
        VoskAssets.packed(runCatching { app.assets.list("vosk") }.getOrNull())
            .also { if (!it) DevLog.w(TAG, "speech models not in this APK (assets/vosk/files.txt missing); mic hidden") }
    }

    init {
        runCatching { LibVosk.setLogLevel(LogLevel.WARNINGS) }
    }

    /**
     * True when the speech models were packed into this APK. Also starts unpacking and loading
     * that language's model in the background (once), so the first tap on the mic is quick.
     * False (and nothing is loaded) when the APK was built without them, so Teach Ollie hides
     * the mic instead of offering one that can never hear.
     */
    override fun isAvailable(lang: Lang): Boolean {
        if (!modelsPacked) return false
        model(lang)
        return true
    }

    private fun hasMicPermission() =
        app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /**
     * Frees every loaded speech model, after any listen still running (models are only used under
     * [micLock]). The Hindi model alone takes well over 100 MB of native memory once loaded.
     */
    override fun release() {
        scope.launch { micLock.withLock { freeModels { true } } }
    }

    /** Removes the models [which] selects and closes each one once it has finished loading. */
    private fun freeModels(which: (Lang) -> Boolean) {
        for (lang in models.keys.filter(which)) {
            val d = models.remove(lang) ?: continue
            scope.launch { runCatching { d.await()?.close() } }
            DevLog.i(TAG, "speech model ${lang.bcp47} freed")
        }
    }

    private fun model(lang: Lang): CompletableDeferred<Model?> {
        models[lang]?.let { return it }
        val d = CompletableDeferred<Model?>()
        // In the map before loading starts, so the load below can tell whether it is still wanted.
        models.putIfAbsent(lang, d)?.let { return it }
        // Only one language's model stays loaded: switching language frees the other one
        // (after any listen still using it) instead of keeping both in memory for good.
        scope.launch { micLock.withLock { freeModels { it != lang } } }
        scope.launch {
            // Still wanted? A screen closed (or the language changed) before loading began, or
            // while the files were unpacked: then the 100+ MB model is never built (audit3).
            fun stillWanted() = models[lang] === d
            d.complete(
                runCatching {
                    if (!stillWanted()) return@runCatching null
                    val started = SystemClock.uptimeMillis()
                    val dir = unpack(dirName(lang))
                    if (!stillWanted()) return@runCatching null
                    Model(dir.absolutePath).also {
                        DevLog.i(TAG, "speech model ${lang.bcp47} ready in ${SystemClock.uptimeMillis() - started} ms")
                    }
                }.onFailure { DevLog.e(TAG, "speech model ${lang.bcp47} failed", it) }.getOrNull(),
            )
        }
        return d
    }

    /** Copies assets/vosk/<name> to app files once (Vosk reads models from files, not assets). */
    private fun unpack(name: String): File {
        val root = File(app.filesDir, "vosk/$name")
        val marker = File(root, ".ready-$MODEL_VERSION")
        if (marker.exists()) return root
        root.deleteRecursively()
        val files = app.assets.open("vosk/files.txt").bufferedReader().readLines()
            .filter { it.startsWith("vosk/$name/") }
        for (path in files) {
            val out = File(app.filesDir, path)
            out.parentFile?.mkdirs()
            app.assets.open(path).use { input -> out.outputStream().use { input.copyTo(it, 64 * 1024) } }
        }
        marker.createNewFile()
        return root
    }

    override suspend fun check(expected: String, lang: Lang, maxListenMs: Long): ReadAloudOutcome {
        if (!hasMicPermission()) {
            DevLog.i(TAG, "read-aloud: no mic permission")
            return ReadAloudOutcome.UNAVAILABLE
        }
        if (!modelsPacked) return ReadAloudOutcome.UNAVAILABLE
        val ticket = tickets.take() // ends any listen still running
        return micLock.withLock {
            if (!tickets.isCurrent(ticket)) return@withLock ReadAloudOutcome.NOTHING_HEARD
            withContext(Dispatchers.IO) {
                // The mic can be busy for a moment (e.g. right after another app or listen): try twice.
                val outcome = listen(model(lang), expected, lang, maxListenMs, ticket)
                    ?: run { delay(400); listen(model(lang), expected, lang, maxListenMs, ticket) }
                    ?: ReadAloudOutcome.UNAVAILABLE
                // Leaving the screen cancels the caller: stop here, never report a result.
                ensureActive()
                DevLog.i(TAG, "read-aloud \"$expected\" -> $outcome")
                outcome
            }
        }
    }

    /**
     * One listen. Null when the microphone could not be opened.
     *
     * Recording starts at once, even while the model is still unpacking on the first use, and the
     * audio is kept, so the child's first word is never lost. When the model is ready the kept
     * audio is fed first, then live audio.
     */
    @SuppressLint("MissingPermission") // checked in check()
    private suspend fun listen(
        modelReady: CompletableDeferred<Model?>,
        expected: String,
        lang: Lang,
        maxListenMs: Long,
        ticket: Int,
    ): ReadAloudOutcome? {
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return null
        val record = runCatching {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, RATE))
        }.getOrNull() ?: return null
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        var free: Recognizer? = null
        var limited: Recognizer? = null
        val target = ReadAloudMatcher.normalise(expected, lang)
        val heard = ArrayList<String>()
        var limitedHeard = ""
        var unsure = false // the free recogniser heard words it was not sure of
        val voice = VoiceActivity()
        try {
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) return null
            val backlog = ArrayList<ShortArray>()
            val start = SystemClock.uptimeMillis()
            var readyAt = -1L
            var errors = 0
            // Stops when cancel() is called, a newer listen starts, or the caller's coroutine is
            // cancelled (the screen was left), so the mic never stays on after Teach Ollie closes.
            val job = currentCoroutineContext()
            while (tickets.isCurrent(ticket) && job.isActive) {
                val now = SystemClock.uptimeMillis()
                // Listen for maxListenMs, and always at least 2.5 s after the model is ready.
                val until = if (readyAt < 0) start + HARD_CAP_MS else maxOf(start + maxListenMs, readyAt + 2_500)
                if (now - start >= HARD_CAP_MS || now >= until) break
                val buf = ShortArray(RATE / 10) // 100 ms
                val n = record.read(buf, 0, buf.size)
                if (n <= 0) {
                    if (++errors > 20) break // the mic stopped giving audio
                    continue
                }
                voice.add(buf, n)
                val chunk = if (n == buf.size) buf else buf.copyOf(n)
                if (free == null) {
                    if (modelReady.isCompleted) {
                        val model = modelReady.await() ?: return ReadAloudOutcome.UNAVAILABLE
                        readyAt = now
                        free = Recognizer(model, RATE.toFloat()).apply { setWords(true) }
                        limited = runCatching { Recognizer(model, RATE.toFloat(), VoskJson.grammar(target)) }.getOrNull()
                        backlog += chunk
                        var ended = false
                        for (b in backlog) {
                            if (free.acceptWaveForm(b, b.size)) { val r = free.result; heard += VoskJson.sure(r); unsure = unsure || VoskJson.hasUnsure(r); ended = heard.isNotEmpty() || unsure }
                            limited?.acceptWaveForm(b, b.size)
                            if (ended) break
                        }
                        backlog.clear()
                        if (ended) break
                    } else {
                        backlog += chunk
                    }
                    continue
                }
                val ended = free.acceptWaveForm(chunk, chunk.size)
                limited?.acceptWaveForm(chunk, chunk.size)
                if (ended) {
                    val r = free.result
                    heard += VoskJson.sure(r)
                    unsure = unsure || VoskJson.hasUnsure(r)
                    if (heard.isNotEmpty() || unsure) break // the child said something and stopped
                }
            }
            if (!tickets.isCurrent(ticket)) return ReadAloudOutcome.NOTHING_HEARD
            if (free == null) {
                // Model never became ready within the cap.
                DevLog.i(TAG, "read-aloud: model not ready in time")
                return ReadAloudOutcome.UNAVAILABLE
            }
            val last = free.finalResult
            heard += VoskJson.sure(last)
            unsure = unsure || VoskJson.hasUnsure(last)
            limitedHeard = limited?.let { VoskJson.texts(it.finalResult).firstOrNull() }.orEmpty()
        } finally {
            runCatching { record.stop() }
            record.release()
            free?.close()
            limited?.close()
        }
        if (!tickets.isCurrent(ticket) || !currentCoroutineContext().isActive) return ReadAloudOutcome.NOTHING_HEARD
        return VoskJson.combine(target, heard, limitedHeard, lang, voiced = voice.voiced(), unsure = unsure)
    }

    override fun cancel() {
        tickets.cancel()
    }

    companion object {
        private const val TAG = "language"
        private const val RATE = 16_000
        /** Longest a listen can run, including first-use model unpacking. */
        private const val HARD_CAP_MS = 20_000L
        private const val MODEL_VERSION = "hi-0.22_en-in-0.4"
        fun dirName(lang: Lang) = if (lang == Lang.HINDI) "hi" else "en"
    }
}

/**
 * Listen tickets: a listen is current until a newer listen starts or [cancel] is called. Taking a
 * ticket ends every earlier listen, and nothing brings a cancelled listen back to life.
 */
class ListenTickets {
    private val generation = AtomicInteger()
    fun take(): Int = generation.incrementAndGet()
    fun isCurrent(ticket: Int): Boolean = generation.get() == ticket
    fun cancel() { generation.incrementAndGet() }
}

/** Whether the Vosk models were packed into the APK: assets/vosk/files.txt lists them. */
object VoskAssets {
    fun packed(voskFolder: Array<String>?): Boolean = voskFolder?.contains("files.txt") == true
}

/**
 * Was there any voice at all? Counts 100 ms chunks clearly louder than the quietest part of the
 * listen (the room). Pure Kotlin. Used so that hum or a tap on the table never counts as the word.
 */
class VoiceActivity {
    private val levels = ArrayList<Double>()

    fun add(buf: ShortArray, n: Int) {
        if (n <= 0) return
        var sum = 0.0
        for (i in 0 until n) { val v = buf[i].toDouble(); sum += v * v }
        levels += kotlin.math.sqrt(sum / n)
    }

    fun addLevel(rms: Double) { levels += rms }

    /** True when at least 3 chunks (300 ms) are loud enough and well above the room level. */
    fun voiced(): Boolean {
        if (levels.isEmpty()) return false
        val floor = levels.sorted()[levels.size / 10]
        val loud = levels.count { it >= MIN_RMS && it >= floor * 3 }
        return loud >= 3
    }

    companion object {
        /** About -50 dBFS; a quiet child near the phone is well above this. */
        const val MIN_RMS = 100.0
    }
}

/** Vosk JSON in and out, pure Kotlin (no org.json, so it is unit-tested on the JVM). */
object VoskJson {
    /** Only the expected word, or "[unk]" for anything else. */
    fun grammar(word: String): String =
        "[" + (listOf(word) + word.split(' ').filter { it.isNotBlank() }).distinct().joinToString(",") { quote(it) } + ",\"[unk]\"]"

    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private val TEXT = Regex("\"text\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    private val PARTIAL = Regex("\"partial\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")

    /** Every "text" in a result (one, or one per alternative), "[unk]" removed. */
    fun texts(json: String?): List<String> =
        TEXT.findAll(json.orEmpty()).map { unescape(it.groupValues[1]).replace("[unk]", "").trim() }.filter { it.isNotEmpty() }.toList()

    /**
     * Only the recogniser's top guess. Its lower alternatives often include the expected word even
     * when the child said something else, so they must never count as reading the word.
     */
    fun best(json: String?): List<String> = texts(json).take(1)

    /** Below this, the free recogniser was guessing: that word does not count either way. */
    const val MIN_WORD_CONF = 0.6

    private val WORD = Regex("\\{[^{}]*\"word\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"[^{}]*\\}")
    private val CONF = Regex("\"conf\"\\s*:\\s*([0-9.eE+-]+)")

    /** Each word of a result with its confidence (setWords(true)). Empty when the result has none. */
    fun words(json: String?): List<Pair<String, Double>> =
        WORD.findAll(json.orEmpty()).map { m ->
            unescape(m.groupValues[1]) to (CONF.find(m.value)?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0)
        }.filter { it.first.isNotBlank() && it.first != "[unk]" }.toList()

    /**
     * The top guess with only the words the recogniser was sure of. A result without word
     * confidences (older format) is used as it is.
     */
    fun sure(json: String?): List<String> {
        val words = words(json)
        if (words.isEmpty()) return best(json)
        val text = words.filter { it.second >= MIN_WORD_CONF }.joinToString(" ") { it.first }
        return if (text.isBlank()) emptyList() else listOf(text)
    }

    /** Whether the result had a word the recogniser was unsure of (so something was said). */
    fun hasUnsure(json: String?): Boolean = words(json).any { it.second < MIN_WORD_CONF }

    fun partial(json: String?): String = PARTIAL.find(json.orEmpty())?.let { unescape(it.groupValues[1]) }.orEmpty()

    private fun unescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'u' -> if (i + 5 < s.length) { sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 6; continue }
                    'n' -> { sb.append('\n'); i += 2; continue }
                    else -> { sb.append(n); i += 2; continue }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    /**
     * MATCHED when the free recogniser heard the word, or heard something close and the limited
     * one heard the word. The limited one alone never counts: it guesses the word for almost any
     * sound, which let wrongly read words pass. CLOSE / TRY_AGAIN otherwise from the free
     * hypotheses; NOTHING_HEARD when nothing at all was heard.
     */
    fun combine(
        target: String,
        free: List<String>,
        limited: String,
        lang: com.aksharlens.core.contracts.Lang,
        voiced: Boolean = true,
        unsure: Boolean = false,
    ): ReadAloudOutcome {
        // The word-only recogniser guesses the word for almost any sound, so trust it only when a
        // voice was actually there.
        if (!voiced && free.isEmpty()) return ReadAloudOutcome.NOTHING_HEARD
        val lim = ReadAloudMatcher.normalise(limited, lang).replace(" ", "")
        val fromFree = ReadAloudMatcher.outcome(target, free, lang)
        if (fromFree == ReadAloudOutcome.CLOSE && voiced && lim.isNotEmpty() && lim == target.replace(" ", "")) return ReadAloudOutcome.MATCHED
        // Something was said (word-only guess, or words the free one was unsure of), but not the word.
        if (fromFree == ReadAloudOutcome.NOTHING_HEARD && (limited.isNotBlank() || unsure)) return ReadAloudOutcome.TRY_AGAIN
        return fromFree
    }
}
