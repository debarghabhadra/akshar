package com.aksharlens.ui.guide

import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.settings.AppLanguage
import com.aksharlens.ui.copy.Say
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideContentTest {
    private val banned = Regex("\\b(wrong|incorrect|fail(ed|ure)?|tests?|scores?|dyslexi\\w*|diagnos\\w*|seconds?|timer|hurry|quick(ly)?)\\b", RegexOption.IGNORE_CASE)

    @Test fun everyGuideHasTwoToFourSteps() {
        GuideFeature.entries.forEach { f -> assertTrue("${f.name} has ${f.steps.size} steps", f.steps.size in 2..4) }
    }

    @Test fun everyPlannedFeatureHasAGuide() {
        val names = GuideFeature.entries.map { it.name }.toSet()
        listOf("LIVE_LENS", "QUICK_CHECK", "TODAY", "LETTER_TRACE", "SILENT_READING", "WRITE_HEAR", "TEACH_OLLIE", "PARENT")
            .forEach { assertTrue(it, it in names) }
    }

    @Test fun childGuidesAreGentleShortAndBilingual() {
        GuideFeature.entries.filter { !it.forGrownUps }.flatMap { it.steps }.forEach { s ->
            assertTrue("banned word: ${s.say.en}", !banned.containsMatchIn(s.say.en))
            assertTrue("no Hindi line: ${s.say.en}", !s.say.hi.isNullOrBlank())
            assertTrue("too long for a child: ${s.say.en}", s.say.en.split(' ').size <= 20)
        }
    }

    @Test fun grownUpGuidesAreBilingualToo() {
        GuideFeature.entries.flatMap { it.steps }.forEach { assertTrue(it.say.en, !it.say.hi.isNullOrBlank()) }
    }

    @Test fun silentReadingSaysThePictureIsNeverSaved() {
        assertTrue(GuideFeature.SILENT_READING.steps.any { "never saved" in it.say.en })
    }

    @Test fun ollieSpeaksTheFamilysLanguage() {
        val say = Say("Hello", "नमस्ते")
        assertEquals("Hello" to Lang.ENGLISH, GuideSpeech.line(say, AppLanguage.ENGLISH))
        assertEquals("नमस्ते" to Lang.HINDI, GuideSpeech.line(say, AppLanguage.HINDI))
        assertEquals("Hello" to Lang.ENGLISH, GuideSpeech.line(Say("Hello"), AppLanguage.HINDI))
    }
}
