package com.aksharlens.ui.practise.lesson

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Build the word: either copy of a repeated piece fills the next slot. */
class BuildWordOrderTest {

    @Test fun eitherCopyOfARepeatedPieceFits() {
        val papa = listOf("पा", "पा")
        // Before: tapping the second पा first was refused as out of order.
        assertEquals(1, BuildWordOrder.nextSlot(papa, emptyList(), 1))
        assertEquals(0, BuildWordOrder.nextSlot(papa, listOf(1), 0))
        val book = listOf("b", "o", "o", "k")
        assertEquals(2, BuildWordOrder.nextSlot(book, listOf(0), 2))
        assertEquals(1, BuildWordOrder.nextSlot(book, listOf(0, 2), 1))
        assertEquals(3, BuildWordOrder.nextSlot(book, listOf(0, 2, 1), 3))
    }

    @Test fun aPieceOutOfOrderIsStillNotPlaced() {
        val cat = listOf("c", "a", "t")
        assertNull(BuildWordOrder.nextSlot(cat, emptyList(), 2))
        assertEquals(0, BuildWordOrder.nextSlot(cat, emptyList(), 0))
        assertNull(BuildWordOrder.nextSlot(cat, listOf(0), 0))     // already placed
        assertNull(BuildWordOrder.nextSlot(cat, listOf(0, 1, 2), 1)) // word finished
        assertNull(BuildWordOrder.nextSlot(listOf("o", "o"), listOf(0), 0))
    }
}
