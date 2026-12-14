package com.aksharlens.lens

import kotlinx.coroutines.flow.StateFlow

/**
 * Implemented by the live engine: records the current page photo, its PageText and the next
 * ~20 s of fingertips into app storage, which demo safe mode then replays (docs/RISKS.md).
 * The phone has no USB debugging, so this replaces `adb pull` + copying into assets.
 */
interface DemoRecordable {
    /** True while a recording runs. */
    val recordingDemo: StateFlow<Boolean>

    /** Starts a recording if a page is known. Returns false when there is nothing to record yet. */
    fun recordDemo(durationMs: Long = 20_000L): Boolean
}
