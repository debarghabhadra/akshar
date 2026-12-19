package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.handwriting.SpellGuesser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PracticeWordsTest {
    private val g: SpellGuesser by lazy {
        val d = listOf(File("src/main/assets/handwriting"), File("app/src/main/assets/handwriting")).first { it.exists() }
        SpellGuesser.load(File(d, "spell_costs.tsv").readLines().asSequence(), File(d, "lexicon.tsv").readLines().asSequence())
    }

    @Test fun misspellingsBecomeTheMeantWord() {
        mapOf("liek" to "like", "goeng" to "going", "tha" to "the", "frend" to "friend", "wnet" to "went", "becuase" to "because")
            .forEach { (read, meant) -> assertEquals(read, meant, PracticeWords.correct(g, read)) }
    }

    @Test fun realWordsStayAndJunkIsLeftOut() {
        listOf("bird", "zoo", "mango", "squirrel", "umbrella", "tiger").forEach { assertEquals(it, PracticeWords.correct(g, it)) }
        listOf("qoeng", "teh", "xqzt", "ckat").forEach { assertNull(it, PracticeWords.correct(g, it)) }
    }

    @Test fun lessonsTeachOnlyCorrectSpellings() {
        val check = PracticeWords.checker(g)
        var t = 0L
        val m = SkillMemory(object : SkillStore {
            override fun read(): String? = null
            override fun write(text: String) {}
            override fun delete() {}
        }, now = { t++ }, saveInline = true)
        listOf("liek", "qoeng", "bird").forEach { m.record(SkillId(SkillKind.WORD, it, Lang.ENGLISH), Outcome.HELPED) }
        val skills = m.skills.value
        val plan = LessonPlanner.plan(skills, setOf(Lang.ENGLISH), 10_000_000L, seed = 7, bookWords = listOf("liek", "qoeng"), check = check)
        val shown = plan.joinToString(" ") { it.toString() }
        assertFalse(shown, "liek" in shown)
        assertFalse(shown, "qoeng" in shown)
        val words = WordSource(skills, listOf("liek", "qoeng"), check).all(Lang.ENGLISH)
        assertTrue(words.toString(), "like" in words && "liek" !in words && "qoeng" !in words)
    }

    @Test fun hindiWordsPassThrough() {
        assertEquals("मछली", PracticeWords.checker(g)("मछली", Lang.HINDI))
    }
}
