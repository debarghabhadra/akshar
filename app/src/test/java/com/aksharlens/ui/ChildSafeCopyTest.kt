package com.aksharlens.ui

import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.screening.BundledScreeningContent
import com.aksharlens.ui.copy.ChildCopy
import com.aksharlens.ui.copy.ParentCopy
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TESTING §1.4 copy check: child-facing words never say wrong / incorrect / fail / test /
 * score / dyslexia / diagnosis. Also scans every string literal in the ui package, so a new
 * screen cannot slip one in. Only the parent footer may say "not a diagnosis".
 */
class ChildSafeCopyTest {
    private val banned = Regex("\\b(wrong|incorrect|fail(ed|ure)?|tests?|scores?|dyslexi\\w*|diagnos\\w*)\\b", RegexOption.IGNORE_CASE)
    private val allowed = listOf(ParentCopy.NOT_A_DIAGNOSIS, ParentCopy.NON_DIAGNOSTIC_BADGE, "Not a diagnosis", "not a diagnosis")

    private fun clean(text: String) = allowed.fold(text) { t, ok -> t.replace(ok, "") }

    @Test fun childCopyIsGentle() {
        ChildCopy.all.forEach { say ->
            assertTrue("banned word in: ${say.en}", !banned.containsMatchIn(say.en))
        }
    }

    @Test fun screeningPromptsAreGentle() {
        Lang.entries.flatMap { BundledScreeningContent().itemsFor(it) }.forEach { item ->
            assertTrue(item.prompt, !banned.containsMatchIn(item.prompt))
            item.options.forEach { assertTrue(it.label, !banned.containsMatchIn(it.label)) }
        }
    }

    @Test fun noBannedWordInAnyUiStringLiteral() {
        val root = listOf("src/main/java/com/aksharlens/ui", "app/src/main/java/com/aksharlens/ui").map(::File).first { it.isDirectory }
        val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
        val hits = root.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().withIndex().flatMap { (i, line) ->
                if (line.trimStart().startsWith("//") || line.trimStart().startsWith("*")) emptyList()
                else literal.findAll(line).map { it.groupValues[1] }
                    .filter { banned.containsMatchIn(clean(it)) }
                    .map { "${file.name}:${i + 1}: $it" }.toList()
            }
        }.toList()
        assertTrue("Child-unsafe words:\n" + hits.joinToString("\n"), hits.isEmpty())
    }
}
