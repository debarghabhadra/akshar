package com.aksharlens.core.contracts

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/* ---------- Page text (produced once per page by Track A's OCR) ---------- */

enum class Script { DEVANAGARI, LATIN, MIXED, UNKNOWN }

/** One recognised word. [id] is unique within its [PageText]. */
data class WordBox(
    val id: Int,
    val text: String,
    val box: NRect,
    val lineIndex: Int,
    val script: Script,
)

data class TextLine(
    val index: Int,
    val text: String,
    val box: NRect,
    val words: List<WordBox>,
)

/**
 * Result of ONE OCR pass over a page. Boxes are in page-capture coordinates; Track A's
 * tracker keeps them aligned with later frames (do not OCR every frame).
 */
data class PageText(
    val pageId: Long,
    val lines: List<TextLine>,
    val recognizedAtMs: Long,
    val imageWidth: Int,
    val imageHeight: Int,
) {
    val words: List<WordBox> get() = lines.flatMap { it.words }
    val isEmpty: Boolean get() = lines.isEmpty()
}

/** Index fingertip (MediaPipe landmark 8), in the same coordinates as the current [PageText]. */
data class FingerTip(
    val position: NPoint,
    val confidence: Float,
    val timestampMs: Long,
)

/* ---------- Lens state (Track A produces, Track A's screen renders) ---------- */

enum class LensStatus {
    STARTING,
    LOOKING_FOR_PAGE, // camera live, no text yet
    READING_PAGE,     // OCR pass in progress
    TRACKING,         // page known, following the finger
    NO_HAND,          // page known, no finger visible
    LOW_LIGHT,
    PAGE_LOST,        // tracking lost; will re-OCR when stable
    DEMO_REPLAY,      // demo safe mode: replaying a recorded page + finger path
}

data class LensState(
    val status: LensStatus = LensStatus.STARTING,
    val page: PageText? = null,
    val finger: FingerTip? = null,
    /** Line the child is reading (the line just above the fingertip). Everything else is dimmed. */
    val activeLine: TextLine? = null,
    /** Word just ABOVE the fingertip (the finger hides the word under it). */
    val focusedWord: WordBox? = null,
    val pageLocked: Boolean = false,
)

sealed interface DwellEvent {
    /** Finger settled on a word. UI may softly brighten the halo — never show a countdown. */
    data class Started(val word: WordBox, val atMs: Long) : DwellEvent

    /** Finger rested on the same word for [DwellDetector.dwellMs]: decode + speak it. */
    data class Completed(val word: WordBox, val atMs: Long) : DwellEvent

    /** Finger moved away before completion. Silent — no message to the child. */
    data object Cancelled : DwellEvent
}

/**
 * Pure state machine fed once per frame. Must tolerate jitter: small finger moves and
 * brief OCR/tracking dropouts (< ~200 ms) must not reset the dwell.
 * Emits Completed at most once per continuous dwell.
 */
interface DwellDetector {
    val dwellMs: Long
    fun onSample(word: WordBox?, finger: FingerTip?, nowMs: Long): DwellEvent?
    fun reset()

    companion object {
        const val DEFAULT_DWELL_MS = 1_500L
    }
}

/** Pure geometry: which line / word the finger is pointing at. */
interface WordLocator {
    /** The line whose box is closest above (or containing) the fingertip. */
    fun lineFor(finger: NPoint, page: PageText): TextLine?

    /** The word just above the fingertip on [lineFor]; tie-break by horizontal distance. */
    fun wordAbove(finger: NPoint, page: PageText): WordBox?
}

/**
 * The whole live pipeline (camera -> OCR once -> page tracking -> hand -> line/word -> dwell).
 * Real implementation: Track A. Demo safe mode: a replay implementation with the same API.
 */
interface LensEngine {
    val state: StateFlow<LensState>
    val dwellEvents: Flow<DwellEvent>
    fun setPageLocked(locked: Boolean)
    /** Force a new OCR pass (e.g. child turned the page). */
    fun rescan()
    fun close()
}
