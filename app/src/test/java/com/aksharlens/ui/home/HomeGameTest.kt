package com.aksharlens.ui.home

import com.aksharlens.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGameTest {
    @Test fun everyGameFromTheOldPractiseHubIsStillOnHome() {
        // The hub is gone, so Home is the only way in. My Story was a "coming soon" placeholder.
        val routes = HomeGame.entries.map { it.route }.toSet()
        listOf(Routes.LETTER_TRACE, Routes.TEACH_OLLIE, Routes.WRITE_HEAR, Routes.WRITING_PHOTO, Routes.SILENT_READING, Routes.QUICK_CHECK)
            .forEach { assertTrue(it, it in routes) }
    }

    @Test fun tilesFillEveryRowSoTheyAreAllTheSameSize() {
        assertEquals(0, HomeGame.entries.size % 2)
        assertEquals(HomeGame.entries.size, HomeGame.entries.map { it.route }.toSet().size)
    }

    @Test fun moreGamesIsGone() {
        assertFalse(HomeGame.entries.any { "more" in it.title.lowercase() })
        assertFalse(Routes::class.java.declaredFields.any { it.name == "PRACTISE" })
    }

    @Test fun titlesAreShort() {
        HomeGame.entries.forEach { assertTrue(it.title, it.title.split(' ').size <= 4) }
    }
}
