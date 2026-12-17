package com.aksharlens.ui.guide

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only the Today with Ollie guide speaks; every other first-time guide and show-around is silent. */
class SilentGuideTest {
    private fun code(): String {
        val file = listOf("src/main/java/com/aksharlens/ui/guide/FeatureGuide.kt", "app/src/main/java/com/aksharlens/ui/guide/FeatureGuide.kt")
            .map(::File).first { it.isFile }
        return file.readLines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }.joinToString("\n")
    }

    @Test fun onlyTheTodayGuideSpeaks() {
        val code = code()
        assertEquals("FeatureGuide.kt must speak in exactly one place", 1, Regex("speaker\\s*\\.\\s*speak(Parts)?\\s*\\(").findAll(code).count())
        assertTrue("the guide's speech must be limited to GuideFeature.TODAY", code.contains("feature != GuideFeature.TODAY) return@LaunchedEffect"))
    }
}
