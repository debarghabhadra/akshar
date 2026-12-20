package com.aksharlens.ui.practise.silent

import androidx.core.content.edit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aksharlens.core.debug.DevLog
import com.aksharlens.data.progress.recordAll
import com.aksharlens.lens.gaze.FaceGazeTracker
import com.aksharlens.lens.gaze.GazeCalibration
import com.aksharlens.lens.gaze.GazeSample
import com.aksharlens.lens.gaze.GazeStatus
import com.aksharlens.lens.gaze.GazeSweepAnalyzer
import com.aksharlens.lens.gaze.ReadingRhythm
import com.aksharlens.lens.gaze.ReadingPage
import com.aksharlens.lens.gaze.DotScript
import com.aksharlens.lens.gaze.GazeTrace
import com.aksharlens.lens.gaze.ReadingScore
import com.aksharlens.lens.gaze.TextPathReader
import com.aksharlens.lens.ui.CameraPermissionGate
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.PinnedActionsColumn
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.ChoiceChip
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.parent.ParentGateScreen
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import com.aksharlens.ui.components.OllieMood

private enum class Phase { INTRO, LOOK, READING, DONE, GATE, SUMMARY }

/** Passages are in SilentPassages.kt: several per language, each with more than one paragraph. */

/** How long Ollie rests at each calibration spot, and the first part skipped while the eyes move there. */
private const val LOOK_MS = 1_400L
private const val SETTLE_MS = 400L

/** Five spots, each visited twice (polish plan task 30): left, centre, right, top line, bottom line. */
private val LOOKS = GazeCalibration.Target.entries.let { it + it }

/**
 * Stitch "silent_gaze_reading_check": the front camera follows the eyes while the child reads
 * 3 lines silently. The child only ever hears "Lovely quiet reading!"; the rhythm summary is for
 * grown-ups, behind the parent gate. No timer is ever shown. Frames are never saved.
 */
@Composable
fun SilentReadingScreen(onBack: () -> Unit, dotTest: Boolean = false) {
    CameraPermissionGate(
        onExit = onBack,
        onUseDemo = null,
        title = "Silent Reading Check",
        explainer = "I'd like to use the front camera to follow your eyes while you read.",
        detail = "Everything stays on this phone. The camera picture is never saved.",
    ) { SilentReadingFlow(onBack, dotTest) }
}

@Composable
private fun SilentReadingFlow(onBack: () -> Unit, dotTest: Boolean) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    com.aksharlens.ui.practise.CountPracticeTime()

    var phase by remember { mutableStateOf(Phase.INTRO) }
    // The front camera is on only while Ollie calibrates and the child reads; never on the start
    // screen, the "Lovely quiet reading!" screen or the grown-up summary.
    val cameraOn = phase == Phase.LOOK || phase == Phase.READING
    val tracker = remember(cameraOn) { if (cameraOn) FaceGazeTracker(context, owner) else null }
    DisposableEffect(tracker) { onDispose { tracker?.close() } }
    val idle = remember { kotlinx.coroutines.flow.MutableStateFlow(GazeStatus.STARTING) }
    val status by (tracker?.status ?: idle).collectAsState()
    var hindi by remember { mutableStateOf(true) }
    // The child never picks a passage: a new one comes up at random each time (PassageRotation).
    val rotationPrefs = remember { context.getSharedPreferences("silent_reading", android.content.Context.MODE_PRIVATE) }
    fun pickPassage(hi: Boolean): Int {
        val key = if (hi) "recent_hi" else "recent_en"
        val count = (if (hi) HINDI_PASSAGES else ENGLISH_PASSAGES).size
        val recent = PassageRotation.decode(rotationPrefs.getString(key, null))
        val next = PassageRotation.next(count, recent)
        rotationPrefs.edit { putString(key, PassageRotation.encode(PassageRotation.remember(recent, next, count))) }
        return next
    }
    var passageIdx by remember { mutableIntStateOf(pickPassage(true)) }
    var tries by remember { mutableIntStateOf(0) }
    var look by remember { mutableIntStateOf(0) }
    var lookStart by remember { mutableStateOf(0L) }
    val looks = remember { mutableMapOf<GazeCalibration.Target, MutableList<MutableList<GazeSample>>>() }
    var analyzer by remember { mutableStateOf<GazeSweepAnalyzer?>(null) }
    var cal by remember { mutableStateOf<GazeCalibration?>(null) }
    var rhythm by remember { mutableStateOf<ReadingRhythm?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(0) }
    val pageResults = remember { mutableListOf<ReadingRhythm>() }
    var geom by remember { mutableStateOf<StageGeom?>(null) }
    // Every sample of the page being read, and each finished page, for the text matcher and the trace.
    val pageSamples = remember { mutableListOf<GazeSample>() }
    var pageStart by remember { mutableStateOf(0L) }
    val runs = remember { mutableListOf<GazeTrace.PageRun>() }
    var script by remember { mutableStateOf<DotScript?>(null) }
    var dotWord by remember { mutableIntStateOf(-1) }
    var dotReport by remember { mutableStateOf<List<String>>(emptyList()) }
    var traceNote by remember { mutableStateOf<String?>(null) }
    val passages = if (hindi) HINDI_PASSAGES else ENGLISH_PASSAGES
    val passage = passages[passageIdx.coerceIn(0, passages.size - 1)]
    val pages = passage.paragraphs
    val expectedLines = passage.lines.size

    /** A fresh eye tracker for one page: its lines sit in the card's fixed rows, as calibrated. */
    fun analyzerFor(p: Int, c: GazeCalibration): GazeSweepAnalyzer {
        val lines = pages[p]
        val g = geom
        val ends = if (g == null) emptyList() else lines.indices.map { g.lineEnd(p, it) }
        return GazeSweepAnalyzer(c, lineTexts = lines, lineY = lines.indices.map { it / (SILENT_ROWS - 1f) }, lineEnds = ends)
    }

    /** Where page [p]'s words are, as measured on screen (or spread evenly until it is laid out). */
    fun pageFor(p: Int): ReadingPage = geom?.page(p, pages[p]) ?: ReadingPage.estimate(pages[p], SILENT_ROWS)

    /** Starts recording page [p] (and, in the dot test, its dot walk). */
    fun startPage(p: Int) {
        pageSamples.clear()
        pageStart = android.os.SystemClock.uptimeMillis()
        if (dotTest) script = DotScript.make(pageFor(p), seed = pageStart)
    }

    /**
     * Finishes the page being read: the text matcher reads its samples, the trace keeps them.
     * Returns this page's rhythm.
     */
    fun finishPage(): ReadingRhythm? {
        val c = cal ?: return analyzer?.result()
        val pg = pageFor(page)
        val samples = pageSamples.toList()
        runs += GazeTrace.PageRun(pg, script, pageStart, samples)
        val reader = TextPathReader()
        val old = analyzer?.result()
        // Never let the reading check close the app: if the matcher fails, keep the old count.
        val r = runCatching { reader.read(samples, c, pg) }
            .onFailure { DevLog.e("ui", "silent reading: text matcher stopped on page ${page + 1}", it) }
            .getOrNull() ?: return old
        DevLog.i("ui", "silent reading page ${page + 1}: matched look-backs ${r.lookBacks.size} (${r.lookBacks.joinToString(" ") { lb -> (if (lb.upLine) "up" else "${lb.wordsBack}") }.ifEmpty { "none" }}), lines ${r.linesReached}, noise x ${f3(r.sigmaX)} (word gap ${f2(pg.minGap)}), reliable ${r.reliable}; old count ${old?.reReads}")
        script?.let { sc ->
            val res = ReadingScore.score(r, sc, pg, pageStart)
            // No String.format here: the score line has "%" signs of its own.
            val line = "Page ${page + 1}: ${res.line()}, noise ${f3(r.sigmaX)}, old detector ${old?.reReads}"
            DevLog.i("ui", "gaze dot check $line")
            dotReport = dotReport + line
        }
        return reader.rhythm(r, pg)
    }

    /** Keeps this run's trace for Developer mode (memory only). */
    fun keepTrace() {
        GazeTraceStore.last = GazeTrace(
            cal, runs.toList(), note = (if (dotTest) "dot check" else "reading") + (if (hindi) " hi" else " en"),
            looks = looks.mapValues { (_, reps) -> reps.map { it.toList() } },
        )
    }

    // The page's line ends are known only once it is laid out, after its analyzer was made: pass
    // them on then, so short lines move the highlight with shorter eye travel.
    LaunchedEffect(geom, page, analyzer) {
        val g = geom ?: return@LaunchedEffect
        val a = analyzer ?: return@LaunchedEffect
        if (!g.measured(page, pages[page].size)) return@LaunchedEffect
        val ends = pages[page].indices.map { g.lineEnd(page, it) }
        a.updateLineEnds(ends)
        DevLog.i("ui", "silent reading: page ${page + 1} line ends ${ends.joinToString { "%.2f".format(it) }}")
    }

    LaunchedEffect(tracker) {
        val t = tracker ?: return@LaunchedEffect
        t.samples.collect { s ->
            when (phase) {
                Phase.LOOK -> if (s.tMs - lookStart >= SETTLE_MS) {
                    val t = LOOKS[look.coerceAtMost(LOOKS.size - 1)]
                    val reps = looks.getOrPut(t) { mutableListOf() }
                    val rep = look / GazeCalibration.Target.entries.size
                    while (reps.size <= rep) reps += mutableListOf<GazeSample>()
                    reps[rep] += s
                }
                Phase.READING -> {
                    analyzer?.add(s)
                    if (s.tMs >= pageStart) pageSamples += s
                }
                else -> Unit
            }
        }
    }
    // Calibration: Ollie visits five spots on the reading card, twice. No countdown is shown.
    // The card stays exactly where it is for both rounds and for reading (fixed rows, fixed size),
    // so what was calibrated is where the text will be.
    LaunchedEffect(phase, look) {
        if (phase != Phase.LOOK) return@LaunchedEffect
        // The camera starts with calibration now, so give it a moment to find the face first.
        if (look == 0) kotlinx.coroutines.withTimeoutOrNull(3_000) {
            androidx.compose.runtime.snapshotFlow { status }.first { it != GazeStatus.STARTING }
        }
        lookStart = android.os.SystemClock.uptimeMillis()
        delay(LOOK_MS)
        if (look < LOOKS.size - 1) {
            look++
            return@LaunchedEffect
        }
        val fit = GazeCalibration.fromFive(looks)
        tries++
        DevLog.i("ui", "silent reading looks: ${GazeCalibration.describe(looks)}")
        DevLog.i("ui", "silent reading: calibration eyes${if (fit.cal?.useHead == false) " only" else "+head"} quality=${fit.cal?.quality?.let { "%.2f".format(it) }} lines=${fit.cal?.hasLines} noise=${fit.cal?.noise?.let { "%.3f".format(it) }} good=${fit.good}")
        if (!fit.good && tries < 2) {
            // Quality check: a gentle redo, never "wrong". The message sits in its own row.
            note = "Let's look at Ollie once more together."
            looks.clear()
            look = 0
            lookStart = android.os.SystemClock.uptimeMillis()
        } else {
            note = null
            // Without a usable calibration the child still reads; no words are estimated then,
            // and the summary says the eyes weren't clear if the face was hard to see.
            val c = fit.cal ?: GazeCalibration(0f, 1f, quality = 0f)
            cal = c
            page = 0
            pageResults.clear()
            val a = analyzerFor(0, c)
            analyzer = a
            runs.clear()
            dotReport = emptyList()
            startPage(0)
            DevLog.i("ui", "silent reading: ${pages.size} pages, $expectedLines lines, look-back size ${"%.2f".format(a.lookBackDrop)}")
            phase = Phase.READING
        }
    }

    /** The child (or the dot test) is done with this page: read it, then the next page or the end. */
    fun nextPage() {
        val last = page >= pages.size - 1
        analyzer?.let { a ->
            DevLog.i("ui", "silent reading page ${page + 1}: old detector look-back size ${"%.2f".format(a.lookBackDrop)}, back jumps ${a.backJumpDepths.joinToString(" ") { "%.2f".format(it) }.ifEmpty { "none" }}, counted ${a.result().reReads}")
        }
        finishPage()?.let { pageResults += it }
        if (!last) {
            page++
            analyzer = cal?.let { analyzerFor(page, it) }
            startPage(page)
            return
        }
        keepTrace()
        val r = ReadingRhythm.combine(pageResults)
        rhythm = r
        DevLog.i("ui", "silent reading: pages=${pageResults.size} lines=${r.linesFollowed} reReads=${r.reReads} pauses=${r.longPauses} tracked=${"%.2f".format(r.trackedFraction)}")
        if (dotTest) {
            // Developer test only: nothing is added to the child's progress.
            phase = Phase.SUMMARY
            return
        }
        val m = com.aksharlens.data.progress.SkillMemory.get(context)
        com.aksharlens.data.progress.Signals.silentReading(
            if (hindi) com.aksharlens.core.contracts.Lang.HINDI else com.aksharlens.core.contracts.Lang.ENGLISH,
            // Line level: no look-backs are claimed; leaving the page stands in for long pauses.
            expectedLines, r.linesFollowed, r.reReads, if (r.lineLevel) r.lookAways else r.longPauses, r.enoughData,
            paragraphs = pages.size,
            lineLevel = if (r.lineLevel) com.aksharlens.data.progress.LineLevelReading(r.wordsRead, r.durationMs, r.lookAways) else null,
        ).let { m.recordAll(it) }
        phase = Phase.DONE
    }

    // Dot test: the dot walks its path; the page ends when the path does.
    LaunchedEffect(phase, page, script) {
        val sc = script
        if (!dotTest || phase != Phase.READING || sc == null) return@LaunchedEffect
        while (true) {
            val t = android.os.SystemClock.uptimeMillis() - pageStart
            dotWord = sc.wordAt(t)
            if (t > sc.durationMs + 400) break
            delay(16)
        }
        dotWord = -1
        nextPage()
    }

    if (phase == Phase.GATE) {
        ParentGateScreen(onBack = { phase = Phase.DONE }, onUnlocked = { phase = Phase.SUMMARY })
        return
    }

    if (phase == Phase.LOOK || phase == Phase.READING) {
        AksharScreen {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
                TopBar("Silent Reading Check", onBack)
                // One fixed row for every message, so the card below never moves.
                Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                    val text = when (status) {
                        GazeStatus.NO_FACE -> "Hold the phone a little further away so I can see your eyes."
                        GazeStatus.UNAVAILABLE -> "The front camera isn't free right now. You can still read with me!"
                        else -> note ?: if (phase == Phase.LOOK) "Look at Ollie" else null
                    }
                    if (text != null) {
                        Text(text, style = AksharType.TitleSm, color = AksharColors.TextPrimary, textAlign = TextAlign.Center, maxLines = 2)
                    } else {
                        PageDots(pages.size, page)
                    }
                }
                ReadingStage(
                    allLines = passage.lines,
                    pageIndex = page,
                    lines = if (phase == Phase.READING) pages[page] else emptyList(),
                    // No line is lit up: a highlight would lead the child's eyes and change
                    // the very reading we are watching.
                    highlight = -1,
                    ollieAt = if (phase == Phase.LOOK) LOOKS[look.coerceAtMost(LOOKS.size - 1)] else null,
                    onGeometry = { geom = it },
                    dotWord = if (dotTest && phase == Phase.READING) dotWord else -1,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                // The same height in both phases, so the card is the same size when reading starts.
                Box(Modifier.fillMaxWidth().height(64.dp).padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                    if (phase == Phase.READING) {
                        val last = page >= pages.size - 1
                        // The dot test moves on by itself when the dot reaches the end of the page.
                        if (!dotTest) AksharButton(if (last) "I've finished" else "Next page", { nextPage() }, Modifier.fillMaxWidth(), if (last) ButtonStyle.Teal else ButtonStyle.Amber,
                            if (last) Icons.Filled.CheckCircle else Icons.AutoMirrored.Filled.ArrowForward)
                    }
                }
            }
        }
        return
    }

    AksharScreen {
        // Buttons pinned at the bottom.
        PinnedActionsColumn(
            top = { TopBar("Silent Reading Check", onBack) },
            actions = {
                when (phase) {
                    Phase.INTRO -> AksharButton("Let's start", {
                        looks.clear(); look = 0; tries = 0; note = null
                        phase = Phase.LOOK
                    }, Modifier.fillMaxWidth(), ButtonStyle.Teal, icon = Icons.Filled.Visibility)
                    Phase.DONE -> {
                        AksharButton("Read again", { passageIdx = pickPassage(hindi); phase = Phase.INTRO }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                        AksharButton("For grown-ups", { phase = Phase.GATE }, Modifier.fillMaxWidth(), ButtonStyle.OutlinedAmber, icon = Icons.Filled.Lock)
                    }
                    Phase.SUMMARY -> if (dotTest) {
                        AksharButton(traceNote ?: "Save trace to Downloads", { traceNote = GazeTraceStore.saveToDownloads(context) }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                        AksharButton("Copy trace", { GazeTraceStore.copy(context); traceNote = "Copied" }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                        AksharButton("Done", onBack, Modifier.fillMaxWidth(), ButtonStyle.Teal)
                    } else AksharButton("Done", { phase = Phase.DONE }, Modifier.fillMaxWidth(), ButtonStyle.Teal)
                    else -> Unit
                }
            },
        ) {
            PillBadge("The camera picture is never saved", icon = Icons.Filled.Lock)
            when (status) {
                GazeStatus.TRACKING -> PillBadge("Eyes tracked comfortably", icon = Icons.Filled.CheckCircle, container = AksharColors.PrimarySoft, content = AksharColors.SageGreen)
                GazeStatus.NO_FACE -> OllieSays("Hold the phone a little further away so I can see your eyes.", ollieSize = 40.dp, mood = OllieMood.Curious)
                GazeStatus.UNAVAILABLE -> OllieSays("The front camera isn't free right now. You can still read with me!", ollieSize = 40.dp, mood = OllieMood.Reading)
                GazeStatus.STARTING -> Unit
            }
            when (phase) {
                Phase.INTRO -> {
                    OllieSays(
                        if (dotTest) "Gaze check: first look at Ollie, then follow the dot with your eyes, word by word."
                        else "Read these lines with your eyes, quietly. No need to speak!",
                        mood = OllieMood.Reading,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("हिंदी", hindi, { if (!hindi) { hindi = true; passageIdx = pickPassage(true) } })
                        ChoiceChip("English", !hindi, { if (hindi) { hindi = false; passageIdx = pickPassage(false) } })
                    }
                    Text(
                        "Hold the phone at arm's length, in good light. First, look at Ollie when he moves.",
                        style = AksharType.BodyMd, color = AksharColors.TextSecondary,
                    )
                }
                Phase.DONE -> OllieSays("Lovely quiet reading!", mood = OllieMood.Proud)
                Phase.SUMMARY -> if (dotTest) DotTestSummary(dotReport) else ParentSummary(rhythm, expectedLines, pages.size)
                else -> Unit
            }
        }
    }
}

/** Where the card's fixed rows are on screen, measured once laid out. */
private class StageGeom(
    val textLeft: Float,
    val textRight: Float,
    private val page: Int,
    private val widths: Map<Int, Float>,
    /** Centre of each word of each row, in pixels from the text's left edge. */
    private val centres: Map<Int, List<Float>> = emptyMap(),
) {
    /**
     * Page [p] as the eye tracker sees it: each word's centre across the calibrated width and
     * its row (row 0 = Ollie's top spot, row SILENT_ROWS-1 = his bottom spot). Null until laid out.
     */
    fun page(p: Int, lines: List<String>): ReadingPage? {
        if (p != page || lines.indices.any { it !in centres }) return null
        val w = textRight - textLeft
        if (w <= 1f) return null
        val words = ArrayList<ReadingPage.Word>()
        lines.forEachIndexed { row, line ->
            val texts = line.split(' ').filter { it.isNotBlank() }
            val xs = centres.getValue(row)
            if (xs.size != texts.size) return null
            texts.forEachIndexed { k, t -> words += ReadingPage.Word(t, row, xs[k] / w, row / (SILENT_ROWS - 1f)) }
        }
        return ReadingPage(words)
    }

    /** Where line [i] of [p]'s text ends, across the calibrated width (0..1); 1 if not measured yet. */
    /** Whether every line of page [p] ([n] lines) has been measured. */
    fun measured(p: Int, n: Int): Boolean = p == page && (0 until n).all { it in widths }

    fun lineEnd(p: Int, i: Int): Float =
        if (p != page) 1f else widths[i]?.let { (it / (textRight - textLeft)).coerceIn(0.05f, 1f) } ?: 1f
}

/**
 * The reading card: [SILENT_ROWS] fixed rows filling the space it is given, with the text as big
 * as fits (one size for the whole passage, so every page looks the same). The same card, in the
 * same place, is used for calibration ([ollieAt]) and for each page of reading.
 */
@Composable
private fun ReadingStage(
    allLines: List<String>,
    pageIndex: Int,
    lines: List<String>,
    highlight: Int,
    ollieAt: GazeCalibration.Target?,
    onGeometry: (StageGeom) -> Unit,
    dotWord: Int = -1,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    AksharCard(modifier) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val padH = 10.dp
            val wPx = with(density) { (maxWidth - padH * 2).toPx() }
            val rowH = maxHeight / SILENT_ROWS
            // The biggest size (up to 56 sp, and well inside a row) at which every line fits on one row.
            val style = remember(allLines, wPx, rowH) {
                val cap = with(density) { (rowH * 0.42f).toSp() }.value.coerceAtMost(56f)
                fun styleOf(sz: Float) = AksharType.ReadingWord.copy(fontSize = sz.sp, lineHeight = (sz * 1.3f).sp)
                var size = cap
                while (size > 22f && allLines.any { measurer.measure(it, styleOf(size), softWrap = false, maxLines = 1).size.width > wPx }) size -= 2f
                styleOf(size)
            }
            val widths = remember(lines) { HashMap<Int, Float>() }
            val centres = remember(lines) { HashMap<Int, List<Float>>() }
            var origin by remember { mutableStateOf<Offset?>(null) }
            fun report() {
                val o = origin ?: return
                val left = o.x + with(density) { padH.toPx() }
                onGeometry(StageGeom(left, left + wPx, pageIndex, HashMap(widths), HashMap(centres)))
            }
            Column(Modifier.fillMaxSize().onGloballyPositioned { c -> origin = c.positionInRoot(); report() }) {
                for (i in 0 until SILENT_ROWS) {
                    Box(Modifier.fillMaxWidth().height(rowH), contentAlignment = Alignment.CenterStart) {
                        val l = lines.getOrNull(i)
                        if (l != null) {
                            Text(
                                l,
                                style = style,
                                color = AksharColors.TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                // Where the text ends, not the row's width (the Text fills the row).
                                onTextLayout = { lay ->
                                    widths[i] = lay.getLineRight(0)
                                    // Each word's centre, so the eye tracker knows where every word is.
                                    runCatching {
                                        var at = 0
                                        centres[i] = l.split(' ').filter { it.isNotBlank() }.map { w ->
                                            val a = l.indexOf(w, at).also { at = it + w.length }
                                            val end = (a + w.length - 1).coerceAtMost(lay.layoutInput.text.length - 1)
                                            (lay.getHorizontalPosition(a, true) + lay.getHorizontalPosition(end + 1, true)) / 2f
                                        }
                                    }.onFailure { DevLog.w("ui", "silent reading: word positions not measured (${it.message})") }
                                    report()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (i == highlight) AksharColors.PrimarySoft else Color.Transparent, RoundedCornerShape(16.dp))
                                    .padding(horizontal = padH, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
            // Calibration: Ollie's centre sits exactly on the text's left/right edge and on the
            // first/last row's centre, which is what the eye tracker maps to 0 and 1.
            if (ollieAt != null) {
                val half = 24.dp
                val x = padH + (maxWidth - padH * 2) * ollieAt.x - half
                val y = rowH / 2 + (rowH * (SILENT_ROWS - 1)) * ollieAt.y - half
                Box(Modifier.offset(x = x, y = y)) { Ollie(48.dp, mood = OllieMood.Reading) }
            }
            // Developer dot test: a small dot on the word the eyes should be on.
            if (dotWord >= 0) {
                var k = dotWord
                var row = -1
                for ((r, l) in lines.withIndex()) {
                    val n = l.split(' ').count { it.isNotBlank() }
                    if (k < n) { row = r; break }
                    k -= n
                }
                val cx = centres[row]?.getOrNull(k)
                if (row >= 0 && cx != null) {
                    val d = 18.dp
                    val x = padH + with(density) { cx.toDp() } - d / 2
                    val y = rowH * row + rowH * 0.5f - d / 2
                    Box(Modifier.offset(x = x, y = y).size(d).background(AksharColors.SoftCoral.copy(alpha = 0.85f), CircleShape))
                }
            }
        }
    }
}

/** Small dots for the pages: filled for the page being read and the ones before. Not a score. */
@Composable
private fun PageDots(count: Int, current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.clearAndSetSemantics {}) {
        repeat(count) { i ->
            Box(Modifier.size(12.dp).background(if (i <= current) AksharColors.Primary else AksharColors.SurfaceBorder, CircleShape))
        }
    }
}

/**
 * Line centres (pixels, by line index) as 0 for the first line to 1 for the last, for the eye
 * tracker. Empty (evenly spaced lines) unless every line was measured.
 */
internal fun lineFractions(centres: Map<Int, Float>, n: Int): List<Float> {
    if (n < 2 || (0 until n).any { it !in centres }) return emptyList()
    val first = centres.getValue(0)
    val span = centres.getValue(n - 1) - first
    if (span <= 0f) return emptyList()
    return List(n) { ((centres.getValue(it) - first) / span).coerceIn(0f, 1f) }
}

@Composable
private fun ParentSummary(rhythm: ReadingRhythm?, expectedLines: Int, paragraphs: Int) {
    AksharCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Silent reading summary", style = AksharType.TitleMd, color = AksharColors.TextPrimary)
            if (rhythm == null) {
                Text("No reading was recorded this time.", style = AksharType.BodyMd, color = AksharColors.TextPrimary)
            } else {
                Text(rhythm.summary(expectedLines, paragraphs), style = AksharType.BodyMd, color = AksharColors.TextPrimary)
                if (rhythm.enoughData && !rhythm.lineLevel) {
                    Text(
                        "Lines followed: ${rhythm.linesFollowed.coerceAtMost(expectedLines)} of $expectedLines · Looked back: ${rhythm.reReads} · Long pauses: ${rhythm.longPauses}",
                        style = AksharType.LabelMd, color = AksharColors.TextSecondary,
                    )
                }
                rhythm.whereNote()?.let { Text(it, style = AksharType.LabelMd, color = AksharColors.TextSecondary) }
                if (!rhythm.lineLevel) Text("Reading time: about ${(rhythm.durationMs + 500) / 1000} seconds", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }
            Text(
                if (rhythm?.lineLevel == true) "This is not a diagnosis. Ollie notices reading time and when the eyes leave the page. A phone camera can't tell which word the eyes are on, so looking back at words is not counted. The camera picture is never saved."
                else "This is not a diagnosis. Ollie notices pauses and looking back, about a word at a time at best; it does not track each letter. The camera picture is never saved.",
                style = AksharType.LabelMd, color = AksharColors.TextSecondary,
            )
        }
    }
}

/** Developer dot test: each page's score against the dot's known path. */
@Composable
private fun DotTestSummary(lines: List<String>) {
    AksharCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Gaze check results", style = AksharType.TitleMd, color = AksharColors.TextPrimary)
            if (lines.isEmpty()) Text("No pages were recorded.", style = AksharType.BodyMd, color = AksharColors.TextPrimary)
            lines.forEach { Text(it, style = AksharType.LabelMd, color = AksharColors.TextSecondary) }
            Text("Save or copy the trace and send it to the team: it holds numbers only, no pictures.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
        }
    }
}

/** Numbers for the developer log, formatted alone so the text around them can hold any character. */
private fun f2(v: Float) = String.format(java.util.Locale.US, "%.2f", v)
private fun f3(v: Float) = String.format(java.util.Locale.US, "%.3f", v)
