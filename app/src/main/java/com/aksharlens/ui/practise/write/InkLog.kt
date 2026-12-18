package com.aksharlens.ui.practise.write

import kotlin.math.max

/**
 * A box's strokes as short text for the developer log: fitted into 0..99, at most [PER_STROKE]
 * points a stroke, strokes split by "|". [decode] reads it back, for tests built from real ink.
 */
object InkLog {
    const val PER_STROKE = 24

    fun encode(strokes: List<List<Pt>>): String {
        val all = strokes.flatten()
        if (all.isEmpty()) return ""
        val x0 = all.minOf { it.x }; val y0 = all.minOf { it.y }
        val s = max(all.maxOf { it.x } - x0, all.maxOf { it.y } - y0).coerceAtLeast(1e-4f)
        return strokes.filter { it.isNotEmpty() }.joinToString("|") { st ->
            val step = max(1, (st.size + PER_STROKE - 1) / PER_STROKE)
            (st.filterIndexed { k, _ -> k % step == 0 } + st.last()).distinct()
                .joinToString(" ") { "${((it.x - x0) / s * 99).toInt()},${((it.y - y0) / s * 99).toInt()}" }
        }
    }

    fun decode(text: String): List<List<Pt>> = text.trim().split("|").filter { it.isNotBlank() }.map { st ->
        st.trim().split(" ").filter { it.contains(',') }.map { p -> p.split(",").let { Pt(it[0].toFloat() / 99f, it[1].toFloat() / 99f) } }
    }
}
