package com.aksharlens.lens.gaze

/**
 * Maps gaze to the text: x = where along the line (0 = line start, 1 = line end), y = which
 * line (0 = top line, 1 = bottom line). Works whichever way the front camera mirrors, because
 * the ends are measured, not assumed. Uses the head-corrected gaze ([GazeSample.hc], [vc]).
 *
 * [top] and [bottom] are NaN after the old two-look calibration: then there is no line estimate.
 * [quality] is 0..1 (how well the looks fitted a straight map); 1 for the two-look form.
 */
class GazeCalibration(
    val left: Float,
    val right: Float,
    val top: Float = Float.NaN,
    val bottom: Float = Float.NaN,
    val quality: Float = 1f,
    /**
     * How shaky this child's gaze was while looking at one spot, in text widths (0 = unknown).
     * Used to set how far back the eyes must jump before it counts as a look-back.
     */
    val noise: Float = 0f,
    /**
     * True: the head turn is added to the eyes ([GazeSample.hc]). False: the eyes alone ([h]),
     * used when the head-turn estimate made the looks less clear (a noisy nose estimate on a
     * small face can cancel the eyes' own movement).
     */
    val useHead: Boolean = true,
    /** True: the refined full-resolution iris ([GazeSample.hr]) is used; frames without it are skipped. */
    val useRefined: Boolean = false,
    /** True: the head tilt is added to the vertical gaze ([GazeSample.vc]); false: the eyes alone ([v]). */
    val vHead: Boolean = useHead,
) {
    fun map(h: Float): Float = (h - left) / (right - left)
    fun mapX(s: GazeSample): Float = map(
        when {
            useRefined -> if (useHead) s.hrc else s.hr
            useHead -> s.hc
            else -> s.h
        },
    )
    val hasLines: Boolean get() = !top.isNaN() && !bottom.isNaN()
    fun mapY(s: GazeSample): Float = if (hasLines) ((if (vHead) s.vc else s.v) - top) / (bottom - top) else Float.NaN

    /** The five places Ollie sits during calibration, on the passage card (x, y in 0..1). */
    enum class Target(val x: Float, val y: Float) {
        LEFT(0f, 0.5f), CENTRE(0.5f, 0.5f), RIGHT(1f, 0.5f), TOP(0.5f, 0f), BOTTOM(0.5f, 1f),
    }

    /** Outcome of a five-point calibration: [cal] is null if it can't be used at all. */
    data class Fit(val cal: GazeCalibration?, val good: Boolean)

    companion object {
        const val MIN_SPAN = 0.03f
        /** Smallest top-to-bottom change of the vertical gaze that still maps the lines (phone traces: about 0.011). */
        const val MIN_V_SPAN = 0.006f
        const val MIN_SAMPLES = 5
        /** Five looks: the smallest left-to-right span of the eyes that still maps the text. */
        const val MIN_SPAN_FIVE = 0.012f
        /** Fewest usable readings for one look of the five (a slow phone gives ~8 a second). */
        const val MIN_LOOK_SAMPLES = 3
        /** Below this fit quality the child is gently asked to look once more. */
        const val GOOD_QUALITY = 0.6f

        /** Two looks (left end, right end). Median of each; null if eyes unseen or barely moved. */
        fun from(lookLeft: List<GazeSample>, lookRight: List<GazeSample>): GazeCalibration? {
            val l = lookLeft.filter { it.usable }.map { it.hc }
            val r = lookRight.filter { it.usable }.map { it.hc }
            if (l.size < MIN_SAMPLES || r.size < MIN_SAMPLES) return null
            val lm = median(l)
            val rm = median(r)
            if (kotlin.math.abs(rm - lm) < MIN_SPAN) return null
            return GazeCalibration(lm, rm)
        }

        /**
         * Five looks, each possibly done twice (polish plan task 30). A straight line is fitted
         * from target x to gaze x over all looks, and from target y to gaze y. Quality is how
         * much of the spread the lines explain (R squared), lowered when single looks were
         * unsteady. The vertical part is used only if the top and bottom looks really differ.
         */
        fun fromFive(looks: Map<Target, List<List<GazeSample>>>): Fit {
            val head = fit(looks, useHead = true)
            val eyes = fit(looks, useHead = false)
            val h = head.cal
            val e = eyes.cal
            val plain = when {
                e == null -> head
                h == null -> eyes
                eyes.good && !head.good -> eyes
                eyes.good == head.good && e.quality > h.quality + 0.15f -> eyes
                else -> head
            }
            // The refined iris, when the camera gave it on most looks: kept if its looks are steadier.
            val refined = listOf(fit(looks, useHead = true, refined = true), fit(looks, useHead = false, refined = true))
                .filter { it.cal != null && it.good }
                .minByOrNull { it.cal!!.noise }
            val p = plain.cal
            return when {
                refined == null -> plain
                p == null || !plain.good -> refined
                refined.cal!!.noise < p.noise * 0.85f -> refined
                else -> plain
            }
        }

        /** What the camera saw at each look, for the developer log (no pictures, numbers only). */
        fun describe(looks: Map<Target, List<List<GazeSample>>>): String =
            Target.entries.joinToString("; ") { t ->
                val all = looks[t].orEmpty().flatten()
                val u = all.filter { it.usable }
                if (u.isEmpty()) "${t.name.lowercase()} 0/${all.size}"
                else "${t.name.lowercase()} ${u.size}/${all.size} h=%.3f hc=%.3f v=%.3f".format(median(u.map { it.h }), median(u.map { it.hc }), median(u.map { it.v }))
            }

        private fun fit(looks: Map<Target, List<List<GazeSample>>>, useHead: Boolean, refined: Boolean = false): Fit {
            val gx: (GazeSample) -> Float = when {
                refined && useHead -> { s -> s.hrc }
                refined -> { s -> s.hr }
                useHead -> { s -> s.hc }
                else -> { s -> s.h }
            }
            val pts = ArrayList<Triple<Target, Float, Float>>() // target, median x gaze, median v
            val vcs = HashMap<Int, Float>() // index in pts -> median vc
            var noisy = 0
            var total = 0
            val spreads = ArrayList<Float>()
            for ((t, reps) in looks) for (rep in reps) {
                val u = rep.filter { it.usable && (!refined || !it.hr.isNaN()) }
                if (u.size < MIN_LOOK_SAMPLES) continue
                total++
                val hs = u.map(gx)
                val hm = median(hs)
                // Unsteady look: half the samples further than this from the median.
                val mad = median(hs.map { kotlin.math.abs(it - hm) })
                if (mad > 0.04f) noisy++
                spreads += mad
                vcs[pts.size] = median(u.map { it.vc })
                pts += Triple(t, hm, median(u.map { it.v }))
            }
            val xs = pts.filter { it.first.y == 0.5f } // left, centre, right
            if (xs.map { it.first }.distinct().size < 2) return Fit(null, false)
            val (ax, bx, r2x) = line(xs.map { it.first.x }, xs.map { it.second })
            val left = bx
            val right = ax + bx
            if (kotlin.math.abs(right - left) < MIN_SPAN_FIVE) return Fit(null, false)
            val yi = pts.indices.filter { pts[it].first.x == 0.5f } // top, centre, bottom
            var top = Float.NaN
            var bottom = Float.NaN
            var r2y = 1f
            var vHead = useHead
            if (yi.any { pts[it].first == Target.TOP } && yi.any { pts[it].first == Target.BOTTOM }) {
                // Lines from the eyes alone and with the head tilt added; the clearer one is kept.
                // (On the phone traces the head-tilt estimate wiped out the line signal.)
                val ty = yi.map { pts[it].first.y }
                val eyesOnly = line(ty, yi.map { pts[it].third })
                val withHead = line(ty, yi.map { vcs.getValue(it) })
                val headOk = kotlin.math.abs(withHead.first) >= MIN_V_SPAN
                val eyesOk = kotlin.math.abs(eyesOnly.first) >= MIN_V_SPAN
                // How far top-to-bottom stands out from the wander between looks that sit on the
                // same height (left, centre, right). On a phone trace the head-tilt version
                // wandered as much as its whole span while the eyes alone stayed put.
                val mid = pts.indices.filter { pts[it].first.y == 0.5f }
                fun clarity(span: Float, value: (Int) -> Float): Float {
                    if (mid.size < 2) return Float.POSITIVE_INFINITY
                    val vs = mid.map(value)
                    val m = vs.average().toFloat()
                    val sd = kotlin.math.sqrt(vs.map { (it - m) * (it - m) }.average().toFloat())
                    return kotlin.math.abs(span) / maxOf(sd, 1e-4f)
                }
                val headClear = clarity(withHead.first) { vcs.getValue(it) }
                val eyesClear = clarity(eyesOnly.first) { pts[it].third }
                // The head tilt stays in unless the eyes alone are clearly the cleaner line.
                val pick = when {
                    headOk && eyesOk && eyesClear > 2f * headClear -> false to eyesOnly
                    headOk && (!eyesOk || withHead.third + 0.1f >= eyesOnly.third) -> true to withHead
                    eyesOk -> false to eyesOnly
                    else -> null
                }
                if (pick != null) {
                    val (ay, by, r2) = pick.second
                    top = by
                    bottom = ay + by
                    r2y = r2
                    vHead = pick.first
                }
            }
            val steady = if (total == 0) 0f else 1f - noisy.toFloat() / total
            val quality = (minOf(r2x, if (top.isNaN()) r2x else r2y) * (0.5f + 0.5f * steady)).coerceIn(0f, 1f)
            // MAD to a standard deviation (x1.48), in text widths.
            val noise = if (spreads.isEmpty()) 0f else (median(spreads) * 1.48f / kotlin.math.abs(right - left)).coerceIn(0f, 1f)
            val cal = GazeCalibration(left, right, top, bottom, quality, noise, useHead, refined, vHead)
            return Fit(cal, quality >= GOOD_QUALITY && !top.isNaN())
        }

        /** Least squares y = a x + b, and R squared. */
        private fun line(x: List<Float>, y: List<Float>): Triple<Float, Float, Float> {
            val n = x.size
            val mx = x.average().toFloat()
            val my = y.average().toFloat()
            var sxx = 0f
            var sxy = 0f
            var syy = 0f
            for (i in 0 until n) {
                sxx += (x[i] - mx) * (x[i] - mx)
                sxy += (x[i] - mx) * (y[i] - my)
                syy += (y[i] - my) * (y[i] - my)
            }
            if (sxx < 1e-9f) return Triple(0f, my, 0f)
            val a = sxy / sxx
            val b = my - a * mx
            val r2 = if (syy < 1e-12f) 1f else (sxy * sxy / (sxx * syy))
            return Triple(a, b, r2)
        }

        internal fun median(v: List<Float>): Float = v.sorted().let { it[it.size / 2] }
    }
}

/** Parent-facing outcome of one Silent Reading Check. Never shown to the child. */
data class ReadingRhythm(
    val linesFollowed: Int,
    val reReads: Int,
    val longPauses: Int,
    val durationMs: Long,
    val trackedFraction: Float,
    /** Words near which a long pause was noticed, only when the gaze estimate was confident. */
    val pauseWords: List<String> = emptyList(),
    /** Words the eyes went back to, only when the gaze estimate was confident. */
    val reReadWords: List<String> = emptyList(),
    /** Times the eyes left the page for a while (line-level reading only). */
    val lookAways: Int = 0,
    /** Words on the pages read (line-level reading only). */
    val wordsRead: Int = 0,
    /** From the text matcher: only reading time, words and looking away are reported, no look-backs. */
    val lineLevel: Boolean = false,
) {
    val enoughData: Boolean get() = trackedFraction >= 0.6f

    /**
     * Smooth reading. A passage with several [paragraphs] allows one more long pause per extra
     * paragraph, since a rest between paragraphs is normal; one paragraph is the same as before.
     */
    fun smooth(expectedLines: Int, paragraphs: Int = 1): Boolean =
        if (lineLevel) lookAways <= paragraphs.coerceAtLeast(1)
        else reReads <= expectedLines && longPauses <= paragraphs.coerceAtLeast(1)

    /** Words a minute over the whole reading, or null when too short to say. */
    val wordsPerMinute: Int? get() = if (wordsRead > 0 && durationMs >= 5_000) Math.round(wordsRead * 60_000f / durationMs) else null

    /** Plain words for the parent summary (no scores, no labels). */
    fun summary(expectedLines: Int, paragraphs: Int = 1): String = when {
        !enoughData -> "Ollie couldn't see the eyes clearly enough this time. Try again in brighter light, with the phone at arm's length."
        lineLevel -> "Read $wordsRead words in about ${(durationMs + 500) / 1000} seconds" +
            (wordsPerMinute?.let { " (about $it words a minute)" } ?: "") + ". " +
            when (lookAways) {
                0 -> "The eyes stayed on the page the whole time."
                1 -> "The eyes left the page once."
                else -> "The eyes left the page $lookAways times."
            }
        smooth(expectedLines, paragraphs) -> "Reading rhythm: smooth. The eyes moved steadily along each line."
        else -> "Some re-reading noticed: the eyes went back over words $reReads times" +
            (if (longPauses > 0) " and paused $longPauses times" else "") + ". This is common while reading is still growing."
    }

    companion object {
        /** Several pages read one after another, as one reading (counts add up, time is summed). */
        fun combine(parts: List<ReadingRhythm>): ReadingRhythm {
            if (parts.isEmpty()) return ReadingRhythm(0, 0, 0, 0, 0f)
            val time = parts.sumOf { it.durationMs }
            val tracked = if (time > 0) parts.sumOf { (it.trackedFraction * it.durationMs).toDouble() }.toFloat() / time
            else parts.map { it.trackedFraction }.average().toFloat()
            return ReadingRhythm(
                linesFollowed = parts.sumOf { it.linesFollowed },
                reReads = parts.sumOf { it.reReads },
                longPauses = parts.sumOf { it.longPauses },
                durationMs = time,
                trackedFraction = tracked,
                pauseWords = parts.flatMap { it.pauseWords },
                reReadWords = parts.flatMap { it.reReadWords },
                lookAways = parts.sumOf { it.lookAways },
                wordsRead = parts.sumOf { it.wordsRead },
                lineLevel = parts.all { it.lineLevel },
            )
        }
    }

    /** Where it happened, in words, when Ollie was sure enough; null otherwise. */
    fun whereNote(): String? {
        if (!enoughData || lineLevel) return null
        val parts = buildList {
            if (pauseWords.isNotEmpty()) add("paused near " + pauseWords.distinct().joinToString(", ") { "\u201C$it\u201D" })
            if (reReadWords.isNotEmpty()) add("looked back at " + reReadWords.distinct().joinToString(", ") { "\u201C$it\u201D" })
        }
        return if (parts.isEmpty()) null else "Probably " + parts.joinToString(" and ") + " (a rough estimate)."
    }
}

/**
 * Turns a stream of gaze samples into reading-rhythm counts (pure Kotlin, unit-tested):
 * - a big jump back to the left after reaching the right side = moving to the next line;
 * - a smaller jump back within a line = re-reading;
 * - no forward progress for [Config.pauseMs] = a long pause.
 * Blinks and frames without a face are skipped, and counted for [ReadingRhythm.trackedFraction];
 * just after a blink the eyes settle for [Config.blinkSettleMs] before samples count again.
 *
 * Guided reading (polish plan task 32): [currentLine] is the line the child is on (from the
 * return sweeps), and with [lineTexts] the word along the line is estimated. A word is noted
 * only when the estimate is confident: good calibration, steady gaze, and the vertical gaze
 * agreeing with the line (when the calibration has lines).
 *
 * [lineY] is where each line sits on the card, 0 for the first line to 1 for the last. Leave it
 * empty for evenly spaced lines; pass it when paragraphs leave bigger gaps between some lines.
 *
 * [displayLine] is the line to highlight on screen. It never changes the counts above. It moves
 * on its own return-sweep check, measured against how far the eyes travelled along this line
 * (so short lines, and eyes that move less than during calibration, still move it), with each
 * counted return sweep that is further on, and (with a good calibration that has lines) to the
 * line the eyes are clearly on for a moment. [lineEnds] is where each line's text ends across
 * the card (0..1, as calibrated); empty means every line is full width.
 */
class GazeSweepAnalyzer(
    private val cal: GazeCalibration,
    private val config: Config = Config(),
    private val lineTexts: List<String> = emptyList(),
    private val lineY: List<Float> = emptyList(),
    lineEnds: List<Float> = emptyList(),
) {
    private var lineEnds: List<Float> = lineEnds

    /**
     * Where each line's text ends, once the page is laid out (it often is only after reading
     * starts). Only the line-end scaling changes; nothing counted so far is touched.
     */
    fun updateLineEnds(ends: List<Float>) {
        lineEnds = ends
    }

    data class Config(
        val smoothWindow: Int = 5,
        val sweepDrop: Float = 0.45f,
        val sweepFrom: Float = 0.55f,
        /** Look-back size when the calibration has no noise measure (the old two-look form). */
        val reReadDrop: Float = 0.15f,
        /** With a noise measure: the look-back must be at least this many noise widths... */
        val noiseFactor: Float = 3f,
        /** ...and between these sizes (text widths). Bigger text makes one word wider than the minimum. */
        val minReReadDrop: Float = 0.07f,
        val maxReReadDrop: Float = 0.15f,
        /** A look-back must stay back for this many samples (about 100 ms), so one noisy frame is not one. */
        val dipSamples: Int = 2,
        val recover: Float = 0.05f,
        val progressStep: Float = 0.02f,
        val pauseMs: Long = 1_500,
        val blinkSettleMs: Long = 100,
        val steadySpread: Float = 0.12f,
        /** Samples in the quick return-sweep check used only for [displayLine]. */
        val fastWindow: Int = 3,
        /** How long the vertical gaze must stay on another line before the highlight follows it. */
        val lineHoldMs: Long = 300,
        /** How far past halfway to the next line (in line spacings) the vertical gaze must be. */
        val lineMargin: Float = 0.2f,
        /** Highlight sweep: the eyes must first travel this share of the line's width... */
        val displayTravel: Float = 0.25f,
        /** ...then come back to within this share of that travel from where the line began... */
        val displayBackTo: Float = 0.3f,
        /** ...by at least this much. */
        val displayMinDrop: Float = 0.12f,
        /** A jump back that returns to where it was within this time was only a glance. */
        val glanceMs: Long = 400,
    )

    private val window = ArrayDeque<Float>()
    private val yFilter = com.aksharlens.lens.filter.OneEuroFilter(minCutoff = 0.8f, beta = 2f)
    private var total = 0
    private var valid = 0
    private var firstT = -1L
    private var lastT = -1L
    private var lineMax = Float.NaN
    private var lines = 1
    private var reReads = 0
    private var inDip = false
    private var dipRun = 0
    /** Furthest the quick gaze got on this line: look-backs are measured from here (no median lag). */
    private var fastMax = Float.NaN
    private var lastProgressT = -1L
    private var pauses = 0
    private var inPause = false
    private var blinkUntil = -1L
    private var y = Float.NaN
    private val pauseWords = mutableListOf<String>()
    private val reReadWords = mutableListOf<String>()
    private val fast = ArrayDeque<Float>()
    private var display = 0
    private var early = false
    private var earlyFrom = Float.NaN
    private var earlyAt = -1L
    private var earlyPrev = 0
    private var prevStart = Float.NaN
    private var prevMax = Float.NaN
    private var dStart = Float.NaN
    private var dMax = Float.NaN
    private var yLine = -1
    private var upLookBacks = 0
    private var dipDepth = 0f
    private val backJumps = mutableListOf<Float>()

    /**
     * Every jump back along a line that came forward again, as its depth (text widths), counted
     * or not. For the developer log only: it shows how big the child's look-backs look to the
     * camera next to [lookBackDrop].
     */
    val backJumpDepths: List<Float> get() = backJumps.toList()

    /** Look-backs to an earlier line (part of the re-read count). */
    val lookBacksUp: Int get() = upLookBacks
    private var yLineSince = -1L

    /** How far back along the line the eyes must jump to count as a look-back (text widths). */
    val lookBackDrop: Float =
        if (cal.noise > 0f) (cal.noise * config.noiseFactor).coerceIn(config.minReReadDrop, config.maxReReadDrop) else config.reReadDrop

    /** The line the child is on now (0-based), from the return sweeps. */
    val currentLine: Int get() = if (lineTexts.isEmpty()) lines - 1 else (lines - 1).coerceAtMost(lineTexts.size - 1)

    /** The line to highlight now (0-based). Follows the eyes sooner than [currentLine]; see the class note. */
    val displayLine: Int get() = display

    fun add(s: GazeSample) {
        total++
        if (firstT < 0) firstT = s.tMs
        lastT = s.tMs
        if (s.faceFound && !s.eyesOpen) blinkUntil = s.tMs + config.blinkSettleMs
        if (!s.usable) return
        valid++
        if (s.tMs < blinkUntil) return
        val mx = cal.mapX(s)
        if (mx.isNaN()) return
        window.addLast(mx)
        if (window.size > config.smoothWindow) window.removeFirst()
        fast.addLast(mx)
        if (fast.size > config.fastWindow) fast.removeFirst()
        val x = GazeCalibration.median(window.toList())
        if (cal.hasLines) y = yFilter.filter(cal.mapY(s), s.tMs)
        val linesBefore = lines
        val maxBefore = lineMax

        if (lineMax.isNaN()) {
            lineMax = x
            fastMax = GazeCalibration.median(fast.toList())
            lastProgressT = s.tMs
            return
        }
        // A short line ends early, so the return sweep starts (and drops) from less far across.
        val end = (lineEnds.getOrNull(currentLine) ?: 1f).coerceIn(0.3f, 1f)
        val sweepFrom = config.sweepFrom * end
        val sweepDrop = config.sweepDrop * end
        // Look-backs use the quicker 3-sample gaze: a jump back lasts only ~200 ms, which a
        // 5-sample median would mostly smooth away.
        val fx = GazeCalibration.median(fast.toList())
        if (fastMax.isNaN() || fx > fastMax) fastMax = fx
        val sweeping = lineMax >= sweepFrom && fx < maxOf(lineMax, fastMax) - sweepDrop
        if (!sweeping && fastMax - fx > dipDepth) dipDepth = fastMax - fx
        if (fx >= fastMax - config.recover) {
            if (dipDepth >= config.minReReadDrop / 2f) backJumps += dipDepth
            dipDepth = 0f
        }
        when {
            lineMax >= sweepFrom && x < lineMax - sweepDrop -> {
                lines++
                lineMax = x
                fastMax = fx
                dipDepth = 0f
                inDip = false
                dipRun = 0
                progress(s.tMs)
            }
            x > lineMax + config.progressStep -> {
                lineMax = x
                if (fx >= fastMax - config.recover) { inDip = false; dipRun = 0 }
                progress(s.tMs)
            }
            !sweeping && fx < fastMax - lookBackDrop -> {
                dipRun++
                if (!inDip && dipRun >= config.dipSamples) {
                    reReads++
                    inDip = true
                    confidentWord(fx)?.let { reReadWords += it }
                }
            }
            else -> {
                dipRun = 0
                if (fx >= fastMax - config.recover) inDip = false
            }
        }
        if (!inPause && s.tMs - lastProgressT >= config.pauseMs) {
            pauses++
            inPause = true
            confidentWord(lineMax)?.let { pauseWords += it }
        }
        if (!maxBefore.isNaN()) updateDisplay(s.tMs, swept = lines > linesBefore)
    }

    private val lastLine: Int get() = if (lineTexts.isEmpty()) Int.MAX_VALUE else lineTexts.size - 1

    /** Moves [displayLine] only; the counts are never touched here. */
    private fun updateDisplay(t: Long, swept: Boolean) {
        val fx = GazeCalibration.median(fast.toList())
        if (swept) {
            early = false
            if (currentLine > display) { startLine(currentLine, fx); yLine = -1 }
        }
        if (fast.size >= config.fastWindow) {
            if (dStart.isNaN()) { dStart = fx; dMax = fx }
            val travel = dMax - dStart
            val end = (lineEnds.getOrNull(display) ?: 1f).coerceIn(0.2f, 1f)
            when {
                // It was only a quick glance back; the eyes returned to where they were.
                early && t - earlyAt <= config.glanceMs && fx >= earlyFrom - config.recover -> {
                    display = earlyPrev
                    dStart = prevStart
                    dMax = maxOf(prevMax, fx)
                    early = false
                }
                // Return sweep: after travelling along the line, back to near where it began.
                display < lastLine && travel >= config.displayTravel * end &&
                    fx <= dStart + config.displayBackTo * travel && dMax - fx >= config.displayMinDrop -> {
                    early = true
                    earlyFrom = dMax
                    earlyAt = t
                    earlyPrev = display
                    prevStart = dStart
                    prevMax = dMax
                    startLine(display + 1, fx)
                }
                else -> {
                    dStart = minOf(dStart, fx)
                    dMax = maxOf(dMax, fx)
                }
            }
        }
        followVertical(t, fx)
    }

    /** The highlight moves to [line]; its travel is measured afresh from [x]. */
    private fun startLine(line: Int, x: Float) {
        display = line
        dStart = x
        dMax = x
    }

    /** With a good calibration that has lines, follow the line the eyes clearly stay on. */
    private fun followVertical(t: Long, x: Float) {
        val n = lineTexts.size
        if (n < 2 || !cal.hasLines || cal.quality < GazeCalibration.GOOD_QUALITY || y.isNaN()) { yLine = -1; return }
        val pos = linePos(y)
        if (kotlin.math.abs(pos - display) <= 0.5f + config.lineMargin) { yLine = -1; return }
        val target = kotlin.math.round(pos).toInt().coerceIn(0, n - 1)
        if (target != yLine) { yLine = target; yLineSince = t; return }
        if (t - yLineSince >= config.lineHoldMs) {
            if (target < display) {
                // The eyes went back up to an earlier line and stayed there: a look-back.
                reReads++
                upLookBacks++
                lineTexts.getOrNull(target)?.let { wordAt(it, x) }?.let { reReadWords += it }
            }
            startLine(target, x)
            early = false
            yLine = -1
        }
    }

    /** The word at [x] on the current line, or null when Ollie is not sure enough. */
    fun confidentWord(x: Float = lineMax): String? {
        if (lineTexts.isEmpty() || x.isNaN()) return null
        if (cal.quality < GazeCalibration.GOOD_QUALITY) return null
        if (window.size < config.smoothWindow) return null
        if (window.max() - window.min() > config.steadySpread) return null
        val line = currentLine
        if (cal.hasLines && !y.isNaN() && lineTexts.size > 1) {
            val fromEyes = kotlin.math.round(linePos(y)).toInt()
            if (fromEyes != line) return null
        }
        return wordAt(lineTexts[line], x)
    }

    /** Vertical gaze (0..1) as a line number with a fraction, using [lineY] when it fits. */
    private fun linePos(y: Float): Float {
        val n = lineTexts.size
        val yc = y.coerceIn(0f, 1f)
        if (lineY.size != n || n < 2) return yc * (n - 1)
        for (i in 0 until n - 1) {
            val a = lineY[i]
            val b = lineY[i + 1]
            if (yc <= b || i == n - 2) {
                if (yc <= a) return i.toFloat()
                return i + if (b - a < 1e-6f) 0f else ((yc - a) / (b - a)).coerceIn(0f, 1f)
            }
        }
        return (n - 1).toFloat()
    }

    private fun progress(t: Long) {
        lastProgressT = t
        inPause = false
    }

    fun result(): ReadingRhythm = ReadingRhythm(
        linesFollowed = lines,
        reReads = reReads,
        longPauses = pauses,
        durationMs = if (firstT < 0) 0 else lastT - firstT,
        trackedFraction = if (total == 0) 0f else valid.toFloat() / total,
        pauseWords = pauseWords.toList(),
        reReadWords = reReadWords.toList(),
    )

    companion object {
        /** The word of [line] at fraction [x] of its length, by characters (punctuation dropped). */
        fun wordAt(line: String, x: Float): String? {
            val words = line.split(' ').filter { it.isNotBlank() }
            if (words.isEmpty()) return null
            val total = words.sumOf { it.length + 1 }.toFloat()
            val target = x.coerceIn(0f, 1f) * total
            var acc = 0f
            for (w in words) {
                acc += w.length + 1
                if (target <= acc) return clean(w)
            }
            return clean(words.last())
        }

        private fun clean(w: String) = w.trim { c ->
            !(c.isLetterOrDigit() || Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() })
        }
    }
}
