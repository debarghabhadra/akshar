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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
 * [ReadAloudMatcher]) and one limited to the expected word (kinder to young voices). Either
 * hearing the word counts. Listening stops when the child stops speaking, or after maxListenMs.
 * DevLog gets the expected word and the outcome only, never what was heard.
 */
class VoskReadAloudChecker(context: Context) : ReadAloudChecker {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val models = ConcurrentHashMap<Lang, CompletableDeferred<Model?>>()
    /** Each listen holds a ticket; [cancel] makes every earlier ticket stale. */
    private val tickets = ListenTickets()

    /** Read once: whether the models were packed into this APK (they are not in git). */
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

    private fun model(lang: Lang): CompletableDeferred<Model?> = models.getOrPut(lang) {
        CompletableDeferred<Model?>().also { d ->
            scope.launch {
                d.complete(
                    runCatching {
                        val started = SystemClock.uptimeMillis()
                        val dir = unpack(dirName(lang))
                        Model(dir.absolutePath).also {
                            DevLog.i(TAG, "speech model ${lang.bcp47} ready in ${SystemClock.uptimeMillis() - started} ms")
                        }
                    }.onFailure { DevLog.e(TAG, "speech model ${lang.bcp47} failed", it) }.getOrNull(),
                )
            }
        }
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
        val model = model(lang).await() ?: return ReadAloudOutcome.UNAVAILABLE
        val ticket = tickets.take()
        return withContext(Dispatchers.IO) {
            val job = coroutineContext
            // Stops when cancel() is called, or when the caller's coroutine is cancelled
            // (the screen was left), so the mic never stays on after Teach Ollie closes.
            val keepGoing = { tickets.isCurrent(ticket) && job.isActive }
            // The mic can be busy for a moment (e.g. right after another app or listen): try twice.
            val outcome = listen(model, expected, lang, maxListenMs, keepGoing)
                ?: run { delay(400); listen(model, expected, lang, maxListenMs, keepGoing) }
                ?: ReadAloudOutcome.UNAVAILABLE
            job.ensureActive()
            DevLog.i(TAG, "read-aloud \"$expected\" -> $outcome")
            outcome
        }
    }

    /** One listen. Null when the microphone could not be opened. */
    @SuppressLint("MissingPermission") // checked in check()
    private fun listen(model: Model, expected: String, lang: Lang, maxListenMs: Long, keepGoing: () -> Boolean): ReadAloudOutcome? {
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return null
        val record = runCatching {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, RATE))
        }.getOrNull() ?: return null
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        val target = ReadAloudMatcher.normalise(expected, lang)
        val heard = ArrayList<String>()
        var limitedHeard = ""
        var free: Recognizer? = null
        var limited: Recognizer? = null
        var stopped = false
        try {
            // Created inside try, so the microphone is always released if one fails.
            free = Recognizer(model, RATE.toFloat()).apply { setMaxAlternatives(5) }
            limited = runCatching { Recognizer(model, RATE.toFloat(), VoskJson.grammar(target)) }.getOrNull()
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) return null
            val buf = ShortArray(RATE / 10) // 100 ms
            val start = SystemClock.uptimeMillis()
            var spoke = false
            while (SystemClock.uptimeMillis() - start < maxListenMs) {
                if (!keepGoing()) { stopped = true; break }
                val n = record.read(buf, 0, buf.size)
                if (n <= 0) continue
                val ended = free.acceptWaveForm(buf, n)
                limited?.acceptWaveForm(buf, n)
                if (!spoke) spoke = VoskJson.partial(free.partialResult).isNotBlank()
                if (ended) {
                    heard += VoskJson.texts(free.result)
                    if (heard.any { it.isNotBlank() }) break // the child said something and stopped
                }
            }
            heard += VoskJson.texts(free.finalResult)
            limitedHeard = limited?.let { VoskJson.texts(it.finalResult).firstOrNull() }.orEmpty()
        } finally {
            runCatching { record.stop() }
            record.release()
            free?.close()
            limited?.close()
        }
        if (stopped || !keepGoing()) return ReadAloudOutcome.NOTHING_HEARD
        return VoskJson.combine(target, heard, limitedHeard, lang)
    }

    override fun cancel() {
        tickets.cancel()
    }

    companion object {
        private const val TAG = "language"
        private const val RATE = 16_000
        private const val MODEL_VERSION = "hi-0.22_en-in-0.4"
        fun dirName(lang: Lang) = if (lang == Lang.HINDI) "hi" else "en"
    }
}

/**
 * Listen tickets: a listen is current until [cancel] is called after it started. Replaces a single
 * shared flag, which a new listen reset and so could bring an old, cancelled listen back to life.
 */
class ListenTickets {
    private val generation = AtomicInteger()
    fun take(): Int = generation.get()
    fun isCurrent(ticket: Int): Boolean = generation.get() == ticket
    fun cancel() { generation.incrementAndGet() }
}

/** Whether the Vosk models were packed into the APK: assets/vosk/files.txt lists them. */
object VoskAssets {
    fun packed(voskFolder: Array<String>?): Boolean = voskFolder?.contains("files.txt") == true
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
     * MATCHED if the limited recogniser heard the word or the free one did; CLOSE / TRY_AGAIN
     * from the free hypotheses; NOTHING_HEARD when nothing at all was heard.
     */
    fun combine(target: String, free: List<String>, limited: String, lang: com.aksharlens.core.contracts.Lang): ReadAloudOutcome {
        val lim = ReadAloudMatcher.normalise(limited, lang).replace(" ", "")
        if (lim.isNotEmpty() && lim == target.replace(" ", "")) return ReadAloudOutcome.MATCHED
        val fromFree = ReadAloudMatcher.outcome(target, free, lang)
        if (fromFree == ReadAloudOutcome.NOTHING_HEARD && limited.isNotBlank()) return ReadAloudOutcome.TRY_AGAIN
        return fromFree
    }
}
