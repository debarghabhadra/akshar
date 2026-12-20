package com.aksharlens.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class InUseCloserTest {
    @Test fun closeWhileIdleFreesAtOnceAndOnlyOnce() {
        val freed = AtomicInteger()
        val c = InUseCloser { freed.incrementAndGet() }
        c.close(); c.close()
        assertEquals(1, freed.get())
        assertFalse(c.acquire())
        assertNull(c.use { 1 })
    }

    @Test fun closeDuringAReadWaitsForTheReadToFinish() {
        val freed = AtomicInteger()
        val c = InUseCloser { freed.incrementAndGet() }
        val inRead = CountDownLatch(1)
        val finish = CountDownLatch(1)
        var freedDuringRead = -1
        val reader = Thread {
            c.use {
                inRead.countDown()
                finish.await(5, TimeUnit.SECONDS)
                freedDuringRead = freed.get()
            }
        }
        reader.start()
        assertTrue(inRead.await(5, TimeUnit.SECONDS))
        c.close() // the screen closes while the read runs
        assertEquals(0, freed.get())
        finish.countDown()
        reader.join(5_000)
        assertEquals(0, freedDuringRead)
        assertEquals(1, freed.get())
        assertTrue(c.isClosed)
    }

    @Test fun manyReadersThenCloseFreesOnce() {
        val freed = AtomicInteger()
        val c = InUseCloser { freed.incrementAndGet() }
        val threads = (1..8).map { Thread { repeat(500) { c.use { Thread.yield() } } } }
        threads.forEach { it.start() }
        c.close()
        threads.forEach { it.join(10_000) }
        assertEquals(1, freed.get())
    }

    @Test fun releaseWithoutAcquireFailsAndKeepsTheCountRight() {
        val freed = AtomicInteger()
        val c = InUseCloser { freed.incrementAndGet() }
        try { c.release(); org.junit.Assert.fail("expected IllegalStateException") } catch (_: IllegalStateException) {}
        assertTrue(c.acquire())
        c.close()
        assertEquals(0, freed.get()) // still one real user
        c.release()
        assertEquals(1, freed.get())
    }
}
