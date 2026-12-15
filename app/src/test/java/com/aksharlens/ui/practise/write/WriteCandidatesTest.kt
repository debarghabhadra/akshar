package com.aksharlens.ui.practise.write

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteCandidatesTest {
    @Test fun englishIsEveryLetter() = assertEquals(26, WriteCandidates.forUnit("b", hindi = false).size)

    @Test fun hindiVariants() {
        assertEquals(listOf("दि", "द", "दी"), WriteCandidates.forUnit("दि", hindi = true))
        assertTrue("धर".let { WriteCandidates.forUnit("घ", hindi = true) }.containsAll(listOf("घ", "ध")))
        assertEquals(listOf("बा", "वा", "ब"), WriteCandidates.forUnit("बा", hindi = true))
    }

    @Test fun englishUnits() = assertEquals(listOf("d", "o", "g"), WriteCandidates.englishUnits("Dog."))
}
