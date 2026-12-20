package com.aksharlens.language.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.contracts.SpeakerStatus
import com.aksharlens.core.contracts.SpeechRate
import com.aksharlens.core.contracts.WordDecoder
import com.aksharlens.core.debug.DevLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Offline TTS (TASKS B6): Android TextToSpeech with hi-IN / en-IN voices, soft rate 0.8.
 *
 * - Only voices that are installed and need no network are used (privacy rule), so it works in
 *   airplane mode with pre-installed voices.
 * - Requests made while the engine is starting are kept (the last one) and played once it is ready.
 * - Voice missing: status becomes VOICE_MISSING and nothing crashes. For Hindi, if an English voice
 *   exists, the word is said from its phonetic line ("kitaab") so the child still hears something.
 * - The same text asked again within 600 ms is dropped (one speech per dwell).
 * - Logs to DevLog tag "language". Words from the book are fine to log; never a child's name.
 */
class AndroidTtsSpeaker(
    context: Context,
    private val decoder: WordDecoder? = null,
    nowMs: () -> Long = { System.currentTimeMillis() },
) : Speaker {

    private val _status = MutableStateFlow(SpeakerStatus.INITIALISING)
    override val status: StateFlow<SpeakerStatus> = _status.asStateFlow()

    private val ids = AtomicInteger()
    private val guard = RepeatGuard(now = nowMs)
    private val lock = Any()

    @Volatile private var ready = false
    @Volatile private var lastUtteranceId: String? = null
    private var pending: (() -> Unit)? = null
    private var voices: List<VoiceInfo> = emptyList()
    private val chosen = mutableMapOf<Lang, VoiceInfo?>()

    private val tts: TextToSpeech

    private fun onInit(result: Int) {
        if (result != TextToSpeech.SUCCESS) {
            DevLog.e(TAG, "TTS init failed ($result)")
            _status.value = SpeakerStatus.UNAVAILABLE
            return
        }
        runCatching {
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
        }
        tts.setOnUtteranceProgressListener(listener)
        voices = readVoices()
        Lang.entries.forEach { lang ->
            val v = VoicePicker.pick(voices, lang)
            chosen[lang] = v
            if (v == null) DevLog.w(TAG, "no offline ${lang.bcp47} voice installed") else DevLog.i(TAG, "${lang.bcp47} voice: ${v.name}")
        }
        DevLog.i(TAG, "TTS ready, engine=${tts.defaultEngine}, voices=${voices.size}")
        DevLog.metric("language.voices", Lang.entries.joinToString { "${it.bcp47}=${if (chosen[it] != null) "yes" else "no"}" })
        ready = true
        _status.value = SpeakerStatus.READY
        val p = synchronized(lock) { pending.also { pending = null } }
        p?.invoke()
    }

    /** Installed offline voices. Some engines throw from getVoices(): then fall back to locales. */
    private fun readVoices(): List<VoiceInfo> {
        val fromVoices = runCatching {
            tts.voices.orEmpty().map { it.toInfo() }
        }.getOrElse {
            DevLog.w(TAG, "getVoices failed: ${it::class.simpleName}")
            emptyList()
        }
        if (fromVoices.isNotEmpty()) return fromVoices
        // Fallback: probe locales directly.
        return Lang.entries.flatMap { VoicePicker.localeCandidates(it) }.mapNotNull { tag ->
            val ok = runCatching { tts.isLanguageAvailable(Locale.forLanguageTag(tag)) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (ok >= TextToSpeech.LANG_AVAILABLE) VoiceInfo("locale:$tag", tag) else null
        }
    }

    private fun Voice.toInfo() = VoiceInfo(
        name = name,
        localeTag = locale.toLanguageTag(),
        networkRequired = isNetworkConnectionRequired,
        notInstalled = features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true,
        quality = quality,
        latency = latency,
    )

    override fun isVoiceAvailable(lang: Lang): Boolean = ready && chosen[lang] != null

    /** Name of the voice used for [lang], or null (for the parent's voice check). */
    fun voiceNameFor(lang: Lang): String? = chosen[lang]?.name

    override fun speak(text: String, lang: Lang, rate: SpeechRate) {
        val say = SpeakableText.forTts(text, lang)
        if (say.isBlank()) return
        if (!ready) {
            if (_status.value == SpeakerStatus.UNAVAILABLE) return
            synchronized(lock) { pending = { speak(text, lang, rate) } }
            return
        }
        if (!guard.allow(say, lang)) return
        runPlan(listOf(SpeechStep.Say(say)), lang, rate)
    }

    override fun speakParts(parts: List<String>, lang: Lang, gapMs: Long, rate: SpeechRate) {
        val plan = SpeechPlanner.plan(parts, lang, gapMs)
        if (plan.isEmpty()) return
        if (!ready) {
            if (_status.value == SpeakerStatus.UNAVAILABLE) return
            synchronized(lock) { pending = { speakParts(parts, lang, gapMs, rate) } }
            return
        }
        guard.reset()
        runPlan(plan, lang, rate)
    }

    private fun runPlan(plan: List<SpeechStep>, lang: Lang, rate: SpeechRate) {
        val voice = chosen[lang]
        var speakLang = lang
        var steps = plan
        var fallback = false
        if (voice == null) {
            _status.value = SpeakerStatus.VOICE_MISSING
            val english = chosen[Lang.ENGLISH]
            if (lang == Lang.HINDI && english != null && decoder != null) {
                // Say the phonetic line with the English voice rather than nothing.
                steps = plan.map { if (it is SpeechStep.Say) SpeechStep.Say(phonetic(it.text)) else it }
                speakLang = Lang.ENGLISH
                fallback = true
                DevLog.w(TAG, "hi-IN voice missing, saying phonetic with en voice")
            } else {
                DevLog.w(TAG, "voice missing for ${lang.bcp47}; nothing spoken")
                return
            }
        }
        try {
            applyVoice(speakLang)
            tts.setSpeechRate(rate.value)
            tts.setPitch(1.0f)
            var first = true
            steps.forEach { step ->
                val mode = if (first) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                first = false
                val id = (if (fallback) FALLBACK_PREFIX else "u") + ids.incrementAndGet()
                lastUtteranceId = id
                when (step) {
                    is SpeechStep.Say -> tts.speak(step.text, mode, Bundle(), id)
                    is SpeechStep.Pause -> tts.playSilentUtterance(step.ms, mode, id)
                }
            }
            DevLog.d(TAG, "speak ${lang.bcp47} rate=${rate.value}: ${plan.filterIsInstance<SpeechStep.Say>().joinToString(" | ") { it.text }}")
        } catch (t: Throwable) {
            DevLog.e(TAG, "speak failed", t)
            _status.value = SpeakerStatus.READY
        }
    }

    private fun phonetic(text: String): String =
        decoder?.decode(text)?.phoneticGuide?.replace(" • ", "")?.ifBlank { null } ?: text

    private fun applyVoice(lang: Lang) {
        val info = chosen[lang] ?: return
        val voice = runCatching { tts.voices?.firstOrNull { it.name == info.name } }.getOrNull()
        if (voice != null) {
            tts.voice = voice
        } else {
            tts.language = Locale.forLanguageTag(info.localeTag)
        }
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            if (utteranceId?.startsWith(FALLBACK_PREFIX) == true) return
            _status.value = SpeakerStatus.SPEAKING
        }

        override fun onDone(utteranceId: String?) {
            if (utteranceId?.startsWith(FALLBACK_PREFIX) == true) return
            if (utteranceId == lastUtteranceId) _status.value = SpeakerStatus.READY
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            if (utteranceId?.startsWith(FALLBACK_PREFIX) == true) return
            if (utteranceId == lastUtteranceId) _status.value = SpeakerStatus.READY
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onError(utteranceId: String?) {
            DevLog.w(TAG, "utterance error")
            if (_status.value == SpeakerStatus.SPEAKING) _status.value = SpeakerStatus.READY
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            DevLog.w(TAG, "utterance error $errorCode")
            if (_status.value == SpeakerStatus.SPEAKING) _status.value = SpeakerStatus.READY
        }
    }

    override fun stop() {
        synchronized(lock) { pending = null }
        if (!ready) return
        runCatching { tts.stop() }
        guard.reset()
        if (_status.value == SpeakerStatus.SPEAKING) _status.value = SpeakerStatus.READY
    }

    override fun shutdown() {
        ready = false
        synchronized(lock) { pending = null }
        runCatching { tts.stop(); tts.shutdown() }
        _status.value = SpeakerStatus.UNAVAILABLE
        DevLog.i(TAG, "TTS shut down")
    }

    init {
        // Last, so the listener and every field exist before the engine can call back.
        tts = TextToSpeech(context.applicationContext) { result -> onInit(result) }
    }

    private companion object {
        const val TAG = "language"
        const val FALLBACK_PREFIX = "fb"
    }
}
