package com.aksharlens.ui.guide

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Test

/** The first-time guides and show-arounds are silent: the overlay shows the steps but never speaks. */
class SilentGuideTest {
    @Test fun theGuideOverlayNeverSpeaks() {
        val file = listOf("src/main/java/com/aksharlens/ui/guide/FeatureGuide.kt", "app/src/main/java/com/aksharlens/ui/guide/FeatureGuide.kt")
            .map(::File).first { it.isFile }
        val code = file.readLines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }.joinToString("\n")
        assertFalse("FeatureGuide.kt must not call speaker.speak", Regex("speaker\\s*\\.\\s*speak(Parts)?\\s*\\(").containsMatchIn(code))
    }
}
