package com.aksharlens.ui.parent

import org.junit.Assert.assertEquals
import org.junit.Test

/** The grown-up 4-digit code pad: choose, confirm, then enter. */
class CodePadTest {
    private fun CodePad.type(code: String): CodePad.Result {
        var last: CodePad.Result = CodePad.Result.None
        code.forEach { last = press(it.digitToInt()) }
        return last
    }

    @Test
    fun firstVisitChoosesThenConfirms() {
        val pad = CodePad(hasCode = false)
        assertEquals(CodePad.Stage.CHOOSE, pad.stage)
        assertEquals(CodePad.Result.None, pad.type("2580"))
        assertEquals(CodePad.Stage.AGAIN, pad.stage)
        assertEquals("", pad.typed)
        assertEquals(CodePad.Result.Save("2580"), pad.type("2580"))
    }

    @Test
    fun aDifferentSecondTypingStartsOverGently() {
        val pad = CodePad(hasCode = false)
        pad.type("1111")
        assertEquals(CodePad.Result.NotSame, pad.type("1112"))
        assertEquals(CodePad.Stage.CHOOSE, pad.stage)
        pad.type("4321")
        assertEquals(CodePad.Result.Save("4321"), pad.type("4321"))
    }

    @Test
    fun laterVisitsCheckOnTheFourthDigit() {
        val pad = CodePad(hasCode = true)
        assertEquals(CodePad.Stage.ENTER, pad.stage)
        assertEquals(CodePad.Result.None, pad.type("123"))
        assertEquals("123", pad.typed)
        pad.backspace()
        assertEquals("12", pad.typed)
        assertEquals(CodePad.Result.Check("1290"), pad.type("90"))
        assertEquals("", pad.typed)
        assertEquals(CodePad.Stage.ENTER, pad.stage)
    }

    @Test
    fun rotationKeepsTypedDigitsButNeverTheFirstCode() {
        val enter = CodePad(hasCode = true)
        enter.restore("25", CodePad.Stage.ENTER)
        assertEquals("25", enter.typed)
        assertEquals(CodePad.Result.Check("2580"), enter.type("80"))
        // "Type it once more" can't be restored (the first code is never saved): choose again.
        val again = CodePad(hasCode = false)
        again.restore("12", CodePad.Stage.AGAIN)
        assertEquals(CodePad.Stage.CHOOSE, again.stage)
        assertEquals("", again.typed)
    }
}
