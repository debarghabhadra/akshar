package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    @Test
    fun difficultyAimsAtThreeInFourRightFirstTime() {
        // Well known: hardest setting is still easy enough.
        assertEquals(LessonPlanner.Difficulty(4, false), LessonPlanner.difficulty(0.95, null, 4))
        // Not known at all: fewest choices and Ollie shows it first.
        assertEquals(LessonPlanner.Difficulty(2, true), LessonPlanner.difficulty(0.05, null, 4))
        // In between: each pick is the setting closest to 75 %.
        listOf(0.3, 0.5, 0.7).forEach { k ->
            val d = LessonPlanner.difficulty(k, null, 4)
            val p = Mastery.predictSuccess(k, d.choices, d.easier)
            val all = listOf(4, 3, 2).map { Mastery.predictSuccess(k, it, false) } + Mastery.predictSuccess(k, 2, true)
            assertEquals(all.minOf { kotlin.math.abs(it - LessonPlanner.TARGET_SUCCESS) }, kotlin.math.abs(p - LessonPlanner.TARGET_SUCCESS), 1e-9)
        }
        // Writing and tracing: only "easier" can change.
        assertEquals(LessonPlanner.Difficulty(null, false), LessonPlanner.difficulty(0.9, null, null))
    }

    @Test
    fun newTemplatesUseTheChildsOwnWordsFirst() {
        val r = kotlin.random.Random(4)
        val m = SkillId(SkillKind.LETTER_SOUND, "म", Lang.HINDI)
        val words = WordSource(child(SkillId(SkillKind.WORD, "मछली", Lang.HINDI) to Outcome.HELPED), emptyList())
        assertEquals(listOf("मछली"), words.startingWith("म", Lang.HINDI))
        val onlyFirstSound = LearnerModel(arms = mapOf(ActivityArms.key(SkillKind.LETTER_SOUND, Activity.HEAR_FIND) to Arm(0.0, 50.0), ActivityArms.key(SkillKind.LETTER_SOUND, Activity.FIRST_SOUND) to Arm(50.0, 0.0)))
        val step = LessonPlanner.stepFor(m, null, r, onlyFirstSound, words) as LessonStep.FirstSound
        assertEquals("मछली", step.word)
        assertEquals("म", step.target)
        assertTrue(step.target in step.options)

        val matraWord = LearnerModel(arms = mapOf(ActivityArms.key(SkillKind.MATRA, Activity.MATRA) to Arm(0.0, 50.0), ActivityArms.key(SkillKind.MATRA, Activity.MATRA_WORD) to Arm(50.0, 0.0)))
        val mw = LessonPlanner.stepFor(iI, null, r, matraWord, WordSource(emptyMap(), listOf("पानी"))) as LessonStep.Matra
        assertEquals("पानी", mw.word)
        assertEquals("नी", mw.target)
        assertEquals(setOf("नि", "नी"), mw.options.toSet())
        assertEquals("पा_", mw.prompt)
        assertEquals(Activity.MATRA_WORD, mw.activity)

        val spotWord = LearnerModel(arms = mapOf(ActivityArms.key(SkillKind.LOOKALIKE, Activity.SPOT) to Arm(0.0, 50.0), ActivityArms.key(SkillKind.LOOKALIKE, Activity.SPOT_WORD) to Arm(50.0, 0.0)))
        val sw = LessonPlanner.stepFor(bd, null, r, spotWord, WordSource(emptyMap(), emptyList())) as LessonStep.Spot
        assertNotNull(sw.word)
        assertTrue("one clear answer: ${sw.word}", (if (sw.target == "b") "d" else "b") !in sw.word!!)
        assertEquals(sw.word!!.replaceFirst(sw.target, "_"), sw.prompt)
        assertTrue(sw.options.containsAll(listOf("b", "d")))
    }

    @Test
    fun theWordWithAGapNeverShowsTheAnswerElsewhere() {
        val words = WordSource(emptyMap(), listOf("dad", "दीदी", "पानी"))
        assertTrue(words.forLookalike(bd, "d") != "dad")
        repeat(30) { seed -> assertTrue(words.forLookalike(bd, "d", kotlin.random.Random(seed)) != "dad") }
        assertEquals(listOf("पानी"), words.withMatra("ि|ी"))
        for ((a, b) in Lookalikes.pairs) {
            val lang = Lookalikes.langOf(a)
            val id = SkillId(SkillKind.LOOKALIKE, Lookalikes.pairKey(a, b), lang)
            for (letter in listOf(a, b)) {
                val w = WordSource(emptyMap(), emptyList()).forLookalike(id, letter) ?: continue
                assertEquals("$letter appears once in $w", w.indexOf(letter), w.lastIndexOf(letter))
            }
        }
    }

    @Test
    fun rhymeStepHasExactlyOneRhymingChoice() {
        val rhyme = SkillId(SkillKind.RHYME, "rhyme", Lang.ENGLISH)
        repeat(20) { seed ->
            val st = LessonPlanner.stepFor(rhyme, null, kotlin.random.Random(seed)) as LessonStep.Rhyme
            val family = GradeWords.rhymes.getValue(Lang.ENGLISH).first { st.word in it }
            assertTrue(st.target in family && st.target != st.word)
            assertEquals("only the target rhymes: $st", 1, st.options.count { it in family })
        }
    }

    @Test
    fun newItemsTakeTurnsBetweenLanguages() {
        val skills = child(*Array(6) { i -> SkillId(SkillKind.LETTER_SOUND, Curriculum.hindiVowels[i], Lang.HINDI) to Outcome.EASY })
        val plan = LessonPlanner.plan(skills, both, 10 * day, seed = 1)
        assertTrue("the new item is English, the language with fewer items: $plan", plan.any { it.reason == PickReason.NEW && it.skill.lang == Lang.ENGLISH })
    }

    @Test
    fun everyStepSaysWhyItWasPickedAndTheCardExplainsIt() {
        val skills = child(*Array(4) { bd to Outcome.STRUGGLED }, SkillId(SkillKind.WORD, "किताब", Lang.HINDI) to Outcome.HELPED, at = 9 * day)
        val withLens = skills.mapValues { (id, s) -> if (id.kind == SkillKind.WORD) s.copy(lens = 1) else s }
        val plan = LessonPlanner.plan(withLens, both, 10 * day, seed = 2)
        assertEquals(PickReason.TRICKY, plan.first { it.skill == bd }.reason)
        assertEquals(PickReason.FROM_BOOK, plan.first { it.skill.kind == SkillKind.WORD }.reason)
        val lines = NextLesson.lines(plan)
        assertEquals("More b and d today, because these were tricky this week.", lines.first())
        assertTrue(lines.any { it.startsWith("The word किताब from the book") })
        assertTrue(lines.size <= NextLesson.MAX_LINES)
        val banned = Regex("\\b(wrong|incorrect|fail|failed|score|dyslexia|diagnosis|test)\\b", RegexOption.IGNORE_CASE)
        PickReason.entries.forEach { r -> assertFalse(banned.containsMatchIn(NextLesson.line(LessonStep.Trace(SkillId(SkillKind.LETTER_SHAPE, "b", Lang.ENGLISH), false, r)))) }
        // The preview is the lesson the child will get: same inputs, same seed.
        val now = 10 * day
        val preview = NextLesson.preview(withLens, LearnerModel.DEFAULT, both, emptyList(), now)
        assertEquals(NextLesson.lines(LessonPlanner.plan(withLens, both, now, LessonPlanner.seedFor(withLens, now))), preview)
    }
}
