package com.aksharlens.ui

import com.aksharlens.core.debug.DevLog
import com.aksharlens.ui.dev.DevLogView
import org.junit.Assert.assertEquals
import org.junit.Test

class DevLogViewTest {
    private val entries = listOf(
        DevLog.Entry(1, DevLog.Level.INFO, "lens", "a"),
        DevLog.Entry(2, DevLog.Level.WARN, "ui", "b"),
        DevLog.Entry(3, DevLog.Level.INFO, "lens", "c"),
    )

    @Test fun newestFirstAndFilteredByTag() {
        assertEquals(listOf("c", "b", "a"), DevLogView.filter(entries, "all").map { it.message })
        assertEquals(listOf("c", "a"), DevLogView.filter(entries, "lens").map { it.message })
        assertEquals(emptyList<DevLog.Entry>(), DevLogView.filter(entries, "data"))
    }

    @Test fun formatsOneLine() {
        assertEquals("t2 W [ui] b", DevLogView.format(entries[1]) { "t$it" })
    }
}
