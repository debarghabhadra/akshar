package com.aksharlens.core

import android.content.ComponentCallbacks2
import com.aksharlens.TrimPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@Suppress("DEPRECATION")
class TrimPlanTest {
    @Test fun hiddenOrCriticalFreesVoicesToo() {
        assertEquals(TrimPlan(voices = true), TrimPlan.forLevel(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertEquals(TrimPlan(voices = true), TrimPlan.forLevel(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
        assertEquals(TrimPlan(voices = true), TrimPlan.forLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
    }

    @Test fun lowFreesSpeechModelsOnly() {
        assertEquals(TrimPlan(voices = false), TrimPlan.forLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
    }

    @Test fun moderateDoesNothing() {
        assertNull(TrimPlan.forLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
    }
}
