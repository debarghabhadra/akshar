package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WritingSignalsTest {
    private fun checks(vararg p: Pair<String, String>) = WritingCheck.checkAll(p.toList())

    @Test fun patternsBecomeSkillsOncePerCheck() {
        val s = Signals.writing(checks("dog" to "bog", "bad" to "dad", "girl" to "gril"), dictation = false)
        val ids = s.map { it.id }
        assertTrue(SkillId(SkillKind.LOOKALIKE, "b|d", Lang.ENGLISH) in ids)
        assertEquals(1, ids.count { it.kind == SkillKind.LOOKALIKE }) // b|d twice -> once
        assertTrue(SkillId(SkillKind.SPELLING, "order", Lang.ENGLISH) in ids)
        assertTrue(SkillId(SkillKind.WRITE_WORD, "girl", Lang.ENGLISH) in ids)
        assertTrue(s.all { it.outcome == Outcome.HELPED })
        assertTrue(s.first { it.id.kind == SkillKind.SPELLING }.detail == "wrote gril for girl")
    }

    @Test fun sameWordCountsOnlyInDictation() {
        assertTrue(Signals.writing(checks("bed" to "bed"), dictation = false).isEmpty())
        assertEquals(Outcome.EASY, Signals.writing(checks("bed" to "bed"), dictation = true).single().outcome)
    }

    @Test fun unreadableWordsAreSkipped() {
        assertTrue(Signals.writing(checks("elephant" to "zzq"), dictation = true).isEmpty())
    }

    @Test fun hindiMatraSwapGoesToTheMatraPair() {
        val ids = Signals.writing(checks("दिन" to "दीन"), dictation = true).map { it.id }
        assertTrue(SkillId(SkillKind.MATRA, "ि|ी", Lang.HINDI) in ids)
    }

    @Test fun plannerTurnsWritingSkillsIntoSteps() {
        val r = Random(1)
        val order = LessonPlanner.stepFor(SkillId(SkillKind.SPELLING, "order", Lang.ENGLISH), null, r)
        assertTrue(order is LessonStep.BuildWord)
        val sound = LessonPlanner.stepFor(SkillId(SkillKind.SPELLING, "ph|f", Lang.ENGLISH), null, r)
        assertTrue(sound is LessonStep.WriteWord && sound.word in Curriculum.soundWords.getValue("ph"))
        val word = LessonPlanner.stepFor(SkillId(SkillKind.WRITE_WORD, "girl", Lang.ENGLISH), null, r)
        // A word never tried before: predicted first-try success is about 50 % unaided, so Ollie
        // shows it first (difficulty aims at 75 %).
        assertEquals(LessonStep.WriteWord(SkillId(SkillKind.WRITE_WORD, "girl", Lang.ENGLISH), "girl", true), word)
    }

    @Test fun weakWritingSkillsShowUpInTheNextLesson() {
        val now = 100L * SkillRules.DAY_MS
        var skills = emptyMap<SkillId, SkillState>()
        repeat(3) { i ->
            Signals.writing(checks("girl" to "gril", "phone" to "fone"), dictation = true).forEach { sig ->
                val old = skills[sig.id] ?: SkillState.new(sig.id, now)
                skills = skills + (sig.id to SkillRules.update(old, Attempt(now - (3 - i) * SkillRules.DAY_MS, sig.outcome, sig.detail)))
            }
        }
        val plan = LessonPlanner.plan(skills, setOf(Lang.ENGLISH), now, seed = 3)
        assertTrue(plan.any { it.skill.kind == SkillKind.SPELLING || it.skill.kind == SkillKind.WRITE_WORD })
    }

    @Test fun parentWritingSummary() {
        val now = 10L * SkillRules.DAY_MS
        val sig = Signals.writing(checks("girl" to "gril", "dog" to "bog", "sun" to "sun"), dictation = true)
        val skills = sig.associate { it.id to SkillRules.update(SkillState.new(it.id, now), Attempt(now, it.outcome, it.detail)) }
        val w = ParentReportBuilder.writingSummary(skills.values.toList())
        assertNotNull(w)
        assertEquals(3, w!!.wordsChecked)
        assertTrue(w.patterns.any { it.example == "Wrote gril for girl." && it.title == "Keeping letters in order when writing" })
        assertTrue(w.patterns.any { it.example == "Wrote bog for dog." })
        assertNull(ParentReportBuilder.writingSummary(emptyList()))
    }
}
