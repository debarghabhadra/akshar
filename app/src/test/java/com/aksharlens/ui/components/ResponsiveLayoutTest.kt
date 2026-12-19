package com.aksharlens.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** One option per row on most phones; long words wrap; game screens never scroll. */
class ResponsiveLayoutTest {
    @Test fun optionsStayOnePerRowOnMostPhones() {
        // Space left for 4 options on a 360x800 phone is about 380 dp; on 412x915 about 490 dp.
        assertEquals(1, OptionLayout.plan(4, 380f).columns)
        assertEquals(1, OptionLayout.plan(4, 300f).columns)
        assertEquals(OptionLayout.MAX_ROW, OptionLayout.plan(3, 600f).rowHeight)
        // Only a very short screen switches to two columns, and rows never go below the floor.
        val tiny = OptionLayout.plan(4, 220f)
        assertEquals(2, tiny.columns)
        assertTrue(tiny.rowHeight >= OptionLayout.FLOOR_ROW)
    }

    @Test fun longWordsBreakAtASyllable() {
        val veg = "vegetables".map { it.toString() }
        assertEquals(listOf(0 until 4, 4 until 10), WordRows.rows(veg, listOf("veg", "e", "ta", "bles")))
        assertEquals(listOf(0 until 3), WordRows.rows(listOf("c", "a", "t"), listOf("cat")))
        // No syllables: the middle.
        assertEquals(listOf(0 until 5, 5 until 10), WordRows.rows(veg))
        assertEquals(36f, WordRows.boxSize(200f, 10, 6f, 52f))
        assertEquals(52f, WordRows.boxSize(400f, 6, 6f, 52f))
    }

    /** Child game screens shrink to fit instead of scrolling (Debargha, 2026-12-19). */
    @Test fun gameScreensDoNotScroll() {
        val root = listOf("src/main/java/com/aksharlens/ui", "app/src/main/java/com/aksharlens/ui").map(::File).first { it.isDirectory }
        val games = listOf("practise", "screening", "teach", "stars").map { File(root, it) }
        val scrolling = games.flatMap { d -> d.walkTopDown().filter { it.extension == "kt" }.toList() }
            .filter { f -> f.readLines().any { it.contains("verticalScroll(") || it.contains("LazyColumn(") } }
            .map { it.name }
        assertEquals(emptyList<String>(), scrolling)
    }
}
