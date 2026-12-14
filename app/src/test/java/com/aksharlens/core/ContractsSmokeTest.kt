package com.aksharlens.core

import com.aksharlens.core.contracts.ColourRole
import com.aksharlens.core.contracts.MatraSpec
import com.aksharlens.core.fakes.DemoPage
import com.aksharlens.core.fakes.FakeWordDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Integrator-owned. Guards the frozen contracts and the demo data every track relies on. */
class ContractsSmokeTest {
    @Test
    fun demoPageHasKitaab() {
        assertEquals("किताब", DemoPage.kitaab.text)
        assertTrue(DemoPage.page.words.isNotEmpty())
    }

    @Test
    fun matraIsAlwaysCoral() {
        val glyphs = FakeWordDecoder().decode("किताब").glyphs
        glyphs.filter { it.role == ColourRole.MATRA }.forEach {
            assertEquals(MatraSpec.CORAL, MatraSpec.colourFor(it))
        }
    }

    @Test
    fun leftMatraIsSpokenAfterConsonant() {
        val g = FakeWordDecoder().decode("किताब").glyphs
        assertEquals(listOf("क", "ि", "त", "ा", "ब"), g.map { it.text })
        val i = g.first { it.text == "ि" }
        assertTrue("ि is written before क", i.writtenIndex < g.first { it.text == "क" }.writtenIndex)
        assertEquals("◌ि", i.displayText)
    }
}
