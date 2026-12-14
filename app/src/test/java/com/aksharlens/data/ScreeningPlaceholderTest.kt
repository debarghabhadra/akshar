package com.aksharlens.data

import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.SupportFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TRACK C placeholder test: the PRD M4 scoring rule. */
class ScreeningPlaceholderTest {
    private val items = DataModule.screeningContent().itemsFor(Lang.HINDI)

    private fun answer(matchRound: (Int) -> Boolean) = items.mapIndexed { i, item ->
        val ok = matchRound(i)
        ItemResponse(
            item.id, item.round,
            if (ok) item.expectedOptionId else item.options.first { it.id != item.expectedOptionId }.id,
            ok, 3_000, 0,
        )
    }

    @Test
    fun nineItemsThreeRounds() {
        assertEquals(9, items.size)
        assertEquals(3, items.map { it.round }.distinct().size)
    }

    @Test
    fun allMatchedIsOnTrack() {
        val r = DataModule.screeningScorer().score(answer { true }, Lang.HINDI, 0)
        assertEquals(SupportFlag.ON_TRACK, r.flag)
        assertTrue(r.supportAreas.isEmpty())
    }

    @Test
    fun twoWeakRoundsMayNeedSupport() {
        val r = DataModule.screeningScorer().score(answer { it >= 6 }, Lang.HINDI, 0)
        assertEquals(SupportFlag.MAY_NEED_SUPPORT, r.flag)
        assertEquals(2, r.supportAreas.size)
    }

    @Test
    fun teacherCardFitsInQr() {
        val text = DataModule.teacherCardEncoder().encode(
            com.aksharlens.core.contracts.TeacherCard("Aarav", "Class 2", listOf("a".repeat(200), "b".repeat(200)), emptyList()),
        )
        assertTrue(text.length <= com.aksharlens.core.contracts.TeacherCardEncoder.MAX_CHARS)
    }
}
