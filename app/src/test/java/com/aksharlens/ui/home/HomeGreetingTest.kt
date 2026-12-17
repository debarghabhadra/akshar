package com.aksharlens.ui.home

import com.aksharlens.ui.guide.GuideFeature
import com.aksharlens.ui.home.HomeGreeting.PartOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGreetingTest {
    @Test fun partOfDayCoversEveryHour() {
        assertEquals(PartOfDay.NIGHT, HomeGreeting.partOfDay(0))
        assertEquals(PartOfDay.NIGHT, HomeGreeting.partOfDay(4))
        assertEquals(PartOfDay.MORNING, HomeGreeting.partOfDay(5))
        assertEquals(PartOfDay.MORNING, HomeGreeting.partOfDay(11))
        assertEquals(PartOfDay.AFTERNOON, HomeGreeting.partOfDay(12))
        assertEquals(PartOfDay.AFTERNOON, HomeGreeting.partOfDay(16))
        assertEquals(PartOfDay.EVENING, HomeGreeting.partOfDay(17))
        assertEquals(PartOfDay.EVENING, HomeGreeting.partOfDay(20))
        assertEquals(PartOfDay.NIGHT, HomeGreeting.partOfDay(21))
        assertEquals(PartOfDay.NIGHT, HomeGreeting.partOfDay(23))
    }

    @Test fun greetsByNameInEnglishAndHindi() {
        val say = HomeGreeting.say("Riya", 9)
        assertEquals("Good morning, Riya!", say.en)
        assertEquals("सुप्रभात, Riya!", say.hi)
        assertEquals("Good evening, Riya!", HomeGreeting.say(" Riya ", 18).en)
    }

    @Test fun noNameMeansFriendLikeBefore() {
        assertEquals("Hello, friend!", HomeGreeting.say(null, 22).en)
        assertEquals("नमस्ते, दोस्त!", HomeGreeting.say("  ", 22).hi)
    }

    @Test fun everyGreetingIsShortAndBilingual() {
        (0..23).forEach { h ->
            val say = HomeGreeting.say("Riya", h)
            assertTrue(say.en, say.en.split(' ').size <= 4)
            assertFalse(say.en, say.hi.isNullOrBlank())
        }
    }

    @Test fun liveLensTipsNoLongerTalkAboutAPracticePage() {
        GuideFeature.LIVE_LENS.steps.forEach { assertFalse(it.say.en, "practice page" in it.say.en.lowercase()) }
    }
}
