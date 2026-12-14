package com.aksharlens.core.fakes

import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadAloudChecker
import com.aksharlens.core.contracts.ReadAloudOutcome
import com.aksharlens.core.contracts.Speaker
import com.aksharlens.core.contracts.SpeakerStatus
import com.aksharlens.core.contracts.SpeechRate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Silent speaker that records what it was asked to say (handy in tests). */
class FakeSpeaker : Speaker {
    private val _status = MutableStateFlow(SpeakerStatus.READY)
    override val status: StateFlow<SpeakerStatus> = _status.asStateFlow()
    val spoken = mutableListOf<Pair<String, Lang>>()

    override fun isVoiceAvailable(lang: Lang) = true
    override fun speak(text: String, lang: Lang, rate: SpeechRate) { spoken += text to lang }
    override fun speakParts(parts: List<String>, lang: Lang, gapMs: Long, rate: SpeechRate) {
        parts.forEach { spoken += it to lang }
    }
    override fun stop() {}
    override fun shutdown() {}
}

class FakeReadAloudChecker(private val outcome: ReadAloudOutcome = ReadAloudOutcome.MATCHED) : ReadAloudChecker {
    override fun isAvailable(lang: Lang) = true
    override suspend fun check(expected: String, lang: Lang, maxListenMs: Long): ReadAloudOutcome {
        delay(minOf(maxListenMs, 1_200))
        return outcome
    }
    override fun cancel() {}
}
