package com.aksharlens.lens.ui

import com.aksharlens.core.contracts.LensState
import com.aksharlens.core.contracts.LensStatus

/** Ollie's one-line hints (TASKS A11). Short, warm, never an error. Null = say nothing. */
internal object LensHints {
    fun forState(state: LensState): String? = when (state.status) {
        LensStatus.STARTING -> null
        LensStatus.LOOKING_FOR_PAGE -> "Show me your book page"
        LensStatus.READING_PAGE -> "Let me read your page…"
        LensStatus.LOW_LIGHT -> "Let's find a brighter spot"
        LensStatus.NO_HAND -> "Point just under a word"
        LensStatus.PAGE_LOST -> "Hold the book still for me"
        LensStatus.TRACKING, LensStatus.DEMO_REPLAY -> null
    }
}
