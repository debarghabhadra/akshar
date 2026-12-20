package com.aksharlens.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The in-app Licences text must be the same as the repo's THIRD_PARTY_NOTICES.md. */
class LicencesAssetTest {
    private fun root(): File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "THIRD_PARTY_NOTICES.md").exists() }

    @Test fun bundledNoticesMatchTheRepo() {
        val repo = File(root(), "THIRD_PARTY_NOTICES.md").readText()
        val asset = File(root(), "app/src/main/assets/$LICENCES_ASSET").readText()
        assertEquals("copy THIRD_PARTY_NOTICES.md to app/src/main/assets/$LICENCES_ASSET", repo, asset)
    }

    @Test fun requiredNoticesArePresent() {
        val t = File(root(), "THIRD_PARTY_NOTICES.md").readText()
        listOf("IIT Madras. ALL RIGHTS RESERVED", "SIL OPEN FONT LICENSE Version 1.1", "GNU GENERAL PUBLIC LICENSE",
            "github.com/espeak-ng/espeak-ng", "Abbie Gonzalez", "Girish Dalvi", "SIL International", "Copyright (c) Microsoft Corporation")
            .forEach { assertTrue("missing: $it", it in t) }
    }
}
