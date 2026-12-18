package com.aksharlens.ui.practise.silent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Text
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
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
fun SilentReadingScreen(onBack: () -> Unit) {
    CameraPermissionGate(
        onExit = onBack,
        onUseDemo = null,
        title = "Silent Reading Check",
        explainer = "I'd like to use the front camera to follow your eyes while you read.",
        detail = "Everything stays on this phone. The camera picture is never saved.",
    ) { SilentReadingFlow(onBack) }
}

@Composable
private fun SilentReadingFlow(onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val tracker = remember { FaceGazeTracker(context, owner) }
    DisposableEffect(tracker) { onDispose { tracker.close() } }
    com.aksharlens.ui.practise.CountPracticeTime()
    val status by tracker.status.collectAsState()

    var phase by remember { mutableStateOf(Phase.INTRO) }
    var hindi by remember { mutableStateOf(true) }
    // The child never picks a passage: a new one comes up at random each time (PassageRotation).
    val rotationPrefs = remember { context.getSharedPreferences("silent_reading", android.content.Context.MODE_PRIVATE) }
    fun pickPassage(hi: Boolean): Int {
        val key = if (hi) "recent_hi" else "recent_en"
        val count = (if (hi) HINDI_PASSAGES else ENGLISH_PASSAGES).size
        val recent = PassageRotation.decode(rotationPrefs.getString(key, null))
        val next = PassageRotation.next(count, recent)
        rotationPrefs.edit().putString(key, PassageRotation.encode(PassageRotation.remember(recent, next, count))).apply()
        return next
    }
    var passageIdx by remember { mutableIntStateOf(pickPassage(true)) }
    var tries by remember { mutableIntStateOf(0) }
    var look by remember { mutableIntStateOf(0) }
    var lookStart by remember { mutableStateOf(0L) }
    val looks = remember { mutableMapOf<GazeCalibration.Target, MutableList<MutableList<GazeSample>>>() }
    var currentLine by remember { mutableIntStateOf(0) }
    var analyzer by remember { mutableStateOf<GazeSweepAnalyzer?>(null) }
    var rhythm by remember { mutableStateOf<ReadingRhythm?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val passages = if (hindi) HINDI_PASSAGES else ENGLISH_PASSAGES
    val passage = passages[passageIdx.coerceIn(0, passages.size - 1)]
    val lines = passage.lines
    // How the passage is laid out on the calibration card (same layout as the reading card),
    // measured during calibration: each line's text layout and where it sits, and where Ollie's
    // left and right spots are. The eye tracker follows the rows on screen (a long line can wrap).
    val lineLayouts = remember(passage) { HashMap<Int, TextLayoutResult>() }
    val lineOrigins = remember(passage) { HashMap<Int, Offset>() }
    var calBox by remember(passage) { mutableStateOf<Pair<Float, Float>?>(null) }
    val ollieHalfPx = with(LocalDensity.current) { 24.dp.toPx() }
    var rowLine by remember { mutableStateOf<List<Int>>(emptyList()) }
    var expectedLines by remember { mutableIntStateOf(0) }

    LaunchedEffect(tracker) {
        tracker.samples.collect { s ->
            when (phase) {
                Phase.LOOK -> if (s.tMs - lookStart >= SETTLE_MS) {
                    val t = LOOKS[look.coerceAtMost(LOOKS.size - 1)]
                    val reps = looks.getOrPut(t) { mutableListOf() }
                    val rep = look / GazeCalibration.Target.entries.size
                    while (reps.size <= rep) reps += mutableListOf<GazeSample>()
                    reps[rep] += s
                }
                Phase.READING -> analyzer?.let { a ->
                    a.add(s)
                    currentLine = a.displayLine
                }
                else -> Unit
            }
        }
    }
    // Calibration: Ollie visits five spots on the passage card, twice. No countdown is shown.
    LaunchedEffect(phase, look) {
        if (phase != Phase.LOOK) return@LaunchedEffect
        lookStart = android.os.SystemClock.uptimeMillis()
        delay(LOOK_MS)
        if (look < LOOKS.size - 1) {
            look++
            return@LaunchedEffect
        }
        val fit = GazeCalibration.fromFive(looks)
        tries++
        DevLog.i("ui", "silent reading: calibration quality=${fit.cal?.quality?.let { "%.2f".format(it) }} lines=${fit.cal?.hasLines} good=${fit.good}")
        if (!fit.good && tries < 2) {
            // Quality check: a gentle redo, never "wrong".
            note = "Let's look at Ollie once more together."
            looks.clear()
            look = 0
            lookStart = android.os.SystemClock.uptimeMillis()
        } else {
            note = null
            // Without a usable calibration the child still reads; no words are estimated then,
            // and the summary says the eyes weren't clear if the face was hard to see.
            val cal = fit.cal ?: GazeCalibration(0f, 1f, quality = 0f)
            val rows = calBox?.let { (l, r) -> passageRows(lines, lineLayouts, lineOrigins)?.let { trackRows(it, l + ollieHalfPx, r - ollieHalfPx) } }
            analyzer = if (rows != null) {
                GazeSweepAnalyzer(cal, lineTexts = rows.texts, lineY = rows.lineY, lineEnds = rows.lineEnds)
            } else {
                GazeSweepAnalyzer(cal, lineTexts = lines)
            }
            rowLine = rows?.rowLine ?: emptyList()
            expectedLines = rows?.texts?.size ?: lines.size
            DevLog.i("ui", "silent reading: tracking ${expectedLines} rows for ${lines.size} lines")
            currentLine = 0
            phase = Phase.READING
        }
    }

    if (phase == Phase.GATE) {
        ParentGateScreen(onBack = { phase = Phase.DONE }, onUnlocked = { phase = Phase.SUMMARY })
        return
    }

    AksharScreen {
        // Buttons pinned at the bottom; only the reading lines scroll if they are long.
        PinnedActionsColumn(
            top = { TopBar("Silent Reading Check", onBack) },
            actions = {
                when (phase) {
                    Phase.INTRO -> AksharButton("Let's start", {
                        looks.clear(); look = 0; tries = 0
                        phase = Phase.LOOK
                    }, Modifier.fillMaxWidth(), ButtonStyle.Teal, icon = Icons.Filled.Visibility)
                    Phase.READING -> AksharButton("I've finished", {
                        rhythm = analyzer?.result()
                        rhythm?.let {
                            DevLog.i("ui", "silent reading: lines=${it.linesFollowed} reReads=${it.reReads} pauses=${it.longPauses} tracked=${"%.2f".format(it.trackedFraction)}")
                            val m = com.aksharlens.data.progress.SkillMemory.get(context)
                            com.aksharlens.data.progress.Signals.silentReading(
                                if (hindi) com.aksharlens.core.contracts.Lang.HINDI else com.aksharlens.core.contracts.Lang.ENGLISH,
                                expectedLines, it.linesFollowed, it.reReads, it.longPauses, it.enoughData,
                                paragraphs = passage.paragraphs.size,
                            ).let { m.recordAll(it) }
                        }
                        phase = Phase.DONE
                    }, Modifier.fillMaxWidth())
                    Phase.DONE -> {
                        AksharButton("Read again", { passageIdx = pickPassage(hindi); phase = Phase.INTRO }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                        AksharButton("For grown-ups", { phase = Phase.GATE }, Modifier.fillMaxWidth(), ButtonStyle.OutlinedAmber, icon = Icons.Filled.Lock)
                    }
                    Phase.SUMMARY -> AksharButton("Done", { phase = Phase.DONE }, Modifier.fillMaxWidth(), ButtonStyle.Teal)
                    else -> Unit
                }
            },
        ) {
            PillBadge("The camera picture is never saved", icon = Icons.Filled.Lock)
            when (status) {
                GazeStatus.TRACKING -> PillBadge("Eyes tracked comfortably", icon = Icons.Filled.CheckCircle, container = AksharColors.PrimarySoft, content = AksharColors.SageGreen)
                GazeStatus.NO_FACE -> OllieSays("Hold the phone a little further away so I can see your eyes.", ollieSize = 40.dp)
                GazeStatus.UNAVAILABLE -> OllieSays("The front camera isn't free right now. You can still read with me!", ollieSize = 40.dp)
                GazeStatus.STARTING -> Unit
            }
            note?.let { OllieSays(it, ollieSize = 40.dp) }

            when (phase) {
                Phase.INTRO -> {
                    OllieSays("Read these lines with your eyes, quietly. No need to speak!")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("हिंदी", hindi, { if (!hindi) { hindi = true; passageIdx = pickPassage(true) } })
                        ChoiceChip("English", !hindi, { if (hindi) { hindi = false; passageIdx = pickPassage(false) } })
                    }
                    Text(
                        "Hold the phone at arm's length, in good light. First, look at Ollie when he moves.",
                        style = AksharType.BodyMd, color = AksharColors.TextSecondary,
                    )
                }
                Phase.LOOK -> {
                    // Ollie sits where the text will be: line ends, middle, top line, bottom line.
                    // The card holds the passage, unseen, so it has the reading card's exact size
                    // and place; the title goes below so the card doesn't move when reading starts.
                    val t = LOOKS[look.coerceAtMost(LOOKS.size - 1)]
                    AksharCard(Modifier.fillMaxWidth()) {
                        Box(
                            Modifier.fillMaxWidth().onGloballyPositioned { c ->
                                val x = c.positionInRoot().x
                                calBox = x to x + c.size.width
                            },
                        ) {
                            PassageText(
                                passage,
                                highlight = -1,
                                modifier = Modifier.alpha(0f).clearAndSetSemantics {},
                                onLineLayout = { i, layout -> lineLayouts[i] = layout },
                                onLineOrigin = { i, o -> lineOrigins[i] = o },
                            )
                            Box(
                                Modifier.matchParentSize(),
                                contentAlignment = BiasAlignment(horizontalBias = t.x * 2f - 1f, verticalBias = t.y * 2f - 1f),
                            ) {
                                Ollie(48.dp)
                            }
                        }
                    }
                    Text("Look at Ollie", style = AksharType.TitleMd, color = AksharColors.TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Phase.READING -> {
                    AksharCard(Modifier.fillMaxWidth()) {
                        // Guided reading: the line the child is on gets a soft band.
                        // currentLine is a row on screen; the band covers the whole line it belongs to.
                        PassageText(passage, highlight = rowLine.getOrNull(currentLine) ?: currentLine)
                    }
                    Text(
                        "No need to speak—just read with your eyes at your own pace.",
                        style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )
                }
                Phase.DONE -> OllieSays("Lovely quiet reading!")
                Phase.SUMMARY -> ParentSummary(rhythm, expectedLines, passage.paragraphs.size)
                Phase.GATE -> Unit
            }
        }
    }
}

/** The rows on screen of every line, from its text layout and where its text starts; null if any is missing. */
private fun passageRows(lines: List<String>, layouts: Map<Int, TextLayoutResult>, origins: Map<Int, Offset>): List<RowGeom>? {
    val out = ArrayList<RowGeom>()
    for (i in lines.indices) {
        val layout = layouts[i] ?: return null
        val o = origins[i] ?: return null
        for (r in 0 until layout.lineCount) {
            val text = lines[i].substring(layout.getLineStart(r), layout.getLineEnd(r, visibleEnd = true).coerceAtMost(lines[i].length)).trim()
            if (text.isEmpty()) continue
            out += RowGeom(i, text, o.x + layout.getLineRight(r), o.y + (layout.getLineTop(r) + layout.getLineBottom(r)) / 2f)
        }
    }
    return out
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

/** Gap between paragraphs, on top of the usual gap between lines. */
private val PARAGRAPH_GAP = 18.dp

/**
 * The passage, paragraph by paragraph, with the [highlight] line (index into [SilentPassage.lines])
 * on a soft band. Used for reading and, unseen, for calibration, so both have the same layout.
 * [onLineLayout] gets each line's text layout, and [onLineOrigin] where its text starts on screen.
 */
@Composable
private fun PassageText(
    passage: SilentPassage,
    highlight: Int,
    modifier: Modifier = Modifier,
    onLineLayout: ((Int, TextLayoutResult) -> Unit)? = null,
    onLineOrigin: ((Int, Offset) -> Unit)? = null,
) {
    val starts = passage.paragraphStarts
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp + PARAGRAPH_GAP)) {
        passage.paragraphs.forEachIndexed { p, para ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                para.forEachIndexed { j, l ->
                    val i = starts[p] + j
                    Text(
                        l,
                        style = AksharType.ReadingWord,
                        color = AksharColors.TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (i == highlight) AksharColors.PrimarySoft else Color.Transparent, RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .then(
                                if (onLineOrigin == null) Modifier
                                else Modifier.onGloballyPositioned { c -> onLineOrigin(i, c.positionInRoot()) },
                            ),
                        onTextLayout = { layout -> onLineLayout?.invoke(i, layout) },
                    )
                }
            }
        }
    }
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
                if (rhythm.enoughData) {
                    Text(
                        "Lines followed: ${rhythm.linesFollowed.coerceAtMost(expectedLines)} of $expectedLines · Looked back: ${rhythm.reReads} · Long pauses: ${rhythm.longPauses}",
                        style = AksharType.LabelMd, color = AksharColors.TextSecondary,
                    )
                }
                rhythm.whereNote()?.let { Text(it, style = AksharType.LabelMd, color = AksharColors.TextSecondary) }
                Text("Reading time: about ${(rhythm.durationMs + 500) / 1000} seconds", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }
            Text(
                "This is not a diagnosis. Ollie notices pauses and re-reads; it does not track each word. The camera picture is never saved.",
                style = AksharType.LabelMd, color = AksharColors.TextSecondary,
            )
        }
    }
}
