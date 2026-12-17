package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LearnerModelTest {
    private val day = SkillRules.DAY_MS
    private val bd = SkillId(SkillKind.LOOKALIKE, "b|d", Lang.ENGLISH)
    private val iI = SkillId(SkillKind.MATRA, "ि|ी", Lang.HINDI)

    private fun memory(clock: () -> Long, store: SkillStore = NoStore) = SkillMemory(store, now = clock, saveInline = true)

    private object NoStore : SkillStore {
        override fun read(): String? = null
        override fun write(text: String) {}
        override fun delete() {}
    }

    private class MemStore(var text: String? = null) : SkillStore {
        override fun read() = text
        override fun write(text: String) { this.text = text }
        override fun delete() { text = null }
    }

    // --- Forgetting (half-life regression) ---

    @Test
    fun halfLifeGrowsWithRightAnswersAndShrinksWithHardOnes() {
        val base = SkillState.new(bd, 0)
        val strong = base.copy(right = 8, tries = 8)
        val hard = base.copy(hard = 6, tries = 6)
        val slow = base.copy(right = 4, slow = 4, tries = 4)
        val w = Forgetting.PRIOR
        assertTrue(Forgetting.halfLifeDays(strong, w) > Forgetting.halfLifeDays(base, w))
        assertTrue(Forgetting.halfLifeDays(hard, w) < Forgetting.halfLifeDays(base, w))
        assertTrue("slow answers fade faster", Forgetting.halfLifeDays(slow, w) < Forgetting.halfLifeDays(base.copy(right = 4, tries = 4), w))
        assertTrue("lens asks fade faster", Forgetting.halfLifeDays(base.copy(lens = 3), w) < Forgetting.halfLifeDays(base, w))
        assertEquals(1.0, Forgetting.recall(strong, 0, w), 1e-9)
        assertEquals("half-life means half", 0.5, Forgetting.recall(strong, (Forgetting.halfLifeDays(strong, w) * day).toLong(), w), 1e-3)
    }

    @Test
    fun sgdLearnsThatThisChildForgetsFasterThanExpected() {
        val s = SkillState.new(bd, 0).copy(right = 3, tries = 3, lastMs = 0)
        var w = Forgetting.PRIOR
        // Again and again the child had forgotten after 2 days: half-lives must come down.
        repeat(40) { w = Forgetting.sgd(w, s, 2 * day, observed = 0.0) }
        assertTrue(Forgetting.halfLifeDays(s, w) < Forgetting.halfLifeDays(s, Forgetting.PRIOR))
        // Remembered perfectly after 6 days: half-lives go up.
        var up = Forgetting.PRIOR
        repeat(40) { up = Forgetting.sgd(up, s, 6 * day, observed = 1.0) }
        assertTrue(Forgetting.halfLifeDays(s, up) > Forgetting.halfLifeDays(s, Forgetting.PRIOR))
        assertTrue("weights stay finite", up.all { it.isFinite() } && w.all { it.isFinite() })
    }

    @Test
    fun triesInTheSameLessonDoNotTeachTheForgettingModel() {
        val s = SkillState.new(bd, 0).copy(right = 1, tries = 1, lastMs = 0)
        assertEquals(Forgetting.PRIOR, Forgetting.sgd(Forgetting.PRIOR, s, 60_000, 0.0))
        assertEquals("a brand-new item has no gap to learn from", Forgetting.PRIOR, Forgetting.sgd(Forgetting.PRIOR, SkillState.new(bd, 0), 5 * day, 0.0))
    }

    // --- Mastery (BKT) ---

    @Test
    fun aRightAnswerFromTwoChoicesSaysLessThanFromFour() {
        val two = Mastery.update(0.5, Outcome.EASY, Mastery.params(SkillKind.LOOKALIKE, 2))
        val four = Mastery.update(0.5, Outcome.EASY, Mastery.params(SkillKind.LOOKALIKE, 4))
        assertTrue("$two < $four", two < four)
        val helped = Mastery.update(0.5, Outcome.EASY, Mastery.params(SkillKind.LOOKALIKE, 2, helped = true))
        assertTrue("Ollie showed it first: says even less", helped < two)
    }

    @Test
    fun masteryRisesWithRightAnswersAndOneSlipIsCapped() {
        var m = 0.5
        repeat(6) { m = Mastery.update(m, Outcome.EASY, Mastery.params(SkillKind.LETTER_SOUND, 4)) }
        assertTrue(m > 0.95)
        val after = Mastery.update(0.7, Outcome.STRUGGLED, Mastery.params(SkillKind.LETTER_SOUND, 4))
        assertEquals(0.7 - Mastery.MAX_DROP, after, 1e-9)
    }

    @Test
    fun predictedSuccessUsesChoicesAndHelp() {
        assertEquals(0.5 * 0.9 + 0.5 * 0.25, Mastery.predictSuccess(0.5, 4, false), 1e-9)
        assertTrue(Mastery.predictSuccess(0.5, 2, false) > Mastery.predictSuccess(0.5, 4, false))
        assertTrue(Mastery.predictSuccess(0.5, 2, true) > Mastery.predictSuccess(0.5, 2, false))
    }

    @Test
    fun parentBandsComeFromMastery() {
        val m = memory({ 0L })
        repeat(4) { m.record(bd, Outcome.STRUGGLED, evidence = Evidence(choices = 4)) }
        assertEquals(Band.SUPPORT, SkillRules.band(SkillRules.effective(m.get(bd)!!, 0)))
        repeat(8) { m.record(bd, Outcome.EASY, evidence = Evidence(choices = 4)) }
        assertEquals(Band.COMFORTABLE, SkillRules.band(SkillRules.effective(m.get(bd)!!, 0)))
    }

    // --- Thompson sampling ---

    @Test
    fun thompsonSamplingFavoursTheActivityThatHelps() {
        var arms = emptyMap<String, Arm>()
        repeat(20) {
            arms = ActivityArms.credit(arms, SkillKind.MATRA, Activity.MATRA_WORD, improved = true)
            arms = ActivityArms.credit(arms, SkillKind.MATRA, Activity.MATRA, improved = false)
        }
        val rnd = Random(1)
        val picks = List(200) { ActivityArms.choose(arms, SkillKind.MATRA, listOf(Activity.MATRA, Activity.MATRA_WORD), rnd) }
        assertTrue(picks.count { it == Activity.MATRA_WORD } > 180)
        // With no evidence both are tried.
        val fresh = List(200) { ActivityArms.choose(emptyMap(), SkillKind.MATRA, listOf(Activity.MATRA, Activity.MATRA_WORD), rnd) }
        assertTrue(fresh.count { it == Activity.MATRA } in 60..140)
    }

    @Test
    fun betaSamplesHaveTheRightMean() {
        val rnd = Random(3)
        val mean = List(4000) { ActivityArms.beta(3.0, 7.0, rnd) }.average()
        assertEquals(0.3, mean, 0.02)
    }

    @Test
    fun memoryCreditsTheActivityWhenTheChildDoesBetterNextTime() {
        var t = 0L
        val m = memory({ t })
        m.record(iI, Outcome.STRUGGLED, activity = Activity.MATRA_WORD)
        t += day
        m.record(iI, Outcome.EASY, activity = Activity.MATRA)
        t += day
        m.record(iI, Outcome.STRUGGLED, activity = Activity.MATRA)
        val arms = m.model.value.arms
        assertEquals(1.0, arms.getValue(ActivityArms.key(SkillKind.MATRA, Activity.MATRA_WORD)).wins, 1e-9)
        assertEquals(1.0, arms.getValue(ActivityArms.key(SkillKind.MATRA, Activity.MATRA)).losses, 1e-9)
    }

    // --- Signals and storage ---

    @Test
    fun signalsCarryEvidenceIntoTheModel() {
        var t = 0L
        val m = memory({ t })
        m.recordAll(Signals.lensWord("किताब", Lang.HINDI))
        val word = m.get(SkillId(SkillKind.WORD, "किताब", Lang.HINDI))!!
        assertEquals(1, word.lens)
        assertEquals(1, m.get(iI)!!.lens)
        m.recordAll(Signals.silentReading(Lang.HINDI, 4, 4, reReads = 5, longPauses = 0, enoughData = true))
        assertEquals("many look-backs count as slow", 1, m.get(SkillId(SkillKind.READING_FLOW, "reading", Lang.HINDI))!!.slow)
    }

    @Test
    fun modelAndCountsSurviveASaveAndAnOldV1FileStillLoads() {
        val store = MemStore()
        var t = 0L
        val m = memory({ t }, store)
        m.record(bd, Outcome.STRUGGLED, "picked d for b", Evidence(responseMs = 9000, choices = 4), Activity.SPOT_WORD)
        t += 2 * day
        m.record(bd, Outcome.EASY, null, Evidence(choices = 2), Activity.SPOT)
        val again = memory({ t }, store)
        assertEquals(m.skills.value, again.skills.value)
        assertEquals(m.model.value, again.model.value)
        assertEquals(Activity.SPOT_WORD, again.get(bd)!!.history.first().activity)
        assertEquals(1, again.get(bd)!!.slow)

        val v1 = "v1\ns\tLOOKALIKE\tENGLISH\tb|d\t0.4\t3\t0\t5\t1:STRUGGLED:picked d%3A b;2:EASY:;3:HELPED:\nd\t1\t60000\n"
        val old = SkillCodec.decode(v1)
        val s = old.skills.single()
        assertEquals(0.4f, s.strength, 1e-6f)
        assertEquals("picked d: b", s.history.first().detail)
        assertNull(s.history.first().activity)
        assertEquals(listOf(1, 1, 1), listOf(s.right, s.helped, s.hard))
        assertEquals(60000L, old.days[1L])
        assertEquals(LearnerModel.DEFAULT, old.model)
        val broken = SkillCodec.decode("v2\nw\t1,2,x\na\tMATRA/matra\tnope\t1\n")
        assertEquals(Forgetting.PRIOR, broken.model.weights)
        assertTrue(broken.model.arms.isEmpty())
    }

    @Test
    fun clearForgetsTheLearnedModelToo() {
        var t = 0L
        val m = memory({ t })
        m.record(iI, Outcome.STRUGGLED, activity = Activity.MATRA)
        t += day
        m.record(iI, Outcome.EASY, activity = Activity.MATRA)
        assertFalse(m.model.value == LearnerModel.DEFAULT)
        m.clear()
        assertEquals(LearnerModel.DEFAULT, m.model.value)
    }

    // --- Word helpers ---

    @Test
    fun firstLettersAndMatraSlots() {
        assertEquals("b", GradeWords.firstLetter("bed", Lang.ENGLISH))
        assertNull("sh is one sound", GradeWords.firstLetter("ship", Lang.ENGLISH))
        assertEquals("क", GradeWords.firstLetter("किताब", Lang.HINDI))
        assertNull("conjunct start", GradeWords.firstLetter("क्या", Lang.HINDI))
        assertEquals(0 to "क", GradeWords.matraSlot("किताब", "ि|ी"))
        assertEquals(2 to "न", GradeWords.matraSlot("पानी", "ि|ी"))
        assertNull(GradeWords.matraSlot("कमल", "ि|ी"))
        assertNotNull(GradeWords.rhymes[Lang.HINDI])
        GradeWords.rhymes.values.flatten().forEach { family -> assertTrue("a family has 2+ words: $family", family.size >= 2) }
    }
}
