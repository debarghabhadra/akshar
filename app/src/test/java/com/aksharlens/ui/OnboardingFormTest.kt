package com.aksharlens.ui

import com.aksharlens.ui.onboarding.OnboardingForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingFormTest {
    @Test fun cleansNames() {
        assertEquals("Aarav", OnboardingForm.cleanName("  Aarav"))
        assertEquals("मीरा", OnboardingForm.cleanName("मीरा"))
        assertEquals("Anna-Marie O'Neil", OnboardingForm.cleanName("Anna-Marie O'Neil"))
        assertEquals("Riya", OnboardingForm.cleanName("Riya123!@"))
        assertEquals(OnboardingForm.MAX_NAME, OnboardingForm.cleanName("a".repeat(50)).length)
    }

    @Test fun needsNameAndAge() {
        assertFalse(OnboardingForm.canContinue("", 7))
        assertFalse(OnboardingForm.canContinue("Aarav", null))
        assertTrue(OnboardingForm.canContinue("Aarav", 7))
    }
}
