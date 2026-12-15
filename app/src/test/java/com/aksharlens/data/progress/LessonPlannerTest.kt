package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonPlannerTest {
    private val day = SkillRules.DAY_MS
    private val both = setOf(Lang.HINDI, Lang.ENGLISH)

    private fun child(vararg tries: Pair<SkillId, Outcome>, at: Long = 0): Map<SkillId, SkillState> {
        var t = at
        val m = SkillMemory(object : SkillStore {
            override fun read(): String? = null
            override fun write(text: String) {}
            override fun delete() {}
        }, now = { t++ }, saveInline = true)
        tries.forEach { (id, o) -> m.record(id, o) }
        return m.skills.value
    }

    private val bd = SkillId(SkillKind.LOOKALIKE, "b|d", Lang.ENGLISH)
    private val iI = SkillId(SkillKind.MATRA, "ि|ी", Lang.HINDI)

    @Test
    fun newChildGetsAFullVariedStarterLesson() {
        val plan = LessonPlanner.plan(emptyMap(), both, 0, seed = 1)
        assertEquals(LessonPlanner.SIZE, plan.size)
        assertTrue("both languages", plan.map { it.skill.lang }.toSet() == both)
        assertTrue("starts with look-alike letters", plan.any { it is LessonStep.Spot || it is LessonStep.Trace })
        assertTrue("mixes activity types: $plan", plan.map { it::class }.distinct().size >= 2)
    }

    @Test
    fun childWhoMixesUpBAndDGetsItFirstAndOften() {
        val skills = child(*Array(6) { bd to Outcome.STRUGGLED }, SkillId(SkillKind.LETTER_SHAPE, "a", Lang.ENGLISH) to Outcome.EASY)
        val plan = LessonPlanner.plan(skills, setOf(Lang.ENGLISH), 10, seed = 2)
        val spot = plan.filterIsInstance<LessonStep.Spot>().first { it.skill == bd }
        assertTrue("b or d is the target", spot.target in setOf("b", "d"))
        assertTrue("easier after two hard tries", spot.easier)
        assertEquals(2, spot.options.size)
        assertTrue(spot.options.containsAll(listOf("b", "d")))
    }

    @Test
    fun matraTroubleBringsMatraMatch() {
        val skills = child(iI to Outcome.HELPED, iI to Outcome.STRUGGLED, iI to Outcome.HELPED)
        val plan = LessonPlanner.plan(skills, setOf(Lang.HINDI), 10, seed = 3)
        val m = plan.filterIsInstance<LessonStep.Matra>().first { it.skill == iI }
        assertEquals(2, m.options.size)
        assertTrue(m.target in m.options)
        assertTrue(m.options.any { it.endsWith("ि") } && m.options.any { it.endsWith("ी") })
    }

    @Test
    fun strongItemsRestUntilTheyAreDueAndThenComeBackAsReview() {
        val a = SkillId(SkillKind.LETTER_SHAPE, "a", Lang.ENGLISH)
        val skills = child(*Array(8) { a to Outcome.EASY })
        assertFalse(LessonPlanner.plan(skills, setOf(Lang.ENGLISH), 2 * day, seed = 4).any { it.skill == a })
        val later = LessonPlanner.plan(skills, setOf(Lang.ENGLISH), 10 * day, seed = 4)
        assertEquals("review comes first as an easy win", a, later.first().skill)
    }

    @Test
    fun strugglingChildGetsNoNewItemsWhenTheMemoryIsFull() {
        val ids = (0 until 8).map { SkillId(SkillKind.LETTER_SOUND, Curriculum.englishLetters[it], Lang.ENGLISH) }
        val skills = child(*ids.flatMap { id -> List(3) { id to Outcome.STRUGGLED } }.toTypedArray())
        val plan = LessonPlanner.plan(skills, setOf(Lang.ENGLISH), 10, seed = 5)
        assertTrue("only known weak items: $plan", plan.all { it.skill in ids })
    }

    @Test
    fun hardStepComesBackOnceGentlerAtTheEnd() {
        val plan = LessonPlanner.plan(emptyMap(), setOf(Lang.ENGLISH), 0, seed = 6)
        val s = LessonSession(plan)
        val first = s.current!!
        s.complete(Outcome.STRUGGLED)
        assertEquals(plan.size + 1, s.total)
        repeat(plan.size - 1) { s.complete(Outcome.EASY) }
        val again = s.current!!
        assertEquals(first.skill, again.skill)
        assertTrue(again.easier)
        s.complete(Outcome.STRUGGLED) // no second retry
        assertTrue(s.isDone)
    }

    @Test
    fun plansAreRepeatableForTheSameSeed() {
        assertEquals(LessonPlanner.plan(emptyMap(), both, 0, 9), LessonPlanner.plan(emptyMap(), both, 0, 9))
    }
}
