package com.aksharlens.data.handwriting

import android.content.Context
import com.aksharlens.data.progress.WordCheck
import com.aksharlens.data.progress.WritingCheck
import java.io.File

/**
 * One word of the last page checked, for the parent report: what the child [meant] (as the
 * grown-up confirmed it), what they [written], which letters came out backwards, and whether the
 * reader was sure of its reading ("Please check" when not).
 */
data class PageWord(
    val meant: String,
    val written: String,
    val backwards: List<Int> = emptyList(),
    val sure: Boolean = true,
    /** The meant word was guessed by Ollie (free writing), not given by a grown-up. */
    val guessed: Boolean = false,
)

/** The last page a grown-up checked with "Show Ollie my writing". */
data class WritingPage(val atMs: Long, val words: List<PageWord>)

/** How one written letter looks in the report. */
enum class LetterMark { SAME, CHANGED, BACKWARDS }

/** A written letter with its mark; [missingBefore]: a letter of the meant word is missing just before it. */
data class MarkedLetter(val letter: Char, val mark: LetterMark, val missingBefore: Boolean = false)

/** The written word letter by letter, plus whether a letter is missing at the end, and the patterns found. */
data class MarkedWord(val letters: List<MarkedLetter>, val missingAtEnd: Boolean, val notes: List<String>)

object WritingMarks {
    /**
     * Marks where [written] differs from [meant]: changed, extra and swapped letters, letters
     * missing (shown as a gap), and letters written backwards. Pure Kotlin.
     */
    fun of(meant: String, written: String, backwards: List<Int>): MarkedWord {
        val a = WritingCheck.normalise(meant)
        val b = WritingCheck.normalise(written)
        val marks = ArrayList<MarkedLetter>()
        var missing = false
        if (a.isEmpty()) {
            b.forEachIndexed { i, c -> marks += MarkedLetter(c, if (i in backwards) LetterMark.BACKWARDS else LetterMark.SAME) }
        } else {
            for (op in WritingCheck.align(a, b)) {
                when (op) {
                    is WritingCheck.Op.Keep -> { marks += MarkedLetter(op.ch, LetterMark.SAME, missing); missing = false }
                    is WritingCheck.Op.Sub -> { marks += MarkedLetter(op.to, LetterMark.CHANGED, missing); missing = false }
                    is WritingCheck.Op.Ins -> { marks += MarkedLetter(op.ch, LetterMark.CHANGED, missing); missing = false }
                    is WritingCheck.Op.Swap -> {
                        marks += MarkedLetter(op.second, LetterMark.CHANGED, missing); marks += MarkedLetter(op.first, LetterMark.CHANGED)
                        missing = false
                    }
                    is WritingCheck.Op.Del -> missing = true
                }
            }
            for (i in backwards) if (i in marks.indices) marks[i] = marks[i].copy(mark = LetterMark.BACKWARDS)
        }
        val notes = ArrayList<String>()
        if (a.isNotEmpty() && b.isNotEmpty()) {
            val check = WritingCheck.check(meant, written)
            if (check.status == WordCheck.Status.DIFFERENT) notes += check.hits.map { it.pattern.parentLabel }.distinct()
        }
        backwards.mapNotNull { b.getOrNull(it) }.distinct().forEach { notes += "$it written backwards" }
        return MarkedWord(marks, missing, notes)
    }
}

/** Keeps the last checked page in private app storage, like the skill memory. Never sent anywhere. */
class WritingPageStore(private val file: File) {
    fun read(): WritingPage? = runCatching {
        if (!file.exists()) return null
        val lines = file.readLines()
        val at = lines.firstOrNull()?.toLongOrNull() ?: return null
        // A damaged line is skipped on its own; the rest of the page still shows (CT-23).
        WritingPage(at, lines.drop(1).filter { it.isNotBlank() }.mapNotNull { l ->
            val p = l.split('\t')
            if (p.size < 2) return@mapNotNull null
            PageWord(p[0], p[1], p.getOrElse(2) { "" }.split(',').mapNotNull { it.toIntOrNull() }, p.getOrElse(3) { "1" } == "1", p.getOrElse(4) { "0" } == "1")
        })
    }.getOrNull()

    fun write(page: WritingPage) {
        runCatching {
            val clean = { s: String -> s.replace('\t', ' ').replace('\n', ' ') }
            file.writeText(buildString {
                append(page.atMs).append('\n')
                for (w in page.words) {
                    append(clean(w.meant)).append('\t').append(clean(w.written)).append('\t').append(w.backwards.joinToString(","))
                        .append('\t').append(if (w.sure) "1" else "0").append('\t').append(if (w.guessed) "1" else "0").append('\n')
                }
            })
        }
    }

    fun delete() { file.delete() }

    companion object {
        fun get(context: Context) = WritingPageStore(File(context.filesDir, "writing_page.tsv"))
    }
}
