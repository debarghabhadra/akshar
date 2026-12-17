package com.aksharlens.lens

import kotlinx.coroutines.flow.StateFlow

/**
 * Implemented by the live engine: true while page tracking has just failed and the last
 * highlight is held (the grace period). The screen dims the highlight a little then.
 */
interface TrackingQuality {
    val recovering: StateFlow<Boolean>
}
