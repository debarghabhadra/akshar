package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.SpeechRate
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuralSpeechLogicTest {

    private val rate = 22_050

    /** [silenceMs] of zeros, [soundMs] of a 0.5-amplitude square wave, [silenceMs] of zeros. */
    private fun clip(silenceMs: Int, soundMs: Int, tailSilenceMs: Int = silenceMs, amp: Float = 0.5f): FloatArray {
        val lead = PcmShaper.msToSamples(silenceMs, rate)
        val sound = PcmShaper.msToSamples(soundMs, rate)
        val tail = PcmShaper.msToSamples(tailSilenceMs, rate)
        return FloatArray(lead + sound + tail) { i -> if (i in lead until lead + sound) (if (i % 2 == 0) amp else -amp) else 0f }
    }

    @Test
    fun trimCutsLongSilenceToShortLeadInAndTail() {
        val out = PcmShaper.trim(clip(silenceMs = 300, soundMs = 200), rate)
        val expected = PcmShaper.msToSamples(PcmShaper.LEAD_IN_MS + 200 + PcmShaper.TAIL_MS, rate)
        assertEquals(expected.toDouble(), out.size.toDouble(), 2.0)
        // Sound starts right after the lead-in.
        val lead = PcmShaper.msToSamples(PcmShaper.LEAD_IN_MS, rate)
        assertTrue(out.take(lead).all { it == 0f })
        assertTrue(abs(out[lead]) > PcmShaper.SILENCE_THRESHOLD)
    }

    @Test
    fun trimNeverAddsWhenSilenceIsAlreadyShort() {
        val input = clip(silenceMs = 5, soundMs = 100, tailSilenceMs = 10)
        assertArrayEquals(input, PcmShaper.trim(input, rate), 0f)
    }

    @Test
    fun trimOfSilenceIsEmpty() {
        assertEquals(0, PcmShaper.trim(FloatArray(1000), rate).size)
        assertEquals(0, PcmShaper.trim(FloatArray(1000) { 0.005f }, rate).size)
        assertEquals(0, PcmShaper.trim(FloatArray(0), rate).size)
    }

    @Test
    fun fadeStartsAndEndsAtZeroAndKeepsTheMiddle() {
        val out = PcmShaper.fadeEdges(FloatArray(2_000) { 0.5f }, rate)
        assertEquals(0f, out.first(), 0f)
        assertEquals(0f, out.last(), 0f)
        assertEquals(0.5f, out[1_000], 0f)
        val fade = PcmShaper.msToSamples(PcmShaper.FADE_MS, rate)
        // Rises steadily over the fade.
        assertTrue((1 until fade).all { out[it] >= out[it - 1] })
    }

    @Test
    fun fadeHandlesTinyClips() {
        assertEquals(0, PcmShaper.fadeEdges(FloatArray(0), rate).size)
        assertEquals(1, PcmShaper.fadeEdges(floatArrayOf(0.3f), rate).size)
    }

    @Test
    fun normaliseBringsPeakToTargetWithCappedGain() {
        val loud = PcmShaper.normalise(floatArrayOf(0.1f, -0.445f, 0.2f))
        assertEquals(PcmShaper.TARGET_PEAK, loud.maxOf { abs(it) }, 1e-4f)
        val quiet = PcmShaper.normalise(floatArrayOf(0.01f, -0.02f))
        assertEquals(0.02f * PcmShaper.MAX_GAIN, quiet.maxOf { abs(it) }, 1e-5f)
        val tooLoud = PcmShaper.normalise(floatArrayOf(1.5f, -2f))
        assertTrue(tooLoud.all { abs(it) <= 1f })
        assertArrayEquals(floatArrayOf(0f, 0f), PcmShaper.normalise(floatArrayOf(0f, 0f)), 0f)
    }

    @Test
    fun joinPutsExactGapsBetweenPieces() {
        val a = FloatArray(100) { 0.4f }
        val b = FloatArray(50) { 0.4f }
        val out = PcmShaper.join(listOf(a, FloatArray(0), b), gapMs = 250, sampleRate = rate)
        val gap = PcmShaper.msToSamples(250, rate)
        assertEquals(100 + gap + 50, out.size)
        assertTrue((100 until 100 + gap).all { out[it] == 0f })
        assertEquals(PcmShaper.TARGET_PEAK, out[0], 1e-4f)
        assertEquals(PcmShaper.TARGET_PEAK, out.last(), 1e-4f)
    }

    @Test
    fun joinOfOnePieceHasNoGapAndOfNothingIsEmpty() {
        assertEquals(10, PcmShaper.join(listOf(FloatArray(10) { 0.2f }), 250, rate).size)
        assertEquals(0, PcmShaper.join(emptyList(), 250, rate).size)
        assertEquals(0, PcmShaper.join(listOf(FloatArray(0)), 250, rate).size)
        // A negative gap is treated as none.
        assertEquals(20, PcmShaper.join(listOf(FloatArray(10) { 0.2f }, FloatArray(10) { 0.2f }), -5, rate).size)
    }

    @Test
    fun everyLanguageHasAVoiceWithAllRates() {
        for (lang in Lang.entries) {
            val spec = NeuralVoices.forLang(lang)
            assertEquals(lang, spec.lang)
            for (r in SpeechRate.entries) {
                val speed = spec.speedFor[r]
                assertTrue("$lang $r has no speed", speed != null && speed > 0.4f && speed <= 1.2f)
            }
            // Slower rates never speak faster.
            assertTrue(spec.speedFor.getValue(SpeechRate.SLOW) <= spec.speedFor.getValue(SpeechRate.SOFT))
            assertTrue(spec.speedFor.getValue(SpeechRate.SOFT) <= spec.speedFor.getValue(SpeechRate.NORMAL))
            assertTrue(spec.modelAsset.startsWith(NeuralVoices.ASSET_ROOT + "/"))
            assertTrue(spec.tokensAsset.startsWith(NeuralVoices.ASSET_ROOT + "/"))
        }
    }

    /** The build unpacks the espeak-ng files listed in app/build.gradle.kts; the app copies NeuralVoices.ESPEAK_FILES. */
    @Test
    fun buildUnpacksEveryEspeakFileTheAppCopies() {
        val gradle = listOf(File("build.gradle.kts"), File("app/build.gradle.kts")).first { it.isFile && "prepareVoiceAssets" in it.readText() }
        val text = gradle.readText()
        val block = text.substringAfter("val espeakFiles = listOf(").substringBefore(")")
        val listed = Regex("\"([^\"]+)\"").findAll(block).map { it.groupValues[1] }.toList()
        assertEquals(NeuralVoices.ESPEAK_FILES.sorted(), listed.sorted())
        // And the model files the app opens are the ones the build checks for.
        for (lang in Lang.entries) {
            val spec = NeuralVoices.forLang(lang)
            assertTrue(spec.modelAsset, spec.modelAsset.removePrefix("tts/") in text)
        }
    }

    @Test
    fun aVoiceThatStoppedLoadingIsTriedAgainAfterAnUpdateOrADay() {
        val day = VoiceLoadGuard.RETRY_AFTER_MS
        val marked = 10 * day
        assertFalse(VoiceLoadGuard.retryAgain(marked, installedAtMs = day, nowMs = marked + 60_000))
        assertTrue(VoiceLoadGuard.retryAgain(marked, installedAtMs = marked + 1, nowMs = marked + 60_000))
        assertTrue(VoiceLoadGuard.retryAgain(marked, installedAtMs = day, nowMs = marked + day))
        assertTrue(VoiceLoadGuard.retryAgain(0L, installedAtMs = day, nowMs = marked))
    }

    @Test fun familysLanguageVoiceLoadsFirst() {
        // Unchanged for Hindi, both, or not chosen yet: Hindi first.
        assertEquals(listOf(Lang.HINDI, Lang.ENGLISH), com.aksharlens.language.LanguageModule.voiceOrder(null))
        assertEquals(listOf(Lang.HINDI, Lang.ENGLISH), com.aksharlens.language.LanguageModule.voiceOrder(setOf(Lang.HINDI, Lang.ENGLISH)))
        assertEquals(listOf(Lang.HINDI, Lang.ENGLISH), com.aksharlens.language.LanguageModule.voiceOrder(setOf(Lang.HINDI)))
        assertEquals(listOf(Lang.ENGLISH, Lang.HINDI), com.aksharlens.language.LanguageModule.voiceOrder(setOf(Lang.ENGLISH)))
        // Every voice still loads, each once.
        assertEquals(listOf(Lang.ENGLISH, Lang.HINDI), NeuralVoices.loadOrder(listOf(Lang.ENGLISH)))
        assertEquals(Lang.entries.toList(), NeuralVoices.loadOrder(emptyList()))
        assertEquals(listOf(Lang.ENGLISH, Lang.HINDI), NeuralVoices.loadOrder(listOf(Lang.ENGLISH, Lang.ENGLISH, Lang.HINDI)))
    }

    @Test
    fun theVoiceCallbackHasTheMethodSherpaOnnxCalls() {
        // sherpa-onnx's JNI calls invoke([F)Ljava/lang/Integer; on the callback. A plain lambda
        // does not have it (only the erased invoke(Object)), which crashed the app on first speech.
        assertTrue(SynthesisCallback.hasNativeInvoke(SynthesisCallback::class.java))
        val lambda: (FloatArray) -> Int = { 1 }
        assertFalse(SynthesisCallback.hasNativeInvoke(lambda::class.java))
        var go = true
        val cb = SynthesisCallback { go }
        assertEquals(1, cb(FloatArray(4)))
        go = false
        assertEquals(0, cb(FloatArray(4)))
    }
}

class VoiceIdleTest {
    @org.junit.Test fun freesOnlyAfterTheIdleTime() {
        org.junit.Assert.assertFalse(VoiceIdle.shouldFree(lastUsedMs = 1_000, nowMs = 50_000, idleMs = 90_000))
        org.junit.Assert.assertTrue(VoiceIdle.shouldFree(lastUsedMs = 1_000, nowMs = 91_000, idleMs = 90_000))
        org.junit.Assert.assertTrue(VoiceIdle.shouldFree(lastUsedMs = null, nowMs = 0, idleMs = 90_000))
    }
}
