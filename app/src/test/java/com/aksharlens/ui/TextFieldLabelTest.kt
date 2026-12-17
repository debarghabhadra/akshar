package com.aksharlens.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Material text fields animate a floating `label` between the theme's bodyLarge (em letter
 * spacing, from AksharType) and bodySmall (Material's sp default). Mixing em and sp crashes the
 * app on first draw ("Cannot perform operation for Em and Sp"), as the parent password screen did.
 * So no text field in the app may use `label =`; put the name in a Text above the field instead.
 */
class TextFieldLabelTest {
    @Test fun noTextFieldUsesAFloatingLabel() {
        val root = listOf("src/main/java/com/aksharlens", "app/src/main/java/com/aksharlens").map(::File).first { it.isDirectory }
        val hits = root.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            f.readLines().withIndex()
                .filter { (_, line) -> Regex("^\\s*label\\s*=\\s*\\{").containsMatchIn(line) }
                .map { (i, _) -> "${f.name}:${i + 1}" }
        }.toList()
        assertTrue("Floating text-field labels crash with AksharType's em spacing:\n" + hits.joinToString("\n"), hits.isEmpty())
    }
}
