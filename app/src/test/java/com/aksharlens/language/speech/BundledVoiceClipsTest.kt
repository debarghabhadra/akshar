package com.aksharlens.language.speech

import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.progress.GradeWords
import com.aksharlens.data.screening.BundledScreeningContent
import com.aksharlens.ui.guide.GuideFeature
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recorded clips shipped in assets/voice cover the fixed lines the child hears, and every file exists. */
class BundledVoiceClipsTest {
    private val assets: File = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val alphabet = AlphabetAudio.parse(File(assets, AlphabetAudio.MANIFEST).readText())
    // The same layering as the app: recorded lines, then the alphabet bundle on top.
    private val clips = VoiceClips(VoiceClips.parseEntries(File(assets, RecordedVoiceSpeaker.MANIFEST).readText()) + alphabet.entries)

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
        val lines = ('a'..'z').flatMap { listOf(it.toString() to Lang.ENGLISH, it.uppercase() to Lang.ENGLISH) }
        assertTrue(missing(lines).toString(), missing(lines).isEmpty())
    }

    @Test fun everyAlphabetClipFileExists() {
        assertTrue("alphabet bundle is empty", alphabet.entries.size > 1000)
        val absent = alphabet.entries.map { it.asset }.distinct().filter { File(assets, it).let { f -> !f.isFile || f.length() < 1000 } }
        assertTrue("missing alphabet files: $absent", absent.isEmpty())
    }

    @Test fun clipsMarkedForRedoStayOnTheBuiltInVoice() {
        assertEquals(setOf("र्मि", "र्मा", "ष्ट्"), alphabet.skipped.map { java.text.Normalizer.normalize(it, java.text.Normalizer.Form.NFC) }.toSet())
    }

    private val signs = listOf("ा", "ि", "ी", "ु", "ू", "ृ", "े", "ै", "ो", "ौ", "ं", "ँ", "ः", "्", "ॉ")

    @Test fun everyLetterAndSyllableInTheAppHasASound() {
        val cur = com.aksharlens.data.progress.Curriculum
        val lines = mutableListOf<Pair<String, Lang>>()
        lines += cur.letters(Lang.ENGLISH).map { it to Lang.ENGLISH } + cur.letters(Lang.HINDI).map { it to Lang.HINDI }
        lines += cur.hindiConsonants.flatMap { c -> signs.map { c + it to Lang.HINDI } }
        lines += signs.map { it to Lang.HINDI } // a lone matra tapped in a word's coloured parts
        lines += com.aksharlens.data.progress.Lookalikes.map.keys.map { it to if (it.any { c -> c in '\u0900'..'\u097F' }) Lang.HINDI else Lang.ENGLISH }
        val trace = com.aksharlens.ui.practise.trace.TraceLetterData.parse(File(assets, "trace/letters.json").readText())
        lines += (trace.hindi + trace.matras).map { it.sound to Lang.HINDI } + trace.capitals.map { it.sound to Lang.ENGLISH }
        val gaps = lines.distinct().filter { (t, l) -> clips.find(t, l) == null && "$t" !in setOf("र्मि", "र्मा", "ष्ट्") }
        assertTrue("no sound for: $gaps", gaps.isEmpty())
    }

    @Test fun teachOllieExampleSentencesAreRecorded() {
        val lines = com.aksharlens.ui.teach.TeachWords.EXAMPLES.values
            .map { it to if (com.aksharlens.ui.teach.TeachWords.isHindi(it)) Lang.HINDI else Lang.ENGLISH }
        assertTrue(missing(lines).toString(), missing(lines).isEmpty())
    }
}
