package com.aksharlens.ui.stars

/**
 * The night sky's rules, pure so they are unit-tested.
 *
 * Every practice day makes one star ready. The child joins ready stars one at a time with a
 * finger. Each shape has [SkyShape.STARS] stars; a finished shape glows and goes into the sky
 * book, and the next shape starts with the next ready star. Nothing is ever taken away.
 */
data class SkyPlan(
    /** Which shape is on screen (counts up forever; the picture is [SkyShapes.at]). */
    val shapeNumber: Int,
    /** Stars already joined in this shape, 0..12. */
    val lit: Int,
    /** A star is ready to be joined now. */
    val canJoin: Boolean,
    /** Shapes finished before, oldest first, for the sky book. */
    val finished: List<Int>,
) {
    val done: Boolean get() = lit >= SkyShape.STARS
    val shape: SkyShape get() = SkyShapes.at(shapeNumber)

    /** The sky book shows the shape being drawn too, once it has a star (or one is ready). */
    val showInProgress: Boolean get() = !done && (lit > 0 || canJoin)

    companion object {
        fun of(practiceDays: Int, joinedStars: Int): SkyPlan {
            val ready = practiceDays.coerceAtLeast(0)
            val joined = joinedStars.coerceIn(0, ready)
            val n = SkyShape.STARS
            val canJoin = ready > joined
            // Keep a just-finished shape on screen (glowing) until the next star is ready.
            val shape = if (joined > 0 && joined % n == 0 && !canJoin) joined / n - 1 else joined / n
            val lit = joined - shape * n
            return SkyPlan(shape, lit, canJoin, (0 until joined / n).toList())
        }
    }
}
