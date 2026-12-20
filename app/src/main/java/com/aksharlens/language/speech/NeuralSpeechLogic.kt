package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.SpeechRate
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Pure logic behind NeuralSpeaker (bundled Piper voices run by sherpa-onnx), kept free of
 * android.* so it is unit-tested on the JVM.
 */

/** One bundled voice: where its files sit under assets/ and how it is tuned. */
data class NeuralVoiceSpec(
    val lang: Lang,
    /** Shown to grown-ups in the voice check, e.g. "Lessac (Piper, built in)". */
    val displayName: String,
    /** Asset path of the int8 ONNX model. */
    val modelAsset: String,
    /** Asset path of the model's tokens.txt. */
    val tokensAsset: String,
    /**
     * Piper "speed" (1 / length scale) for each [SpeechRate]. Tuned per voice because the voices
     * speak at very different natural paces: at speed 1.0 Lessac reads about 260 words a minute
     * and Rohan about 190. See [NeuralVoices] for the measured numbers.
     */
    val speedFor: Map<SpeechRate, Float>,
)

object NeuralVoices {
    /**
     * The order voices load at start: [preferred] first, then any language it leaves out, each
     * once. An empty list keeps the old order (all languages, Hindi first).
     */
    fun loadOrder(preferred: List<Lang>): List<Lang> = (preferred + Lang.entries).distinct()

    /** Folder under assets/ that holds the voices. Filled at build time (app/build.gradle.kts). */
    const val ASSET_ROOT = "tts"

    /** espeak-ng pronunciation data, copied to app files once (espeak-ng only reads files). */
    const val ESPEAK_DIR = "espeak-ng-data"

    /** Bumped whenever the bundled espeak-ng-data changes, so phones copy it again. */
    const val ESPEAK_VERSION = 1

    /**
     * The trimmed espeak-ng-data: only English and Hindi. A file missing here makes the voice
     * mispronounce or fail, so the build (prepareVoiceAssets) copies exactly this list.
     */
    val ESPEAK_FILES = listOf(
        "phontab", "phonindex", "phondata", "intonations",
        "en_dict", "hi_dict",
        "lang/gmw/en", "lang/gmw/en-US", "lang/inc/hi",
    )

    /*
     * Speeds, measured on "The children are playing in the garden with a big red ball." and
     * "बच्चे बगीचे में एक बड़ी लाल गेंद से खेल रहे हैं।" (words per minute):
     *   Lessac speed 0.6 = 181, 0.7 = 199, 0.8 = 228, 1.0 = 259
     *   Rohan  speed 0.6 = 129, 0.7 = 145, 0.8 = 166, 1.0 = 188
     * SOFT aims at about 185 (English) and 155 (Hindi) words a minute: unhurried for a child,
     * without stretching the voice too far from how it was trained. SLOW is only used for
     * syllable-by-syllable speech, where the gaps between parts do most of the slowing.
     * These are starting values: tune them here after listening on the phone.
     */
    val ENGLISH = NeuralVoiceSpec(
        lang = Lang.ENGLISH,
        displayName = "Lessac (built in)",
        modelAsset = "$ASSET_ROOT/en/en_US-lessac-medium.onnx",
        tokensAsset = "$ASSET_ROOT/en/tokens.txt",
        speedFor = mapOf(SpeechRate.SLOW to 0.55f, SpeechRate.SOFT to 0.62f, SpeechRate.NORMAL to 0.8f),
    )

    val HINDI = NeuralVoiceSpec(
        lang = Lang.HINDI,
        displayName = "Rohan (built in)",
        modelAsset = "$ASSET_ROOT/hi/hi_IN-rohan-medium.onnx",
        tokensAsset = "$ASSET_ROOT/hi/tokens.txt",
        speedFor = mapOf(SpeechRate.SLOW to 0.6f, SpeechRate.SOFT to 0.72f, SpeechRate.NORMAL to 0.9f),
    )

    fun forLang(lang: Lang): NeuralVoiceSpec = when (lang) {
        Lang.ENGLISH -> ENGLISH
        Lang.HINDI -> HINDI
    }
}

/**
 * Shapes raw model audio so speech starts quickly and words join cleanly (plan task 29):
 * trims the model's own silence at both ends down to a short, fixed lead-in and tail, fades the
 * edges so cuts never click, evens out loudness between the two voices, and joins parts with
 * exact gaps.
 */
object PcmShaper {
    /** Anything quieter than this counts as silence (about -40 dBFS). */
    const val SILENCE_THRESHOLD = 0.01f

    /** Silence kept before the first sound: enough that the start is not clipped, short enough to feel instant. */
    const val LEAD_IN_MS = 20

    /** Silence kept after the last sound, so the word's tail fades naturally. */
    const val TAIL_MS = 60

    /** Length of the fade at each cut edge. */
    const val FADE_MS = 5

    /** Loudness target: peak at -1 dBFS. */
    const val TARGET_PEAK = 0.89f

    /** Never boost by more than this (very quiet output means something is off; don't amplify noise). */
    const val MAX_GAIN = 3f

    fun msToSamples(ms: Number, sampleRate: Int): Int = (ms.toDouble() * sampleRate / 1000.0).roundToInt()

    /**
     * Cuts the leading and trailing silence to [leadInMs] / [tailMs]. Returns an empty array when
     * the input has no sound at all.
     */
    fun trim(samples: FloatArray, sampleRate: Int, leadInMs: Int = LEAD_IN_MS, tailMs: Int = TAIL_MS): FloatArray {
        var first = -1
        for (i in samples.indices) if (abs(samples[i]) > SILENCE_THRESHOLD) { first = i; break }
        if (first < 0) return FloatArray(0)
        var last = first
        for (i in samples.indices.reversed()) if (abs(samples[i]) > SILENCE_THRESHOLD) { last = i; break }
        val start = maxOf(0, first - msToSamples(leadInMs, sampleRate))
        val end = minOf(samples.size, last + 1 + msToSamples(tailMs, sampleRate))
        return samples.copyOfRange(start, end)
    }

    /** Linear fade-in and fade-out over [fadeMs] at both ends, in place. */
    fun fadeEdges(samples: FloatArray, sampleRate: Int, fadeMs: Int = FADE_MS): FloatArray {
        val n = min(msToSamples(fadeMs, sampleRate), samples.size / 2)
        for (i in 0 until n) {
            val g = i.toFloat() / n
            samples[i] *= g
            samples[samples.size - 1 - i] *= g
        }
        return samples
    }

    /** Scales so the loudest sample sits at [TARGET_PEAK], with the gain capped at [MAX_GAIN]. In place. */
    fun normalise(samples: FloatArray): FloatArray {
        var peak = 0f
        for (s in samples) peak = maxOf(peak, abs(s))
        if (peak <= 0f) return samples
        val gain = min(TARGET_PEAK / peak, MAX_GAIN)
        for (i in samples.indices) samples[i] = (samples[i] * gain).coerceIn(-1f, 1f)
        return samples
    }

    /** trim, then fade, as used for every spoken piece. */
    fun shape(samples: FloatArray, sampleRate: Int): FloatArray = fadeEdges(trim(samples, sampleRate), sampleRate)

    /**
     * Joins already-shaped pieces with exactly [gapMs] of silence between them (on top of each
     * piece's short tail), then evens out the loudness of the whole utterance.
     */
    fun join(pieces: List<FloatArray>, gapMs: Long, sampleRate: Int): FloatArray {
        val nonEmpty = pieces.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return FloatArray(0)
        val gap = msToSamples(maxOf(0L, gapMs), sampleRate)
        val out = FloatArray(nonEmpty.sumOf { it.size } + gap * (nonEmpty.size - 1))
        var at = 0
        nonEmpty.forEachIndexed { i, p ->
            if (i > 0) at += gap
            p.copyInto(out, at)
            at += p.size
        }
        return normalise(out)
    }
}

/**
 * When to try a built-in voice again after loads that never finished (the process ended while
 * the voice was loading). That happens on a native crash, but also when the app is closed or
 * swiped away during the load, so the block lasts until the app is updated or for a day.
 */
object VoiceLoadGuard {
    const val RETRY_AFTER_MS = 24L * 60 * 60 * 1000

    /** [markedAtMs] = when the last unfinished load was recorded; [installedAtMs] = app install or update time. */
    fun retryAgain(markedAtMs: Long, installedAtMs: Long, nowMs: Long): Boolean =
        markedAtMs <= 0L || installedAtMs > markedAtMs || nowMs - markedAtMs >= RETRY_AFTER_MS
}

/**
 * The callback handed to sherpa-onnx's generateWithCallback: 1 = keep going, 0 = stop.
 *
 * It must be a real class. sherpa-onnx's native code looks the callback up by the exact JVM
 * method `invoke([F)Ljava/lang/Integer;`. A Kotlin lambda is compiled with invokedynamic (Kotlin 2),
 * and on Android D8 turns it into a class that only has the erased `invoke(Object)Object`, so the
 * lookup fails and leaves a NoSuchMethodError pending inside native code. In a debuggable APK
 * (CheckJNI on) Android then aborts the whole app the first time Ollie speaks; in a release build
 * every word fails silently. This class has the exact method, which [hasNativeInvoke] checks.
 */
class SynthesisCallback(private val keepGoing: () -> Boolean) : (FloatArray) -> Int {
    override fun invoke(samples: FloatArray): Int = if (keepGoing()) 1 else 0

    companion object {
        /** True when [cls] has the method sherpa-onnx's JNI calls. */
        fun hasNativeInvoke(cls: Class<*>): Boolean =
            runCatching { cls.getMethod("invoke", FloatArray::class.java).returnType == Integer::class.java }.getOrDefault(false)
    }
}

/** When an unused built-in voice may be freed (audit3): it last spoke more than [idleMs] ago. */
internal object VoiceIdle {
    fun shouldFree(lastUsedMs: Long?, nowMs: Long, idleMs: Long): Boolean =
        lastUsedMs == null || nowMs - lastUsedMs >= idleMs
}
