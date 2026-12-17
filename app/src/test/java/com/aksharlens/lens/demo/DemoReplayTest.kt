package com.aksharlens.lens.demo

import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.fakes.DemoPage
import com.aksharlens.lens.dwell.StableDwellDetector
import com.aksharlens.lens.pipeline.LensPipeline
import com.aksharlens.lens.tracking.AboveFingerWordLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoReplayTest {
    @Test
    fun pageJsonRoundTrip() {
        val page = DemoPage.page
        val back = DemoJson.pageFromJson(DemoJson.pageToJson(page), pageId = page.pageId)
        assertEquals(page.copy(recognizedAtMs = 0), back)
    }

    @Test
    fun pathJsonRoundTrip() {
        val path = DemoPage.fingerPath
        val back = DemoJson.pathFromJson(DemoJson.pathToJson(path))
        assertEquals(path.size, back.size)
        assertNull(back.first().second)
        val (t, tip) = path[5]
        assertEquals(t, back[5].first)
        assertEquals(tip!!.position, back[5].second!!.position)
    }

    @Test
    fun quotesAndUnicodeSurvive() {
        val json = """{"imageWidth":10,"imageHeight":20,"lines":[{"index":0,"text":"a \"b\" \\ क्ष।","box":[0,0,1,1],"words":[]}]}"""
        assertEquals("a \"b\" \\ क्ष।", DemoJson.pageFromJson(json).lines[0].text)
    }

    @Test
    fun replayOfTheBuiltInPathDecodesKitaabThenBook() {
        val pipeline = LensPipeline(AboveFingerWordLocator(), StableDwellDetector())
        val driver = ReplayDriver(DemoPage.page, DemoPage.fingerPath, pipeline)
        val completed = mutableListOf<String>()
        driver.path.forEachIndexed { i, (t, _) ->
            val e = driver.step(i, t)
            if (e is DwellEvent.Completed) completed += e.word.text
            assertEquals(LensStatus.DEMO_REPLAY, driver.state.status)
        }
        assertEquals(listOf("किताब", "पढ़", "book."), completed)
        assertTrue(driver.state.pageLocked)
    }

    @Test
    fun recordingWithoutPhotoDropsTheOldPhoto() {
        val dir = java.nio.file.Files.createTempDirectory("demo").toFile()
        try {
            val oldPhoto = java.io.File(dir, DemoFiles.PHOTO).apply { writeText("old page") }
            DemoFiles.saveTo(dir, null, DemoPage.page, DemoPage.fingerPath)
            assertTrue(!oldPhoto.exists())
            assertEquals(DemoPage.page.copy(recognizedAtMs = 0), DemoJson.pageFromJson(java.io.File(dir, DemoFiles.PAGE).readText(), pageId = DemoPage.page.pageId))
            assertEquals(DemoPage.fingerPath.size, DemoJson.pathFromJson(java.io.File(dir, DemoFiles.PATH).readText()).size)
        } finally {
            dir.deleteRecursively()
        }
    }
}
