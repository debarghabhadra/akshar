package com.aksharlens.lens.gaze

import kotlin.random.Random

/**
 * One page of text as the eye tracker sees it. Each word sits at [Word.x] across the text (0 =
 * where calibration's left spot was, 1 = the right spot) and on a row at [Word.y] (0 = the top
 * calibration row, 1 = the bottom one). Pure Kotlin.
 */
data class ReadingPage(val words: List<Word>) {
    data class Word(val text: String, val line: Int, val x: Float, val y: Float)

    val lineCount: Int get() = (words.maxOfOrNull { it.line } ?: -1) + 1

    /** Smallest gap between neighbouring word centres on a line (text widths); 0.25 if unknown. */
    val minGap: Float
        get() = words.zipWithNext().filter { (a, b) -> a.line == b.line }.minOfOrNull { (a, b) -> kotlin.math.abs(b.x - a.x) } ?: 0.25f

    companion object {
        /**
         * Evenly spread words when the real positions are not measured (tests, or before layout):
         * each line's words spread by characters across [0, end], rows evenly from 0 to 1.
         */
        fun estimate(lines: List<String>, rows: Int = lines.size): ReadingPage {
            val longest = lines.maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
            val out = ArrayList<Word>()
            lines.forEachIndexed { li, line ->
                val y = if (rows <= 1) 0.5f else li / (rows - 1f)
                var at = 0
                line.split(' ').filter { it.isNotBlank() }.forEach { w ->
                    val start = line.indexOf(w, at)
                    at = start + w.length
                    out += Word(w, li, (start + w.length / 2f) / longest, y)
                }
            }
            return ReadingPage(out)
        }
    }
}

/**
 * A known reading path, for testing the eye tracker: the word the eyes should be on from
 * [Step.atMs]. The follow-the-dot test walks a dot along these steps; planted look-backs are
 * [Kind.BACK] (back along the line) and [Kind.UP] (to the line above).
 */
data class DotScript(val steps: List<Step>) {
    enum class Kind { START, FORWARD, SWEEP, BACK, UP, RESUME }

    data class Step(val atMs: Long, val word: Int, val kind: Kind, val wordsBack: Int = 0)

    val durationMs: Long get() = (steps.lastOrNull()?.atMs ?: 0L) + DWELL_MS

    /** The word the eyes should be on at [t] (ms from the start), or -1 before the start. */
    fun wordAt(t: Long): Int = steps.lastOrNull { it.atMs <= t }?.word ?: -1

    val lookBacks: List<Step> get() = steps.filter { it.kind == Kind.BACK || it.kind == Kind.UP }

    companion object {
        // Slow enough that a phone at 8-15 frames a second sees each word several times.
        const val DWELL_MS = 800L
        const val BACK_DWELL_MS = 700L

        /**
         * Reads [page] word by word. On each line after the first word, sometimes jumps back 1, 2
         * or 3 words (as the line allows), and on later lines sometimes up to the line above, then
         * returns to where it was and carries on. About [backs] look-backs per page.
         */
        fun make(page: ReadingPage, seed: Long, backs: Int = 4, dwellMs: Long = DWELL_MS): DotScript {
            val rnd = Random(seed)
            val steps = ArrayList<Step>()
            var t = 0L
            val n = page.words.size
            if (n == 0) return DotScript(emptyList())
            // Where look-backs go: words with enough words before them on the line (or a line above).
            val candidates = (0 until n).filter { i -> i > 0 && page.words[i - 1].line == page.words[i].line }.shuffled(rnd)
            val planted = candidates.take(backs).toSet()
            for (i in 0 until n) {
                val kind = when {
                    i == 0 -> Kind.START
                    page.words[i].line != page.words[i - 1].line -> Kind.SWEEP
                    else -> Kind.FORWARD
                }
                steps += Step(t, i, kind)
                t += dwellMs
                if (i in planted) {
                    val line = page.words[i].line
                    val first = page.words.indexOfFirst { it.line == line }
                    val before = i - first
                    val up = line > 0 && rnd.nextInt(4) == 0
                    if (up) {
                        val above = page.words.indices.filter { page.words[it].line == line - 1 }
                        val target = above[rnd.nextInt(above.size)]
                        steps += Step(t, target, Kind.UP, wordsBack = i - target)
                    } else {
                        val back = (1 + rnd.nextInt(3)).coerceAtMost(before)
                        steps += Step(t, i - back, Kind.BACK, wordsBack = back)
                    }
                    t += BACK_DWELL_MS
                    steps += Step(t, i, Kind.RESUME)
                    t += dwellMs
                }
            }
            return DotScript(steps)
        }
    }
}

/**
 * Everything one Silent Reading run saw, as plain text the developer can copy: the calibration,
 * each page's word positions, the true path (for the dot test) and every gaze sample. Numbers
 * only: no pictures, no names. Read back by [decode] for tests built from real phone runs.
 */
data class GazeTrace(
    val cal: GazeCalibration?,
    val pages: List<PageRun>,
    val note: String = "",
    /** The calibration looks (Ollie's spots), so the calibration can be refitted when replayed. */
    val looks: Map<GazeCalibration.Target, List<List<GazeSample>>> = emptyMap(),
) {
    /** One page: where its words were, the true path if known (dot test), and the samples. */
    data class PageRun(val page: ReadingPage, val script: DotScript?, val startMs: Long, val samples: List<GazeSample>)

    fun encode(): String = buildString {
        append("AKSHAR-GAZE 1\n")
        if (note.isNotBlank()) append("note ").append(note.replace('\n', ' ')).append('\n')
        cal?.let { c ->
            append("cal ${f(c.left)} ${f(c.right)} ${f(c.top)} ${f(c.bottom)} ${f(c.quality)} ${f(c.noise)} ${if (c.useHead) 1 else 0} ${if (c.useRefined) 1 else 0} ${if (c.vHead) 1 else 0}\n")
        }
        for ((t, reps) in looks) for ((k, rep) in reps.withIndex()) {
            append("look ${t.name} $k ")
            append(rep.joinToString(";") { s -> sampleText(s, 0L) })
            append('\n')
        }
        for (p in pages) {
            append("page ${p.startMs}\n")
            append("words ")
            append(p.page.words.joinToString(";") { w -> "${w.line},${f(w.x)},${f(w.y)},${w.text.replace(';', ',').replace(' ', '_')}" })
            append('\n')
            p.script?.let { s -> append("path ").append(s.steps.joinToString(";") { "${it.atMs},${it.word},${it.kind.ordinal},${it.wordsBack}" }).append('\n') }
            append("samples ")
            append(p.samples.joinToString(";") { s -> sampleText(s, p.startMs) })
            append('\n')
        }
    }

    companion object {
        private fun sampleText(s: GazeSample, start: Long): String {
            val flags = (if (s.faceFound) 1 else 0) + (if (s.eyesOpen) 2 else 0)
            return "${s.tMs - start},${i4(s.h)},${i4(s.v)},${i4(s.yaw)},${i4(s.pitch)},$flags,${i4(s.hr)}"
        }

        private fun parseSample(text: String, start: Long): GazeSample {
            val p = text.split(',')
            val flags = p[5].toInt()
            return GazeSample(start + p[0].toLong(), pi4(p[1]), flags and 1 != 0, flags and 2 != 0, pi4(p[2]), pi4(p[3]), pi4(p[4]), p.getOrNull(6)?.let(::pi4) ?: Float.NaN)
        }

        private fun f(v: Float) = if (v.isNaN()) "nan" else "%.4f".format(java.util.Locale.US, v)
        private fun i4(v: Float) = if (v.isNaN()) "n" else Math.round(v * 10000).toString()
        private fun pf(s: String) = if (s == "nan") Float.NaN else s.toFloat()
        private fun pi4(s: String) = if (s == "n") Float.NaN else s.toInt() / 10000f

        fun decode(text: String): GazeTrace {
            var cal: GazeCalibration? = null
            var note = ""
            val looks = LinkedHashMap<GazeCalibration.Target, MutableList<List<GazeSample>>>()
            val pages = ArrayList<PageRun>()
            var start = 0L
            var words: List<ReadingPage.Word> = emptyList()
            var script: DotScript? = null
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                val sp = line.indexOf(' ')
                if (sp < 0) continue
                val key = line.substring(0, sp)
                val rest = line.substring(sp + 1)
                when (key) {
                    "note" -> note = rest
                    "cal" -> rest.split(' ').let { p ->
                        cal = GazeCalibration(pf(p[0]), pf(p[1]), pf(p[2]), pf(p[3]), pf(p[4]), pf(p[5]), p.getOrNull(6) != "0", p.getOrNull(7) == "1", (p.getOrNull(8) ?: p.getOrNull(6)) != "0")
                    }
                    "page" -> { start = rest.toLong(); words = emptyList(); script = null }
                    "words" -> words = rest.split(';').filter { it.isNotBlank() }.map { w ->
                        val p = w.split(',', limit = 4)
                        ReadingPage.Word(p[3].replace('_', ' '), p[0].toInt(), p[1].toFloat(), p[2].toFloat())
                    }
                    "path" -> script = DotScript(rest.split(';').filter { it.isNotBlank() }.map { s ->
                        val p = s.split(',')
                        DotScript.Step(p[0].toLong(), p[1].toInt(), DotScript.Kind.entries[p[2].toInt()], p[3].toInt())
                    })
                    "look" -> {
                        val parts = rest.split(' ', limit = 3)
                        val t = GazeCalibration.Target.valueOf(parts[0])
                        val reps = looks.getOrPut(t) { ArrayList() }
                        reps += parts.getOrNull(2).orEmpty().split(';').filter { it.isNotBlank() }.map { parseSample(it, 0L) }
                    }
                    "samples" -> {
                        val ss = rest.split(';').filter { it.isNotBlank() }.map { parseSample(it, start) }
                        pages += PageRun(ReadingPage(words), script, start, ss)
                    }
                }
            }
            return GazeTrace(cal, pages, note, looks)
        }
    }
}
