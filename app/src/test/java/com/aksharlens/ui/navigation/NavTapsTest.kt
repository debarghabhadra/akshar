package com.aksharlens.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavTapsTest {
    @Test fun onlyTheTopScreenActs() {
        assertTrue(NavTaps.isTop("home-1", "home-1"))
        assertFalse(NavTaps.isTop("trace-2", "home-1")) // second tap after Trace opened
        assertFalse(NavTaps.isTop(null, "home-1"))
    }

    @Test fun secondBackPressInsideTheWindowExits() {
        val b = BackToExit(windowMs = 2_000)
        assertFalse(b.press(10_000))
        assertTrue(b.press(11_500))
    }

    @Test fun slowSecondPressOnlyShowsTheHintAgain() {
        val b = BackToExit(windowMs = 2_000)
        assertFalse(b.press(10_000))
        assertFalse(b.press(12_500))
        assertTrue(b.press(13_000))
    }

    @Test fun afterExitTheCountStartsAgain() {
        val b = BackToExit(windowMs = 2_000)
        b.press(0); assertTrue(b.press(100))
        assertFalse(b.press(200))
    }
}
