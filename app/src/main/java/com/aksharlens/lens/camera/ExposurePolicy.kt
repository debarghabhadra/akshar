package com.aksharlens.lens.camera

/**
 * When to brighten and when to lock the camera's exposure (RISKS R1, step 3). Pure Kotlin so it
 * can be unit tested; [ExposureControl] applies the actions to CameraX.
 *
 *  - Looking for a page in dim light: raise exposure compensation one step at a time (waiting
 *    for auto exposure to settle between steps), and lower it again when the frame gets bright.
 *  - Once a page is read and tracked for a moment: lock auto exposure. A hand coming into view
 *    then no longer makes the camera re-expose the whole frame, which would shift the page's
 *    tone and upset tracking.
 *  - Page lost, rescan or torch change: unlock so the next page gets a fresh exposure.
 */
class ExposurePolicy(
    /** Exposure compensation steps the camera supports (CameraX `exposureCompensationRange`). */
    private val range: IntRange,
    private val config: Config = Config(),
) {
    data class Config(
        val dimLuma: Float = 70f,        // smoothed mean luma below this = brighten one step
        val brightLuma: Float = 165f,    // above this (with a boost on) = step back down
        val stepEveryMs: Long = 700,     // let auto exposure settle between steps
        val lockAfterPageMs: Long = 800, // page tracked this long = lock exposure
        val smoothing: Float = 0.3f,     // EMA weight of the newest frame
    )

    sealed interface Action {
        data class Compensate(val index: Int) : Action
        data object Lock : Action
        data object Unlock : Action
    }

    var index = 0
        private set
    var locked = false
        private set

    private var luma = -1f
    private var lastStepMs = Long.MIN_VALUE / 2
    private var pageSinceMs: Long? = null

    /** One analysed frame. [pageKnown] = a page is read and being tracked right now. */
    fun onFrame(meanLuma: Float, pageKnown: Boolean, nowMs: Long): Action? {
        luma = if (luma < 0f) meanLuma else luma + (meanLuma - luma) * config.smoothing
        if (pageKnown) {
            val since = pageSinceMs ?: nowMs.also { pageSinceMs = it }
            if (!locked && nowMs - since >= config.lockAfterPageMs) {
                locked = true
                return Action.Lock
            }
            return null
        }
        pageSinceMs = null
        if (locked) {
            locked = false
            lastStepMs = nowMs
            return Action.Unlock
        }
        if (nowMs - lastStepMs < config.stepEveryMs) return null
        val next = when {
            luma < config.dimLuma && index < range.last -> index + 1
            luma > config.brightLuma && index > maxOf(0, range.first) -> index - 1
            else -> return null
        }
        index = next
        lastStepMs = nowMs
        return Action.Compensate(next)
    }

    /**
     * The light changed on purpose (torch) or the child asked to read the page again: unlock and
     * start over from no boost. Returns the actions to apply, in order.
     */
    fun reset(nowMs: Long): List<Action> {
        val out = ArrayList<Action>(2)
        if (locked) out += Action.Unlock
        if (index != 0) out += Action.Compensate(0)
        locked = false
        index = 0
        luma = -1f
        pageSinceMs = null
        lastStepMs = nowMs
        return out
    }
}
