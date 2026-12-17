package com.aksharlens.language.speech

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.debug.DevLog

/**
 * Voice check helper for the parent area (TASKS B7, used by Track C's Settings).
 *
 *     VoiceCheck.report(graph.speaker)       // which offline voices are ready
 *     VoiceCheck.openVoiceSettings(context)  // lets a grown-up install hi-IN / en-IN once
 *
 * The voices are built in (NeuralSpeaker). The phone's own voices are only a fallback; installing
 * one needs internet once, on the TTS engine's side. Akshar itself stays offline.
 */
object VoiceCheck {
    data class VoiceReport(val lang: Lang, val available: Boolean, val voiceName: String?)

    fun report(speaker: Speaker): List<VoiceReport> = Lang.entries.map { lang ->
        VoiceReport(
            lang,
            speaker.isVoiceAvailable(lang),
            when (speaker) {
                is NeuralSpeaker -> speaker.voiceNameFor(lang)
                is AndroidTtsSpeaker -> speaker.voiceNameFor(lang)
                else -> null
            },
        )
    }

    /** true when both Hindi and English can be spoken offline. */
    fun allReady(speaker: Speaker): Boolean = Lang.entries.all { speaker.isVoiceAvailable(it) }

    /** Android's Text-to-speech settings screen (not a public constant, but present on all OEMs we tried). */
    fun ttsSettingsIntent(): Intent = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The engine's own "install voice data" screen. */
    fun installVoicesIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Opens TTS settings, falling back to the engine's install screen. Returns false if neither exists. */
    fun openVoiceSettings(context: Context): Boolean {
        for (intent in listOf(ttsSettingsIntent(), installVoicesIntent())) {
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // try the next one
            } catch (e: SecurityException) {
                DevLog.w("language", "voice settings blocked: ${e.message}")
            }
        }
        DevLog.w("language", "no voice settings screen on this phone")
        return false
    }
}
