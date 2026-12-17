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

private enum class Phase { INTRO, LOOK_LEFT, LOOK_RIGHT, READING, DONE, GATE, SUMMARY }

/** Short passages from the Stitch design; 3 lines each. */
private val HINDI = listOf("सुबह का समय था।", "बच्चे स्कूल जा रहे थे।", "अध्यापक ने किताब खोली।")
private val ENGLISH = listOf("It was early in the morning.", "The children walked to school.", "The teacher opened the book.")

private const val LOOK_MS = 2_500L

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
        detail = "Everything stays on this phone. Nothing is recorded or saved.",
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
    val left = remember { mutableListOf<GazeSample>() }
    val right = remember { mutableListOf<GazeSample>() }
    var analyzer by remember { mutableStateOf<GazeSweepAnalyzer?>(null) }
    var rhythm by remember { mutableStateOf<ReadingRhythm?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val lines = if (hindi) HINDI else ENGLISH

    LaunchedEffect(tracker) {
        tracker.samples.collect { s ->
            when (phase) {
                Phase.LOOK_LEFT -> left += s
                Phase.LOOK_RIGHT -> right += s
                Phase.READING -> analyzer?.add(s)
                else -> Unit
            }
        }
    }
    // Calibration: Ollie sits at the left end, then the right end of the text. No countdown shown.
    LaunchedEffect(phase) {
        when (phase) {
            Phase.LOOK_LEFT -> { delay(LOOK_MS); phase = Phase.LOOK_RIGHT }
            Phase.LOOK_RIGHT -> {
                delay(LOOK_MS)
                val cal = GazeCalibration.from(left.drop(5), right.drop(5))
                tries++
                if (cal == null && tries < 2) {
                    note = "Let's look at Ollie once more together."
                    left.clear(); right.clear()
                    phase = Phase.LOOK_LEFT
                } else {
                    note = null
                    // Without a calibration we still let the child read; the summary says the eyes weren't clear.
                    analyzer = GazeSweepAnalyzer(cal ?: GazeCalibration(0f, 1f))
                    if (cal == null) DevLog.w("ui", "silent reading: calibration skipped, reading without gaze map")
                    phase = Phase.READING
                }
            }
            else -> Unit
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
                        left.clear(); right.clear(); tries = 0
                        phase = Phase.LOOK_LEFT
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
            PillBadge("Camera Processed On-Device • Not Saved", icon = Icons.Filled.Lock)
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
                Phase.LOOK_LEFT, Phase.LOOK_RIGHT -> {
                    Text("Look at Ollie", style = AksharType.TitleMd, color = AksharColors.TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    AksharCard(Modifier.fillMaxWidth()) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = if (phase == Phase.LOOK_LEFT) Alignment.CenterStart else Alignment.CenterEnd) {
                            Ollie(56.dp)
                        }
                    }
                }
                Phase.READING -> {
                    AksharCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            lines.forEach { Text(it, style = AksharType.ReadingWord, color = AksharColors.TextPrimary, modifier = Modifier.fillMaxWidth()) }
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
                Text("Reading time: about ${(rhythm.durationMs + 500) / 1000} seconds", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }
            Text(
                "This is not a diagnosis. It is a rough guide from the front camera. Camera processed on-device, nothing saved.",
                style = AksharType.LabelMd, color = AksharColors.TextSecondary,
            )
        }
    }
}
