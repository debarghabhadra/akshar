package com.aksharlens.core.fakes

import com.aksharlens.core.contracts.DwellDetector
import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.LensEngine
import com.aksharlens.core.contracts.LensState
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.TextLine
import com.aksharlens.core.contracts.WordBox
import com.aksharlens.core.contracts.WordLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Simple, working locator: the active line is the nearest line whose bottom is above the
 * fingertip (within 1.5 line heights); the word is the one on that line closest in x.
 * Track A may replace it with something smarter.
 */
class FakeWordLocator : WordLocator {
    override fun lineFor(finger: NPoint, page: PageText): TextLine? =
        page.lines
            .filter { line ->
                val h = line.box.height.coerceAtLeast(0.01f)
                finger.y >= line.box.top && finger.y - line.box.bottom <= 1.5f * h
            }
            .minByOrNull { abs(finger.y - it.box.bottom) }

    override fun wordAbove(finger: NPoint, page: PageText): WordBox? =
        lineFor(finger, page)?.words?.minByOrNull { abs(it.box.centerX - finger.x) }
}

/** Naive dwell: same word id for [dwellMs]. No jitter tolerance (Track A builds the real one). */
class FakeDwellDetector(override val dwellMs: Long = DwellDetector.DEFAULT_DWELL_MS) : DwellDetector {
    private var currentId: Int? = null
    private var sinceMs = 0L
    private var fired = false

    override fun onSample(word: WordBox?, finger: FingerTip?, nowMs: Long): DwellEvent? {
        if (word == null || finger == null) {
            val had = currentId != null
            reset()
            return if (had) DwellEvent.Cancelled else null
        }
        if (word.id != currentId) {
            currentId = word.id
            sinceMs = nowMs
            fired = false
            return DwellEvent.Started(word, nowMs)
        }
        if (!fired && nowMs - sinceMs >= dwellMs) {
            fired = true
            return DwellEvent.Completed(word, nowMs)
        }
        return null
    }

    override fun reset() {
        currentId = null
        fired = false
    }
}

/**
 * Replays [DemoPage] and its recorded finger path in a loop. This is what every track uses
 * before the real camera works, and the basis for demo safe mode (docs/RISKS.md).
 */
class FakeLensEngine(
    private val scope: CoroutineScope,
    private val page: PageText = DemoPage.page,
    private val path: List<Pair<Long, FingerTip?>> = DemoPage.fingerPath,
    private val locator: WordLocator = FakeWordLocator(),
    private val dwell: DwellDetector = FakeDwellDetector(),
    private val frameMs: Long = 50,
) : LensEngine {
    private val _state = MutableStateFlow(LensState(status = LensStatus.DEMO_REPLAY, page = page))
    override val state: StateFlow<LensState> = _state.asStateFlow()
    private val _dwell = MutableSharedFlow<DwellEvent>(extraBufferCapacity = 8)
    override val dwellEvents: Flow<DwellEvent> = _dwell.asSharedFlow()
    private val job: Job = scope.launch { loop() }

    private suspend fun loop() {
        while (scope.isActive) {
            var t = 0L
            for ((at, finger) in path) {
                if (at > t) { delay(at - t); t = at }
                val line = finger?.let { locator.lineFor(it.position, page) }
                val word = finger?.let { locator.wordAbove(it.position, page) }
                _state.value = _state.value.copy(
                    status = if (finger == null) LensStatus.NO_HAND else LensStatus.DEMO_REPLAY,
                    finger = finger,
                    activeLine = line,
                    focusedWord = word,
                )
                dwell.onSample(word, finger, at)?.let { _dwell.tryEmit(it) }
            }
            dwell.reset()
            delay(frameMs * 20)
        }
    }

    override fun setPageLocked(locked: Boolean) {
        _state.value = _state.value.copy(pageLocked = locked)
    }

    override fun rescan() { /* replay: nothing to rescan */ }

    override fun close() { job.cancel() }
}
