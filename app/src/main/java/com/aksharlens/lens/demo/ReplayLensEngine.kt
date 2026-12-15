package com.aksharlens.lens.demo

import android.content.Context
import android.graphics.Bitmap
import com.aksharlens.core.contracts.DwellDetector
import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.LensEngine
import com.aksharlens.core.contracts.LensState
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.contracts.WordLocator
import com.aksharlens.core.debug.DevLog
import com.aksharlens.lens.LensBackdrop
import com.aksharlens.lens.pipeline.LensPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext

/**
 * Demo safe mode (TASKS A10, docs/RISKS.md): replays a page photo + recorded finger path through
 * the same pipeline and the same overlay as the live lens. Status is always DEMO_REPLAY so the
 * screen shows the "Demo" badge; we never present a replay as live.
 */
class ReplayLensEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val locator: WordLocator,
    private val dwell: DwellDetector,
) : LensEngine, LensBackdrop {

    private val _state = MutableStateFlow(LensState(status = LensStatus.DEMO_REPLAY))
    override val state: StateFlow<LensState> = _state.asStateFlow()
    private val _dwell = MutableSharedFlow<DwellEvent>(extraBufferCapacity = 8)
    override val dwellEvents: Flow<DwellEvent> = _dwell.asSharedFlow()

    @Volatile
    override var backdrop: Bitmap? = null
        private set

    private val job: Job = scope.launch { run() }

    private suspend fun run() {
        val content = withContext(Dispatchers.IO) { DemoFiles.load(context) }
        backdrop = content.photo
        DevLog.i("lens", "demo replay from ${content.source}: ${content.page.words.size} words, ${content.path.size} samples")
        var loopStart = 0L
        while (scope.isActive) {
            // Fresh pipeline per loop so the dwell can fire again on the next pass.
            val driver = ReplayDriver(content.page, content.path, LensPipeline(locator, dwell))
            var t = 0L
            for (i in content.path.indices) {
                val at = content.path[i].first
                if (at > t) {
                    delay(at - t)
                    t = at
                }
                driver.step(i, loopStart + at)?.let { _dwell.tryEmit(it) }
                _state.value = driver.state
            }
            dwell.reset()
            loopStart += t + 1_000
            delay(1_000)
        }
    }

    override fun setPageLocked(locked: Boolean) {
        // The replay page is always fixed; reflect the button so the UI stays honest.
        _state.value = _state.value.copy(pageLocked = true)
    }

    override fun rescan() = Unit

    override fun close() {
        job.cancel()
    }
}
