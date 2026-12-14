package com.aksharlens.lens

import android.content.Context
import androidx.lifecycle.LifecycleOwner
import com.aksharlens.core.contracts.DwellDetector
import com.aksharlens.core.contracts.LensEngine
import com.aksharlens.core.contracts.WordLocator
import com.aksharlens.core.fakes.FakeDwellDetector
import com.aksharlens.core.fakes.FakeLensEngine
import com.aksharlens.core.fakes.FakeWordLocator
import kotlinx.coroutines.CoroutineScope

/**
 * TRACK A owns this file. Swap each fake for the real implementation here, and nowhere else.
 *  - dwellDetector() -> lens/dwell/StableDwellDetector (jitter-tolerant, 1.5 s)
 *  - wordLocator()   -> lens/tracking/... (word ABOVE the fingertip)
 *  - liveEngine()    -> lens/CameraLensEngine (CameraX + ML Kit once per page + tracking + MediaPipe hand)
 *  - demoEngine()    -> lens/demo/ReplayLensEngine (demo safe mode: recorded page photo + finger path)
 */
object LensModule {
    fun dwellDetector(): DwellDetector = FakeDwellDetector()
    fun wordLocator(): WordLocator = FakeWordLocator()

    @Suppress("UNUSED_PARAMETER")
    fun liveEngine(context: Context, lifecycleOwner: LifecycleOwner, scope: CoroutineScope): LensEngine =
        FakeLensEngine(scope, locator = wordLocator(), dwell = dwellDetector())

    @Suppress("UNUSED_PARAMETER")
    fun demoEngine(context: Context, scope: CoroutineScope): LensEngine =
        FakeLensEngine(scope, locator = wordLocator(), dwell = dwellDetector())
}
