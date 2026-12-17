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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.delay

private enum class Phase { INTRO, LOOK, READING, DONE, GATE, SUMMARY }

/** Short passages from the Stitch design; 3 lines each. */
private val HINDI = listOf("सुबह का समय था।", "बच्चे स्कूल जा रहे थे।", "अध्यापक ने किताब खोली।")
private val ENGLISH = listOf("It was early in the morning.", "The children walked to school.", "The teacher opened the book.")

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
    var tries by remember { mutableIntStateOf(0) }
    var look by remember { mutableIntStateOf(0) }
    var lookStart by remember { mutableStateOf(0L) }
    val looks = remember { mutableMapOf<GazeCalibration.Target, MutableList<MutableList<GazeSample>>>() }
    var currentLine by remember { mutableIntStateOf(0) }
    var analyzer by remember { mutableStateOf<GazeSweepAnalyzer?>(null) }
    var rhythm by remember { mutableStateOf<ReadingRhythm?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val lines = if (hindi) HINDI else ENGLISH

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
                    currentLine = a.currentLine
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
            analyzer = GazeSweepAnalyzer(cal, lineTexts = lines)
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
                                lines.size, it.linesFollowed, it.reReads, it.longPauses, it.enoughData,
                            ).let { m.recordAll(it) }
                        }
                        phase = Phase.DONE
                    }, Modifier.fillMaxWidth())
                    Phase.DONE -> {
                        AksharButton("Read again", { phase = Phase.INTRO }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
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
                        ChoiceChip("हिंदी", hindi, { hindi = true })
                        ChoiceChip("English", !hindi, { hindi = false })
                    }
                    Text(
                        "Hold the phone at arm's length, in good light. First, look at Ollie when he moves.",
                        style = AksharType.BodyMd, color = AksharColors.TextSecondary,
                    )
                }
                Phase.LOOK -> {
                    Text("Look at Ollie", style = AksharType.TitleMd, color = AksharColors.TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    // Ollie sits where the text will be: line ends, middle, top line, bottom line.
                    val t = LOOKS[look.coerceAtMost(LOOKS.size - 1)]
                    AksharCard(Modifier.fillMaxWidth()) {
                        Box(
                            Modifier.fillMaxWidth().height(200.dp),
                            contentAlignment = BiasAlignment(horizontalBias = t.x * 2f - 1f, verticalBias = t.y * 2f - 1f),
                        ) {
                            Ollie(48.dp)
                        }
                    }
                }
                Phase.READING -> {
                    AksharCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            // Guided reading: the line the child is on gets a soft band.
                            lines.forEachIndexed { i, l ->
                                Text(
                                    l,
                                    style = AksharType.ReadingWord,
                                    color = AksharColors.TextPrimary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (i == currentLine) AksharColors.PrimarySoft else Color.Transparent, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    Text(
                        "No need to speak—just read with your eyes at your own pace.",
                        style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )
                }
                Phase.DONE -> OllieSays("Lovely quiet reading!")
                Phase.SUMMARY -> ParentSummary(rhythm, lines.size)
                Phase.GATE -> Unit
            }
        }
    }
}

@Composable
private fun ParentSummary(rhythm: ReadingRhythm?, expectedLines: Int) {
    AksharCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Silent reading summary", style = AksharType.TitleMd, color = AksharColors.TextPrimary)
            if (rhythm == null) {
                Text("No reading was recorded this time.", style = AksharType.BodyMd, color = AksharColors.TextPrimary)
            } else {
                Text(rhythm.summary(expectedLines), style = AksharType.BodyMd, color = AksharColors.TextPrimary)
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
