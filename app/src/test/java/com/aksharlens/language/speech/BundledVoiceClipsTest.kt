package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.progress.GradeWords
import com.aksharlens.data.screening.BundledScreeningContent
import com.aksharlens.ui.guide.GuideFeature
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recorded clips shipped in assets/voice cover the fixed lines the child hears, and every file exists. */
class BundledVoiceClipsTest {
    private val assets: File = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val clips = VoiceClips.parse(File(assets, RecordedVoiceSpeaker.MANIFEST).readText())

    private fun missing(lines: List<Pair<String, Lang>>) = lines.filter { (t, l) -> clips.find(t, l) == null }

    @Test fun everyListedClipFileExists() {
        val rows = File(assets, RecordedVoiceSpeaker.MANIFEST).readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue("clip list is empty", rows.size > 100)
        val absent = rows.map { it.split('\t')[2] }.filter { File(assets, it).let { f -> !f.isFile || f.length() < 1000 } }
        assertTrue("missing clip files: $absent", absent.isEmpty())
    }

    @Test fun childGuidesAreRecordedInBothLanguages() {
        val lines = GuideFeature.entries.filterNot { it.forGrownUps }.flatMap { it.steps }
            .flatMap { s -> listOfNotNull(s.say.en to Lang.ENGLISH, s.say.hi?.let { it to Lang.HINDI }) }
        assertTrue(missing(lines).toString(), missing(lines).isEmpty())
    }

    @Test fun quickCheckWordsAreRecorded() {
        val content = BundledScreeningContent()
        val lines = Lang.entries.flatMap { lang ->
            content.itemsFor(lang).flatMap { item -> listOf(item.spokenPrompt) + item.options.map { it.label } }
                .filter { it.length >= 2 }.map { it to lang }
        }
        assertTrue(missing(lines).toString(), missing(lines).isEmpty())
    }

    @Test fun gradeWordsAreRecorded() {
        val lines = Lang.entries.flatMap { lang -> GradeWords.words(lang).map { it to lang } }
        assertTrue(missing(lines).toString(), missing(lines).isEmpty())
    }

    @Test fun englishLettersAreRecorded() {
        val lines = ('a'..'z').map { it.toString() to Lang.ENGLISH }
        assertTrue(missing(lines).toString(), missing(lines).isEmpty())
    }

    @Test fun teachOllieExampleSentencesAreRecorded() {
        val lines = com.aksharlens.ui.teach.TeachWords.EXAMPLES.values
            .map { it to if (com.aksharlens.ui.teach.TeachWords.isHindi(it)) Lang.HINDI else Lang.ENGLISH }
        assertTrue(missing(lines).toString(), missing(lines).isEmpty())
    }
}
