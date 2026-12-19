package com.aksharlens.lens.gaze

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Reads one page's gaze by matching it to the text, which is known in advance (Silent Reading
 * rebuild, step 5). Replaces distance thresholds on the raw gaze ([GazeSweepAnalyzer]).
 *
 * Each gaze sample is explained as "the eyes are on word i" (or "somewhere else", for glances
 * off the text). Reading is mostly forward one word at a time, so a path through the words is
 * found that best fits both the samples and that habit (a hidden Markov model, Viterbi). A step
 * back to an earlier word that holds is a look-back; a step to the line above is a look-back up
 * a line.
 *
 * The phone's gaze is noisy and drifts as the head moves, so the map from gaze to the page is
 * refitted to the path itself a few times (gain, offset and a slow drift over the page). That
 * re-anchors at every line start and end without asking the child to look at Ollie again.
 *
 * Pure Kotlin; runs once per page, when the child moves on.
 */
class TextPathReader(private val config: Config = Config()) {

    data class Config(
        /** Mean time the eyes rest on a word (ms); sets how sticky each word is. */
        val dwellMs: Float = 320f,
        /** Of the moves away from a word: share that go to the next word (or the next line's start). */
        val pNext: Float = 0.78f,
        val pSkip: Float = 0.06f,
        /** Share of moves that go back 1, 2, or 3+ words on the line. */
        val pBack1: Float = 0.06f,
        val pBack2: Float = 0.03f,
        val pBack3: Float = 0.015f,
        /** Share of moves up to a word of the line above. */
        val pUp: Float = 0.02f,
        /** Share of moves off the text (a glance away). */
        val pOff: Float = 0.015f,
        /** A look-back must hold this long to count (ms). */
        val minHoldMs: Long = 120,
        /** Long pause: one word held this long (ms). */
        val pauseMs: Long = 1_500,
        /** Rounds of refitting the gaze-to-page map. */
        val rounds: Int = 4,
        /** Noise floors (text widths, row spans): never trust the gaze more than this. */
        val minSigmaX: Float = 0.02f,
        val minSigmaY: Float = 0.06f,
        /** Results count as reliable when the fitted noise is below this share of the word gap. */
        val reliableNoise: Float = 0.6f,
        /** Samples just after a blink, skipped while the eyes settle (ms). */
        val blinkSettleMs: Long = 100,
        /** A gap without a usable face this long counts as looking away (a blink is far shorter). */
        val lookAwayMs: Long = 1_200,
    )

    /** One look-back: at [tMs] the eyes went from word [from] to the earlier word [to]. */
    data class LookBack(val tMs: Long, val from: Int, val to: Int, val upLine: Boolean) {
        val wordsBack: Int get() = from - to
    }

    data class Result(
        /** The word each used sample was put on (-1 = off the text), with the sample times. */
        val times: List<Long>,
        val path: List<Int>,
        val lookBacks: List<LookBack>,
        /** Lines the eyes reached (1 = only the first). */
        val linesReached: Int,
        val pauses: List<Int>,
        /** Fitted noise across the line (text widths) after refitting. */
        val sigmaX: Float,
        val sigmaY: Float,
        /** Share of samples with a usable face and open eyes. */
        val tracked: Float,
        /** True when the noise was small enough, next to the word gap, to trust the look-backs. */
        val reliable: Boolean,
        val durationMs: Long,
        /** Times the face or eyes were out of sight for [Config.lookAwayMs] or longer. */
        val lookAways: Int = 0,
    ) {
        fun wordAt(t: Long): Int {
            if (times.isEmpty()) return -1
            var lo = 0
            var hi = times.size - 1
            if (t < times[0]) return -1
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (times[mid] <= t) lo = mid else hi = mid - 1
            }
            return path[lo]
        }
    }

    /** Reads [samples] (one page) against [page], using [cal] for the first map. */
    fun read(samples: List<GazeSample>, cal: GazeCalibration, page: ReadingPage): Result {
        val n = page.words.size
        var blinkUntil = -1L
        val ts = ArrayList<Long>()
        val gx = ArrayList<Float>()
        val gy = ArrayList<Float>()
        var usable = 0
        for (s in samples) {
            if (s.faceFound && !s.eyesOpen) blinkUntil = s.tMs + config.blinkSettleMs
            if (!s.usable) continue
            usable++
            if (s.tMs < blinkUntil) continue
            val mx = cal.mapX(s)
            if (mx.isNaN()) continue
            ts += s.tMs
            gx += mx
            gy += if (cal.hasLines) cal.mapY(s) else Float.NaN
        }
        val duration = if (samples.size < 2) 0L else samples.last().tMs - samples.first().tMs
        val tracked = if (samples.isEmpty()) 0f else usable.toFloat() / samples.size
        val lookAways = lookAways(samples)
        if (n == 0 || ts.size < 3) {
            return Result(ts, List(ts.size) { -1 }, emptyList(), if (ts.isEmpty()) 0 else 1, emptyList(), 1f, 1f, tracked, false, duration, lookAways)
        }
        val useY = gy.any { !it.isNaN() } && page.lineCount > 1

        // Map: page x = ax * gaze x + bx + cx * (t - t0) / 10 s; the same for y.
        var ax = 1f; var bx = 0f; var cx = 0f
        var ay = 1f; var by = 0f; var cy = 0f
        var sx = maxOf(cal.noise.takeIf { it > 0f } ?: 0.06f, 0.05f) * 1.5f
        var sy = 0.2f
        val t0 = ts.first()
        fun tt(i: Int) = (ts[i] - t0) / 10_000f
        var path = IntArray(ts.size)
        repeat(config.rounds) { round ->
            val px = FloatArray(ts.size) { ax * gx[it] + bx + cx * tt(it) }
            val py = FloatArray(ts.size) { if (useY) ay * gy[it] + by + cy * tt(it) else Float.NaN }
            path = viterbi(page, ts, px, py, sx, sy, useY)
            // Refit the map to the words the path chose (robust: far-off samples are ignored).
            val fit = refit(page, path, gx, ts, t0, ax, bx, cx, sx) { page.words[it].x }
            ax = fit[0]; bx = fit[1]; cx = fit[2]
            sx = (fit[3] * if (round < config.rounds - 1) 1.3f else 1f).coerceAtLeast(config.minSigmaX)
            if (useY) {
                val fy = refit(page, path, gy, ts, t0, ay, by, cy, sy) { page.words[it].y }
                ay = fy[0]; by = fy[1]; cy = fy[2]
                sy = fy[3].coerceAtLeast(config.minSigmaY)
            }
        }
        val px = FloatArray(ts.size) { ax * gx[it] + bx + cx * tt(it) }
        val py = FloatArray(ts.size) { if (useY) ay * gy[it] + by + cy * tt(it) else Float.NaN }
        path = viterbi(page, ts, px, py, sx, sy, useY)

        val looks = lookBacks(page, ts, path)
        val pauses = pauses(ts, path)
        val lines = path.filter { it >= 0 }.maxOfOrNull { page.words[it].line + 1 } ?: 1
        // The fitted noise alone flatters a noisy run (the path bends to fit it), so the
        // calibration's own steadiness must also be small next to the word gap.
        val calNoise = if (cal.noise > 0f) cal.noise else 0f
        val reliable = tracked >= 0.6f && sx <= config.reliableNoise * page.minGap && calNoise <= config.reliableNoise * page.minGap
        return Result(ts, path.toList(), looks, lines, pauses, sx, if (useY) sy else Float.NaN, tracked, reliable, duration, lookAways)
    }

    private fun lookBacks(page: ReadingPage, ts: List<Long>, path: IntArray): List<LookBack> {
        // Runs of the same word; off-text runs are skipped (the word before them is kept).
        data class Run(val word: Int, val start: Long, val end: Long)
        val runs = ArrayList<Run>()
        var i = 0
        while (i < path.size) {
            var j = i
            while (j + 1 < path.size && path[j + 1] == path[i]) j++
            if (path[i] >= 0) runs += Run(path[i], ts[i], if (j + 1 < ts.size) ts[j + 1] else ts[j] + 50)
            i = j + 1
        }
        val out = ArrayList<LookBack>()
        var furthest = -1
        var prev = -1
        for (r in runs) {
            if (prev >= 0 && r.word < prev && r.end - r.start >= config.minHoldMs) {
                // Only a jump back from the furthest point read so far, not a return to it.
                if (r.word < furthest) out += LookBack(r.start, prev, r.word, page.words[r.word].line < page.words[prev].line)
            }
            if (r.end - r.start >= config.minHoldMs || prev < 0) {
                prev = r.word
                if (r.word > furthest) furthest = r.word
            }
        }
        return out
    }

    private fun pauses(ts: List<Long>, path: IntArray): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        while (i < path.size) {
            var j = i
            while (j + 1 < path.size && path[j + 1] == path[i]) j++
            if (path[i] >= 0 && ts[j] - ts[i] >= config.pauseMs) out += path[i]
            i = j + 1
        }
        return out
    }

    /** Most likely word for each sample (Viterbi). State n is "off the text". */
    private fun viterbi(page: ReadingPage, ts: List<Long>, px: FloatArray, py: FloatArray, sx: Float, sy: Float, useY: Boolean): IntArray {
        val n = page.words.size
        val m = n + 1
        val off = n
        val logOffEmit = ln(0.05f) // flat: anywhere around the card
        fun emit(s: Int, k: Int): Float {
            if (s == off) return logOffEmit
            val w = page.words[s]
            val dx = (px[k] - w.x) / sx
            var e = -0.5f * dx * dx - ln(sx)
            if (useY && !py[k].isNaN()) {
                val dy = (py[k] - w.y) / sy
                e += -0.5f * dy * dy - ln(sy)
            }
            // Heavy tails: a single wild sample can't drag the path far.
            return maxOf(e, logOffEmit - 3f)
        }
        val leave = FloatArray(m * m) { Float.NEGATIVE_INFINITY }
        for (a in 0 until n) {
            val la = page.words[a].line
            val probs = FloatArray(m)
            if (a + 1 < n) probs[a + 1] += config.pNext
            if (a + 2 < n) probs[a + 2] += config.pSkip
            val lineWords = (0 until n).filter { page.words[it].line == la }
            for (b in lineWords) if (b < a) {
                probs[b] += when (a - b) { 1 -> config.pBack1; 2 -> config.pBack2; else -> config.pBack3 / maxOf(1, a - lineWords.first() - 2) }
            }
            val above = (0 until n).filter { page.words[it].line == la - 1 }
            for (b in above) probs[b] += config.pUp / above.size
            probs[off] += config.pOff
            val sum = probs.sum()
            for (b in 0 until m) if (probs[b] > 0f) leave[a * m + b] = ln(probs[b] / sum)
        }
        // Off the text: come back to any word, a little more likely near where the eyes were.
        for (b in 0 until n) leave[off * m + b] = ln(1f / n)

        val k = px.size
        val score = FloatArray(m) { s -> (if (s == 0) ln(0.6f) else if (s == off) ln(0.1f) else ln(0.3f / maxOf(1, n - 1))) + emit(s, 0) }
        val back = Array(k) { IntArray(m) }
        val next = FloatArray(m)
        for (i in 1 until k) {
            val dt = (ts[i] - ts[i - 1]).coerceIn(10L, 500L).toFloat()
            val stay = exp(-dt / config.dwellMs)
            val lStay = ln(stay)
            val lMove = ln(1f - stay)
            for (b in 0 until m) {
                var best = score[b] + (if (b == off) ln(0.9f) else lStay)
                var arg = b
                for (a in 0 until m) {
                    if (a == b) continue
                    val tr = leave[a * m + b]
                    if (tr == Float.NEGATIVE_INFINITY) continue
                    val v = score[a] + (if (a == off) ln(0.1f) else lMove) + tr
                    if (v > best) { best = v; arg = a }
                }
                next[b] = best + emit(b, i)
                back[i][b] = arg
            }
            System.arraycopy(next, 0, score, 0, m)
        }
        val path = IntArray(k)
        var s = (0 until m).maxBy { score[it] }
        for (i in k - 1 downTo 0) {
            path[i] = if (s == off) -1 else s
            s = back[i][s]
        }
        return path
    }

    /**
     * Least squares of page position ~ a * gaze + b + c * time over samples on a word, ignoring
     * samples more than 2.5 noise widths away under the current map. Returns a, b, c, residual RMS.
     * Gain is held between 0.4 and 2.5 and drift to under half the card per 10 s.
     */
    private fun refit(
        page: ReadingPage, path: IntArray, g: List<Float>, ts: List<Long>, t0: Long,
        a0: Float, b0: Float, c0: Float, sigma: Float, target: (Int) -> Float,
    ): FloatArray {
        val rows = ArrayList<FloatArray>() // g, t, target
        for (i in path.indices) {
            val w = path[i]
            if (w < 0 || g[i].isNaN()) continue
            val t = (ts[i] - t0) / 10_000f
            val pred = a0 * g[i] + b0 + c0 * t
            if (abs(pred - target(w)) > 2.5f * sigma) continue
            rows += floatArrayOf(g[i], t, target(w))
        }
        if (rows.size < 6) return floatArrayOf(a0, b0, c0, sigma)
        // Solve the 3x3 normal equations; fall back to gain + offset if time adds nothing.
        val distinct = rows.map { it[2] }.distinct().size
        val sol = if (distinct >= 2) solve(rows, withTime = true) ?: solve(rows, withTime = false) else null
        var (a, b, c) = sol ?: floatArrayOf(a0, b0 + rows.map { it[2] - (a0 * it[0] + c0 * it[1]) }.average().toFloat(), c0)
        if (a !in 0.4f..2.5f || abs(c) > 0.5f) { a = a0; c = c0; b = b0 + rows.map { it[2] - (a0 * it[0] + b0 + c0 * it[1]) }.average().toFloat() }
        val rms = sqrt(rows.map { val r = it[2] - (a * it[0] + b + c * it[1]); r * r }.average()).toFloat()
        return floatArrayOf(a, b, c, rms)
    }

    private fun solve(rows: List<FloatArray>, withTime: Boolean): FloatArray? {
        val dim = if (withTime) 3 else 2
        val mtx = Array(dim) { DoubleArray(dim + 1) }
        for (r in rows) {
            val v = if (withTime) doubleArrayOf(r[0].toDouble(), 1.0, r[1].toDouble()) else doubleArrayOf(r[0].toDouble(), 1.0)
            for (i in 0 until dim) {
                for (j in 0 until dim) mtx[i][j] += v[i] * v[j]
                mtx[i][dim] += v[i] * r[2]
            }
        }
        for (col in 0 until dim) {
            val piv = (col until dim).maxBy { abs(mtx[it][col]) }
            if (abs(mtx[piv][col]) < 1e-9) return null
            val tmp = mtx[col]; mtx[col] = mtx[piv]; mtx[piv] = tmp
            for (r in 0 until dim) if (r != col) {
                val f = mtx[r][col] / mtx[col][col]
                for (c in col..dim) mtx[r][c] -= f * mtx[col][c]
            }
        }
        val x = DoubleArray(dim) { mtx[it][dim] / mtx[it][it] }
        return if (withTime) floatArrayOf(x[0].toFloat(), x[1].toFloat(), x[2].toFloat()) else floatArrayOf(x[0].toFloat(), x[1].toFloat(), 0f)
    }

    /** Runs of samples without a usable face or open eyes that last [Config.lookAwayMs] or more. */
    fun lookAways(samples: List<GazeSample>): Int {
        var count = 0
        var awayFrom = -1L
        for (s in samples) {
            if (!s.usable) {
                if (awayFrom < 0) awayFrom = s.tMs
            } else {
                if (awayFrom >= 0 && s.tMs - awayFrom >= config.lookAwayMs) count++
                awayFrom = -1
            }
        }
        if (awayFrom >= 0 && samples.isNotEmpty() && samples.last().tMs - awayFrom >= config.lookAwayMs) count++
        return count
    }

    /**
     * The parent summary for one page, at line level. Phone traces (2026-12-20) showed the front
     * camera sees the eyes move only about a whole line width clearly, five times more than a word,
     * so look-backs and pause words are not claimed: reading time, words and looking away are.
     */
    fun rhythm(r: Result, page: ReadingPage): ReadingRhythm = ReadingRhythm(
        // The matched line was less right than simply assuming steady reading on the phone
        // traces, so a page the child finished counts all its lines.
        linesFollowed = page.lineCount,
        reReads = 0,
        longPauses = 0,
        durationMs = r.durationMs,
        trackedFraction = r.tracked,
        lookAways = r.lookAways,
        wordsRead = page.words.size,
        lineLevel = true,
    )
}

/**
 * Scores a reading result against a known path (the follow-the-dot test, or a simulated reader).
 * [lagMs]: the eyes follow the dot after a reaction time, so truth is shifted by this much.
 */
object ReadingScore {
    data class Score(
        val truthBacks: Int,
        val caught: Int,
        val caughtBySize: Map<String, Pair<Int, Int>>,
        val falseBacks: Int,
        val lineAccuracy: Float,
        val wordAccuracy: Float,
    ) {
        val recall: Float get() = if (truthBacks == 0) 1f else caught.toFloat() / truthBacks
        fun line(): String = "look-backs caught $caught/$truthBacks (" +
            caughtBySize.entries.joinToString(", ") { (k, v) -> "$k ${v.first}/${v.second}" } +
            "), false $falseBacks, line ${pct(lineAccuracy)}, word ${pct(wordAccuracy)}"
        private fun pct(v: Float) = "${Math.round(v * 100)}%"
    }

    fun sizeLabel(s: DotScript.Step): String = if (s.kind == DotScript.Kind.UP) "up" else if (s.wordsBack >= 3) "3+" else "${s.wordsBack}"

    fun score(r: TextPathReader.Result, script: DotScript, page: ReadingPage, startMs: Long, lagMs: Long = 250, windowMs: Long = 900): Score {
        val truth = script.lookBacks
        val used = HashSet<Int>()
        val bySize = LinkedHashMap<String, Pair<Int, Int>>()
        listOf("1", "2", "3+", "up").forEach { bySize[it] = 0 to 0 }
        var caught = 0
        for (tb in truth) {
            val at = startMs + tb.atMs
            val hit = r.lookBacks.withIndex().firstOrNull { (i, lb) -> i !in used && lb.tMs >= at && lb.tMs <= at + windowMs + lagMs }
            val key = sizeLabel(tb)
            val (c, t) = bySize.getValue(key)
            if (hit != null) { used += hit.index; caught++ }
            bySize[key] = (c + if (hit != null) 1 else 0) to (t + 1)
        }
        val falseBacks = r.lookBacks.size - used.size
        // Line and word agreement over time, skipping the moments just after each dot move.
        var lineOk = 0; var wordOk = 0; var total = 0
        for (i in r.times.indices) {
            val t = r.times[i] - startMs - lagMs
            if (t < 0 || t > script.durationMs) continue
            val step = script.steps.lastOrNull { it.atMs <= t } ?: continue
            if (t - step.atMs < 150) continue
            total++
            val w = r.path[i]
            if (w >= 0 && page.words[w].line == page.words[step.word].line) lineOk++
            if (w == step.word) wordOk++
        }
        return Score(
            truth.size, caught, bySize.filterValues { it.second > 0 }, falseBacks,
            if (total == 0) 0f else lineOk.toFloat() / total, if (total == 0) 0f else wordOk.toFloat() / total,
        )
    }
}
