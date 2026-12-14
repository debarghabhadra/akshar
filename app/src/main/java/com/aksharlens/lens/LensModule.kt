package com.aksharlens.lens

import android.content.Context
import androidx.lifecycle.LifecycleOwner
import com.aksharlens.core.contracts.DwellDetector
import com.aksharlens.core.contracts.LensEngine
import com.aksharlens.core.contracts.WordLocator
import com.aksharlens.lens.demo.ReplayLensEngine
import com.aksharlens.lens.dwell.StableDwellDetector
import com.aksharlens.lens.tracking.AboveFingerWordLocator
import kotlinx.coroutines.CoroutineScope

/**
 * TRACK A owns this file. Swap each fake for the real implementation here, and nowhere else.
 *  - dwellDetector() -> lens/dwell/StableDwellDetector (jitter-tolerant, 1.5 s)            REAL
 *  - wordLocator()   -> lens/tracking/AboveFingerWordLocator (word ABOVE the fingertip)    REAL
 *  - liveEngine()    -> lens/CameraLensEngine (CameraX + ML Kit once per page + tracking + MediaPipe hand) REAL
 *  - demoEngine()    -> lens/demo/ReplayLensEngine (demo safe mode: recorded page photo + finger path) REAL
 */
object LensModule {
    fun dwellDetector(): DwellDetector = StableDwellDetector()
    fun wordLocator(): WordLocator = AboveFingerWordLocator()

    fun liveEngine(context: Context, lifecycleOwner: LifecycleOwner, scope: CoroutineScope): LensEngine =
        CameraLensEngine(context, lifecycleOwner, scope, locator = wordLocator(), dwell = dwellDetector())

    fun demoEngine(context: Context, scope: CoroutineScope): LensEngine =
        ReplayLensEngine(context, scope, locator = wordLocator(), dwell = dwellDetector())
}
