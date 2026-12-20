package com.aksharlens.ui.stars

/**
 * One picture in the night sky: [STARS] stars joined by lines, drawn in a [WIDTH] x [HEIGHT]
 * box. [path] is the line in order; nodes with star = false are only bends. [loose] stars have
 * no line (the fish's eye and bubble).
 */
class SkyShape(
    val en: String,
    val hi: String,
    val drewEn: String,
    val path: List<Node>,
    val closed: Boolean,
    val loose: List<Pair<Float, Float>> = emptyList(),
) {
    data class Node(val x: Float, val y: Float, val star: Boolean = true)

    data class Segment(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val litBy: Int)

    /** Star positions in the order the child joins them. */
    val stars: List<Pair<Float, Float>> = path.filter { it.star }.map { it.x to it.y } + loose

    /** Line pieces, each with the index of the star that lights it (the star at its far end). */
    val segments: List<Segment> = buildList {
        val lastPathStar = path.count { it.star } - 1
        var star = -1
        val count = if (closed) path.size else path.size - 1
        for (k in 0 until count) {
            val a = path[k]
            val b = path[(k + 1) % path.size]
            if (a.star) star++
            // Pieces after the last star (closing the picture) light with that last star.
            add(Segment(a.x, a.y, b.x, b.y, minOf(star + 1, lastPathStar)))
        }
    }

    /** Outline for the soft fill of a finished picture. */
    val outline: List<Pair<Float, Float>> get() = path.map { it.x to it.y }

    companion object {
        const val STARS = 12
        const val WIDTH = 310f
        const val HEIGHT = 340f
    }
}

/** The six pictures, in turn: kite, fish, house, rocket, heart, tree, then again. */
object SkyShapes {
    private fun n(x: Int, y: Int, star: Boolean = true) = SkyShape.Node(x + 5f, y + 5f, star)

    val all: List<SkyShape> = listOf(
        SkyShape("Kite", "पतंग", "You drew a kite!", listOf(
            n(160, 320), n(134, 294), n(166, 270), n(138, 246), n(150, 220), n(108, 165), n(66, 110),
            n(108, 65), n(150, 20), n(192, 65), n(234, 110), n(192, 165), n(150, 220, false),
        ), closed = false),
        SkyShape("Fish", "मछली", "You drew a fish!", listOf(
            n(84, 165), n(36, 100), n(36, 230), n(84, 165, false), n(130, 222), n(195, 240), n(248, 208),
            n(278, 165), n(248, 122), n(195, 90), n(130, 108), n(84, 165, false),
        ), closed = false, loose = listOf(241f to 155f, 295f to 97f)),
        SkyShape("House", "घर", "You drew a house!", listOf(
            n(60, 310), n(60, 170), n(30, 170), n(150, 50), n(196, 88), n(196, 40), n(226, 40), n(226, 112),
            n(270, 170), n(240, 170), n(240, 310), n(180, 310, false), n(180, 240), n(130, 240, false), n(130, 310, false),
        ), closed = true),
        SkyShape("Rocket", "रॉकेट", "You drew a rocket!", listOf(
            n(150, 20), n(186, 70), n(192, 200), n(236, 262), n(236, 300), n(190, 268), n(150, 268),
            n(110, 268), n(64, 300), n(64, 262), n(108, 200), n(114, 70),
        ), closed = true),
        SkyShape("Heart", "दिल", "You drew a heart!", heart(), closed = true),
        SkyShape("Tree", "पेड़", "You drew a tree!", listOf(
            n(150, 20), n(205, 95), n(180, 95, false), n(240, 175), n(205, 175), n(270, 260), n(170, 260),
            n(170, 315), n(130, 315), n(130, 260), n(30, 260), n(95, 175, false), n(60, 175), n(120, 95, false), n(95, 95),
        ), closed = true),
    )

    fun at(number: Int): SkyShape = all[((number % all.size) + all.size) % all.size]

    private fun heart(): List<SkyShape.Node> = (0 until SkyShape.STARS).map { k ->
        val t = 2 * Math.PI * k / SkyShape.STARS
        val x = 16 * Math.pow(Math.sin(t), 3.0)
        val y = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)
        SkyShape.Node((155 + x * 8.2).toFloat(), (155 - y * 8.6).toFloat())
    }
}
