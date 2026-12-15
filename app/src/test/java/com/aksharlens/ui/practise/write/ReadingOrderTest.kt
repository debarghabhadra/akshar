package com.aksharlens.ui.practise.write

import com.aksharlens.core.contracts.NRect
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingOrderTest {
    private fun w(t: String, x: Float, y: Float, h: Float = 0.06f) = t to NRect(x, y, x + 0.12f, y + h)

    @Test fun aSentenceThatRisesToTheRightStaysInOrder() {
        // "He walke to Schol" written uphill: each word a little higher than the one before.
        val words = listOf(w("Schol", 0.70f, 0.30f), w("to", 0.52f, 0.34f), w("walke", 0.30f, 0.38f), w("He", 0.10f, 0.42f))
        assertEquals(listOf("He", "walke", "to", "Schol"), ReadingOrder.order(words))
    }

    @Test fun twoLinesTopToBottom() {
        val words = listOf(w("cat", 0.4f, 0.6f), w("the", 0.1f, 0.6f), w("sat", 0.4f, 0.2f), w("A", 0.1f, 0.2f))
        assertEquals(listOf("A", "sat", "the", "cat"), ReadingOrder.order(words))
    }
}
