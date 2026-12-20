package com.aksharlens.ui.copy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Hindi version: lines are found, changing parts are kept, and the Hindi stays gentle. */
class HindiCopyTest {
    @Test fun wholeLinesAndChangingParts() {
        assertEquals("अगला अक्षर", HindiCopy.translate("Next letter"))
        assertEquals("राउंड 2 / 3", HindiCopy.translate("Round 2 of 3"))
        assertEquals("तुमने cat लिखा! बहुत सुंदर।", HindiCopy.translate("You wrote cat! Lovely."))
        // A changing part that is itself known is translated too.
        assertEquals("घर पर करें: शब्द धीरे बोलें और हर आवाज़ पर एक उंगली थपथपाएँ, फिर हर थपकी पर एक अक्षर लिखें।",
            HindiCopy.translate("Try at home: Say the word slowly and tap one finger per sound, then write one letter per tap."))
        assertEquals("कुछ नया: क की आवाज़।", HindiCopy.translate("Something new: the sound of क."))
        // Words from a book and names are not app copy.
        assertNull(HindiCopy.translate("tiger"))
        assertNull(HindiCopy.translate("Asha"))
    }

    @Test fun hindiIsGentleForChildren() {
        // Hindi for wrong, fail, test, exam, score, dyslexia; the one parent line about misreads is allowed.
        val banned = Regex("गलत|ग़लत|फेल|फ़ेल|टेस्ट|परीक्षा|स्कोर|डिस्लेक्सिया")
        val parentOnly = listOf("ओली ने जो गलत पढ़ा")
        (HindiCopy.exact.values + HindiCopy.patterns.map { it.second }).forEach { hi ->
            if (parentOnly.none { hi.contains(it) }) assertTrue("not gentle: $hi", !banned.containsMatchIn(hi))
        }
    }

    @Test fun everyPatternKeepsItsParts() {
        HindiCopy.patterns.forEach { (en, hi) ->
            val a = Regex("\\{\\d}").findAll(en).map { it.value }.toSet()
            val b = Regex("\\{\\d}").findAll(hi).map { it.value }.toSet()
            assertEquals(en, a, b)
        }
    }

    /** Every fixed line on a child or parent screen has its Hindi (so nothing is left in English). */
    @Test fun screensAreCovered() {
        val root = listOf("src/main/java/com/aksharlens", "app/src/main/java/com/aksharlens").map(::File).first { it.isDirectory }
        val files = root.walkTopDown().filter { it.extension == "kt" && (it.readText().contains("import com.aksharlens.ui.components.Text") || it.parentFile?.name == "components") }
        val q = "\"((?:[^\"\\\\$]|\\\\.)*)\""
        val literal = Regex("(?:Text|AksharButton|TopBar|OllieSays|PillBadge|NavRow|SwitchRow|ChoiceChip)\\(\\s*$q")
        val missing = files.flatMap { f ->
            literal.findAll(f.readText()).map { it.groupValues[1].replace("\\\"", "\"") }
                .filter { Regex("[A-Za-z]{2,}").containsMatchIn(it) && HindiCopy.translate(it) == null }
                .map { "${f.name}: $it" }.toList()
        }.toList().distinct()
        println("untranslated:\n" + missing.joinToString("\n"))
        assertTrue("untranslated:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    @Test fun audit3LinesAreInHindi() {
        listOf("What helps most", "Strengths", "Press Back again to exit", "Teacher support QR code", "no practice",
            "Akshar 1.0.0 • Offline", "Step 2 of 4", "Hear cat", "Piece 1", "Choice 2", "3 min", "Listen to कि")
            .forEach { en -> val hi = HindiCopy.translate(en).orEmpty(); assertTrue("not translated: $en -> $hi", hi != en && hi.any { it in '\u0900'..'\u097F' }) }
        assertTrue(listOf("सुनो और छुओ").none { old -> HindiCopy.translate("Quick Check").orEmpty().contains(old) })
    }
}
