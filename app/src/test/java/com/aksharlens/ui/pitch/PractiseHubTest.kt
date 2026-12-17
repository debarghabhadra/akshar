package com.aksharlens.ui.pitch

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** My Story is hidden from the Practise hub; everything else on the hub stays. */
class PractiseHubTest {
    private val source = File("src/main/java/com/aksharlens/ui/pitch/PitchScreens.kt").readText()
    private val nav = File("src/main/java/com/aksharlens/ui/navigation/AksharNavHost.kt").readText()

    @Test
    fun myStoryIsHidden() {
        assertFalse(PractiseHub.SHOW_MY_STORY)
        val row = source.lines().single { "HubRow(\"My Story\"" in it }
        assertTrue("the My Story row must sit behind the flag", row.trim().startsWith("if (PractiseHub.SHOW_MY_STORY)"))
    }

    @Test
    fun theOtherGamesAreStillOnTheHub() {
        val shown = source.lines().map { it.trim() }.filter { it.startsWith("HubRow(\"") }.map { it.substringAfter("HubRow(\"").substringBefore('"') }
        assertEquals(
            listOf("Teach Ollie", "Letter Trace", "Write what you hear", "Show Ollie my writing", "Silent Reading Check"),
            shown,
        )
    }

    @Test
    fun myStoryCanComeBack() {
        // The screen and its route stay, so turning the flag on is all it takes.
        assertTrue("fun MyStoryScreen(" in source)
        assertTrue("composable(Routes.MY_STORY)" in nav)
    }
}
