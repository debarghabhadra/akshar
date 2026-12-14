package com.aksharlens.core

import com.aksharlens.core.debug.DevLog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class DevLogTest {
    @After
    fun tearDown() = DevLog.clear()

    @Test
    fun keepsOnlyTheLastLines() {
        repeat(DevLog.CAPACITY + 20) { DevLog.i("test", "line $it") }
        val entries = DevLog.entries.value
        assertEquals(DevLog.CAPACITY, entries.size)
        assertEquals("line ${DevLog.CAPACITY + 19}", entries.last().message)
        assertEquals("line 20", entries.first().message)
    }

    @Test
    fun metricsKeepTheLatestValue() {
        DevLog.metric("lens.fps", "20")
        DevLog.metric("lens.fps", "28")
        assertEquals("28", DevLog.metrics.value["lens.fps"])
    }
}
