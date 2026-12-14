package com.aksharlens.data

import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningRound
import com.aksharlens.data.screening.BundledScreeningContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledScreeningContentTest {
    private val content = BundledScreeningContent()

    @Test fun threeRoundsOfThreeInBothLanguages() {
        Lang.entries.forEach { lang ->
            val items = content.itemsFor(lang)
            assertEquals(9, items.size)
            assertEquals(ScreeningRound.entries, items.map { it.round }.distinct())
            ScreeningRound.entries.forEach { r -> assertEquals(3, items.count { it.round == r }) }
            assertTrue(items.all { it.lang == lang })
        }
    }

    @Test fun everyItemIsAnswerableAndUnique() {
        Lang.entries.flatMap { content.itemsFor(it) }.forEach { item ->
            assertEquals(3, item.options.size)
            assertEquals(1, item.options.count { it.id == item.expectedOptionId })
            assertEquals(3, item.options.map { it.label }.distinct().size)
            assertTrue(item.spokenPrompt.isNotBlank())
        }
        val ids = Lang.entries.flatMap { content.itemsFor(it) }.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test fun expectedAnswerMovesAround() {
        Lang.entries.forEach { lang ->
            val positions = content.itemsFor(lang).map { item -> item.options.indexOfFirst { it.id == item.expectedOptionId } }
            positions.zipWithNext().forEach { (a, b) -> assertNotEquals("same spot twice in a row ($lang)", a, b) }
        }
    }
}
