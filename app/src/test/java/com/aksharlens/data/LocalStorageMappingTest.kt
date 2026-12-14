package com.aksharlens.data

import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.RoundSummary
import com.aksharlens.core.contracts.ScreeningResult
import com.aksharlens.core.contracts.ScreeningRound
import com.aksharlens.core.contracts.Strength
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.contracts.SupportFlag
import com.aksharlens.data.db.toEntity
import com.aksharlens.data.db.toProfile
import com.aksharlens.data.db.toResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Room row <-> contract round trips, and the profile rules (C3). */
class LocalStorageMappingTest {
    private val child = ChildProfile(firstName = " Meera ", age = 8, classLabel = "  ", languages = setOf(Lang.HINDI))
    private val result = ScreeningResult(
        id = 3, takenAtMs = 99, lang = Lang.ENGLISH,
        rounds = listOf(RoundSummary(ScreeningRound.RHYME, 1, 3, 2_500), RoundSummary(ScreeningRound.SOUND_MATCH, 3, 3, 900)),
        flag = SupportFlag.MAY_NEED_SUPPORT,
        supportAreas = listOf(SupportArea.RHYME, SupportArea.LETTER_SOUNDS),
        strengths = listOf(Strength.FIRST_SOUNDS),
    )

    @Test fun childRoundTripTrimsAndDropsBlankClass() {
        val back = child.toEntity().toProfile()
        assertEquals("Meera", back.firstName)
        assertNull(back.classLabel)
        assertEquals(setOf(Lang.HINDI), back.languages)
    }

    @Test fun screeningRoundTrip() = assertEquals(result, result.toEntity().toResult())

    @Test fun unknownEnumNamesAreSkipped() {
        val e = result.toEntity().copy(supportAreasCsv = "RHYME,OLD_THING", flag = "???", roundsText = "BAD:1:1:1;RHYME:1:3:5")
        val r = e.toResult()
        assertEquals(listOf(SupportArea.RHYME), r.supportAreas)
        assertEquals(SupportFlag.ON_TRACK, r.flag)
        assertEquals(1, r.rounds.size)
    }

    @Test fun profileNeedsAChild() = assertNull(ProfileAssembler.assemble(null, result, emptyList(), null))

    @Test fun profileInventsNothingBeforeQuickCheck() {
        val p = ProfileAssembler.assemble(child, null, emptyList(), null)!!
        assertTrue(p.strengths.isEmpty())
        assertTrue(p.supportAreas.isEmpty())
        assertEquals(0L, p.updatedAtMs)
    }

    @Test fun matraWordsAddTrickyMatras() {
        val one = ProfileAssembler.assemble(child, result, listOf("किताब", "घर"), 5)!!
        assertTrue(SupportArea.TRICKY_MATRAS !in one.supportAreas)
        val two = ProfileAssembler.assemble(child, result, listOf("किताब", "पानी", "घर"), 500)!!
        assertEquals(listOf(SupportArea.RHYME, SupportArea.LETTER_SOUNDS, SupportArea.TRICKY_MATRAS), two.supportAreas)
        assertEquals(500L, two.updatedAtMs)
    }

    @Test fun trickyWordsCappedAtTen() {
        val p = ProfileAssembler.assemble(child, null, (1..15).map { "w$it" }, null)!!
        assertEquals(10, p.trickyWords.size)
    }
}
