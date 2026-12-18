package com.aksharlens.ui.guide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Child guides speak (in the recorded voice); the grown-up guides stay silent. */
class SilentGuideTest {
    private fun code(): String {
        val file = listOf("src/main/java/com/aksharlens/ui/guide/FeatureGuide.kt", "app/src/main/java/com/aksharlens/ui/guide/FeatureGuide.kt")
            .map(::File).first { it.isFile }
        return file.readLines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }.joinToString("\n")
    }

    @Test fun onlyChildGuidesSpeak() {
        val code = code()
        assertEquals("FeatureGuide.kt must speak in exactly one place", 1, Regex("speaker\\s*\\.\\s*speak(Parts)?\\s*\\(").findAll(code).count())
        assertTrue("the guide's speech must skip the grown-up guides", code.contains("feature.forGrownUps) return@LaunchedEffect"))
    }
}
