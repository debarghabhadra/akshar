package com.aksharlens.ui.copy

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android's regex engine (ICU) refuses a literal "}" that is not escaped, though desktop Java
 * accepts it, so tests pass and the phone crashes (Hindi app language, 2026-12-20). Every
 * escaped "\{" in a Regex literal must be closed with an escaped "\}".
 */
class AndroidRegexTest {
    @Test fun escapedBracesAreClosedEscaped() {
        val root = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
        val literal = Regex("""Regex\("((?:[^"\\]|\\.)*)"""")
        val bad = root.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            literal.findAll(f.readText()).map { it.groupValues[1] }
                .filter { rx -> Regex("""\\\\\{[^"]*?[^\\]\}""").containsMatchIn(rx.replace(Regex("""\[[^\]]*\]"""), "")) }
                .map { "${f.name}: $it" }
        }.toList()
        assertTrue("unescaped } in: $bad", bad.isEmpty())
    }
}
