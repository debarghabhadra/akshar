package com.aksharlens.ui.practise.trace

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.Outcome
import com.aksharlens.data.progress.Signals
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.data.progress.recordAll
import com.aksharlens.ui.components.IconAction
import com.aksharlens.ui.components.IconActionRow
import com.aksharlens.ui.components.CenteredSquare
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.practise.CountPracticeTime
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.theme.rememberReducedMotion
import com.aksharlens.ui.guide.guideTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import com.aksharlens.ui.components.OllieMood

/**
 * Letter Trace, Duolingo style (English a–z). The letter is drawn from its strokes as a thick
 * track on notebook lines, and the finger is checked against that same track, so what the
 * child sees is what counts. One stroke at a time, in three rounds:
 *  1. guided: start dot, dotted path and arrow for the current stroke only;
 *  2. start dot only;
 *  3. from memory: just the notebook lines.
 * Only the current stroke animates, once and briefly; "Show me" replays the whole letter.
 */
@Composable
fun LetterTraceScreen(graph: AppGraph, onBack: () -> Unit) {
    AksharScreen { LetterTraceContent(graph, onBack, lesson = null) }
}

/** One letter inside a "Today with Ollie" lesson: no set chips or letter strip; Continue reports how it went. */
data class TraceLesson(val card: TraceCard, val easier: Boolean, val onFinish: (Outcome) -> Unit)

private const val GUIDED = 0
private const val DOT_ONLY = 1
private const val MEMORY = 2

@Composable
fun LetterTraceContent(graph: AppGraph, onBack: () -> Unit, lesson: TraceLesson?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Hindi letters come from Stroke Studio's export when it is bundled, otherwise from
    // assets/trace/letters.json (with the matras and capitals). A set shows only when it has letters.
    // The files are read off the main thread, once per process (CT-13); the page shows when ready.
    val ready by androidx.compose.runtime.produceState(TraceCards.loaded) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            TraceCards.loadAll(
                { runCatching { context.assets.open(HindiStrokes.ASSET).bufferedReader().use { it.readText() } }.getOrNull() },
                { runCatching { context.assets.open(TraceLetterData.ASSET).bufferedReader().use { it.readText() } }.getOrNull() },
            )
        }
        value = true
    }
    if (!ready) {
        Box(modifier.fillMaxSize())
        return
    }
    LetterTraceBody(graph, onBack, lesson, modifier)
}

@Composable
private fun LetterTraceBody(graph: AppGraph, onBack: () -> Unit, lesson: TraceLesson?, modifier: Modifier) {
    val areaTpl = com.aksharlens.ui.components.tr("Tracing area for {0}")
    val context = LocalContext.current
    // Which library group is being traced; for matras also the letter they sit on.
    var group by remember { mutableStateOf(TraceLibrary.startGroup(com.aksharlens.data.settings.LocalSettings.get(context).appLanguage.value)) }
    var base by remember { mutableStateOf<String?>(null) }
    var libraryOpen by remember { mutableStateOf(false) }
    val sessions = remember { mutableMapOf<Pair<TraceGroup, String?>, TraceSession>() }
    val session = if (lesson != null) remember(lesson.card) { TraceSession(listOf(lesson.card)) }
    else sessions.getOrPut(group to base) { TraceSession(TraceLibrary.cards(group, base).ifEmpty { TraceCards.mixedUp }) }
    var cardIndex by remember(group, base) { mutableIntStateOf(session.index) }
    var stars by remember(group, base) { mutableIntStateOf(session.finishedCount) }
    val card = session.cards[cardIndex]
    val key: Any = if (lesson != null) lesson.card else Triple(group, base, cardIndex)
    // A child who needed help last time gets the two easier rounds only.
    val rounds = if (lesson?.easier == true) 2 else 3

    val view = LocalView.current
    val chime = rememberStrokeChime()
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()

    var done by remember(key) { mutableStateOf(session.isDone(cardIndex)) }
    var round by remember(key) { mutableIntStateOf(if (done) rounds - 1 else GUIDED) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    val follower = remember(key, round, attempt) { StrokeFollower(card.strokes, tolerances = card.tolerances) }
    // From memory: the child writes the whole letter freely; $P judges it against the other letters.
    val memoryCheck = remember(card) { MemoryCheck(card.strokes, TraceCards.neighbours(card)) }
    val memInk = remember(key, round, attempt) { mutableListOf<List<GuidePoint>>() }
    var strokeNow by remember(follower) { mutableIntStateOf(0) }
    var roundCheer by remember(key) { mutableStateOf<String?>(null) }
    var hint by remember(key) { mutableStateOf<String?>(null) }
    var showDot by remember(key, round) { mutableStateOf(round != MEMORY) }
    var redraw by remember { mutableIntStateOf(0) }
    val live = remember(key) { mutableListOf<Offset>() }

    // What we remember about this card for the skill memory (never shown to the child).
    val memory = remember { SkillMemory.get(context) }
    var hints by remember(key) { mutableIntStateOf(0) }
    var replays by remember(key) { mutableIntStateOf(0) }
    var onSamples by remember(key) { mutableIntStateOf(0) }
    var offSamples by remember(key) { mutableIntStateOf(0) }
    var recorded by remember(key) { mutableStateOf(false) }
    var lastOutcome by remember(key) { mutableStateOf<Outcome?>(null) }
    fun saveToMemory(completed: Boolean) {
        if (recorded || onSamples + offSamples < 5) return
        recorded = true
        val total = (onSamples + offSamples).coerceAtLeast(1)
        val coverage = if (completed) 1f else (round + follower.coverage) / rounds
        val signals = Signals.trace(card.letter, card.lang, completed, hints + follower.retries, replays, offSamples / total.toFloat(), coverage)
        lastOutcome = signals.first().outcome
        // Only curriculum letters go into the skill memory (a–z and the Hindi letters). Capitals,
        // matra syllables and other juktakhor are traced for practice only, so lessons never pick them.
        if (!TraceCards.feedsSkillMemory(card)) return
        // In a lesson, tag the try so the lesson chooser can credit tracing when it helped.
        memory.recordAll(if (lesson != null) signals.map { it.copy(activity = com.aksharlens.data.progress.Activity.TRACE) } else signals)
    }
    DisposableEffect(key) { onDispose { saveToMemory(completed = false) } }
    if (lesson == null) CountPracticeTime()

    fun speak() = graph.speaker.speak(card.sound, card.lang)
    LaunchedEffect(key) {
        delay(250)
        speak()
    }

    // The current stroke's pen demo: once, short, guided round only.
    val strokeDemo = remember(key) { Animatable(1f) }
    var strokeDemoOn by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, round, strokeNow, attempt) {
        if (reduced || done || round != GUIDED || strokeNow >= card.strokes.size) return@LaunchedEffect
        val len = TraceDemo.prefix(card.strokes[strokeNow].points, 1f).let { pts ->
            pts.zipWithNext { a, b -> kotlin.math.hypot(b.x - a.x, b.y - a.y) }.sum()
        }
        strokeDemoOn = true
        try {
            strokeDemo.snapTo(0f)
            delay(300)
            strokeDemo.animateTo(1f, tween((len * 1300).toInt().coerceIn(350, 900), easing = FastOutSlowInEasing))
        } finally {
            strokeDemoOn = false
        }
    }

    // "Show me": the whole letter, stroke by stroke, then the child tries again.
    val fullDemo = remember(key) { Animatable(0f) }
    var fullDemoOn by remember(key) { mutableStateOf(false) }
    fun showMe() {
        if (fullDemoOn) return
        replays++
        hint = null
        follower.reset()
        strokeNow = 0
        live.clear()
        memInk.clear()
        speak()
        if (reduced) {
            if (round == MEMORY) showDot = true
            redraw++
            return
        }
        scope.launch {
            fullDemoOn = true
            try {
                fullDemo.snapTo(0f)
                for (i in card.strokes.indices) {
                    fullDemo.animateTo(i + 1f, tween(TraceDemo.STROKE_MS, easing = LinearEasing))
                    delay(TraceDemo.REST_MS.toLong())
                }
            } finally {
                fullDemoOn = false
                redraw++
            }
        }
    }

    // A finished round: a short cheer, then the next round (or the letter is done).
    fun roundDone() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        hint = null
        if (round + 1 >= rounds) {
            done = true
            session.markDone()
            stars = session.finishedCount
            speak()
            saveToMemory(completed = true)
            DevLog.i("ui", "letter trace done: ${card.letter}")
        } else {
            roundCheer = if (round == GUIDED) "Nice! Now start at the dot." else "Lovely! Now from memory."
        }
    }
    LaunchedEffect(roundCheer) {
        if (roundCheer == null) return@LaunchedEffect
        delay(900)
        round++
        roundCheer = null
    }

    Column(
        // Bounded height, no scroll: the tracing area shrinks so the buttons always show.
        modifier.fillMaxWidth().then(if (lesson == null) Modifier.fillMaxSize() else Modifier),
        verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (lesson == null) {
            TopBar("Letter Trace", onBack)
            // One pill under the title shows the letter; tapping it opens the letter library.
            LetterPill(card.letter) { libraryOpen = true }
            if (libraryOpen) {
                LetterLibrary(
                    current = card,
                    currentGroup = group,
                    currentBase = base,
                    onPick = { g, b, i ->
                        group = g
                        base = b
                        val sn = sessions.getOrPut(g to b) { TraceSession(TraceLibrary.cards(g, b)) }
                        sn.goTo(i)
                        cardIndex = sn.index
                        libraryOpen = false
                    },
                    onClose = { libraryOpen = false },
                )
            }
        }

        // Where the child is: three small dots (not a score) and one short instruction.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundDots(rounds, if (done) rounds else round)
            Text(
                when {
                    done -> "All done!"
                    roundCheer != null -> roundCheer!!
                    fullDemoOn -> "Watch Ollie's pen"
                    round == GUIDED -> "Follow the arrow"
                    round == DOT_ONLY -> "Start at the green dot"
                    else -> "Now write it from memory"
                },
                style = AksharType.TitleSm, color = AksharColors.TextPrimary,
            )
        }

        // The tracing area sits in the middle of the space that is left, with even room above and below.
        CenteredSquare(
            if (lesson == null) 0.9f else 0.8f,
            Modifier
                .clip(Shapes.Lg)
                .background(AksharColors.Surface)
                .border(2.dp, if (done) AksharColors.SageGreen else AksharColors.Primary, Shapes.Lg)
                .semantics { contentDescription = areaTpl.replace("{0}", card.letter) }
                .pointerInput(follower) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (fullDemoOn || done || roundCheer != null) {
                            down.consume()
                            waitForUpOrCancellation()
                            return@awaitEachGesture
                        }
                        if (strokeDemoOn) scope.launch { strokeDemo.snapTo(1f) }
                        val side = min(size.width, size.height).toFloat()
                        val ox = (size.width - side) / 2f
                        val oy = (size.height - side) / 2f
                        if (round == MEMORY) {
                            // Free writing: keep the ink, check the whole letter after each lift.
                            val stroke = mutableListOf<Offset>(down.position)
                            live.clear(); live += down.position
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                stroke += change.position; live += change.position
                                onSamples++
                                change.consume()
                                redraw++
                            }
                            live.clear()
                            memInk += stroke.map { GuidePoint((it.x - ox) / side, (it.y - oy) / side) }
                            when (memoryCheck.check(memInk)) {
                                MemoryCheck.Result.MATCH -> { chime(); roundDone() }
                                MemoryCheck.Result.TRY_AGAIN -> {
                                    offSamples += 5
                                    hints++
                                    memInk.clear()
                                    hint = "Let's write it again together. Tap the play button to watch first."
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                MemoryCheck.Result.KEEP_GOING -> Unit
                            }
                            redraw++
                            return@awaitEachGesture
                        }
                        var anyOn = false
                        fun handle(fb: StrokeFollower.Feedback) {
                            if (fb.onPath) { onSamples++; anyOn = true } else offSamples++
                            if (fb.tick) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            if (fb.scribble || fb.shapeMiss) {
                                // Never "wrong": the line clears gently and Ollie offers to go again.
                                hint = "Let's try that line again together."
                                showDot = true
                                DevLog.i("ui", "trace ${card.letter}: line cleared (${if (fb.scribble) "ink off the line" else "shape"})")
                                live.clear()
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            if (fb.strokeDone) {
                                strokeNow = follower.strokeIndex
                                hint = null
                                chime()
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                            if (fb.letterDone) roundDone()
                            redraw++
                        }
                        live.clear()
                        live += down.position
                        handle(follower.down((down.position.x - ox) / side, (down.position.y - oy) / side))
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            live += change.position
                            val fb = follower.move((change.position.x - ox) / side, (change.position.y - oy) / side)
                            handle(fb)
                            change.consume()
                            if (follower.isComplete) break
                            // A cleared line waits for the finger to come back to the dot.
                            if (fb.scribble || fb.shapeMiss) { follower.up(); break }
                        }
                        follower.up().let { if (it.strokeDone) handle(it) }
                        live.clear()
                        redraw++
                        if (!anyOn && !follower.isComplete && hint == null) {
                            if (hint == null) hints++
                            hint = "Let's start at the green dot together."
                            showDot = true
                        }
                    }
                },
        ) {
            val lineSoft = AksharColors.SurfaceBorder
            val lineMain = AksharColors.TextSecondary.copy(alpha = 0.35f)
            val track = AksharColors.SurfaceBorder
            val fill = if (done) AksharColors.SageGreen else AksharColors.Primary
            val guide = AksharColors.Secondary
            val pen = AksharColors.Secondary
            val start = AksharColors.SageGreen
            val dot = AksharColors.Surface
            val liveColor = AksharColors.TextSecondary.copy(alpha = 0.4f)
            Canvas(Modifier.guideTarget(com.aksharlens.ui.guide.TARGET_TRACE_CANVAS).fillMaxSize()) {
                check(redraw >= 0) // read so the canvas redraws on each finger sample
                val side = min(size.width, size.height)
                val ox = (size.width - side) / 2f
                val oy = (size.height - side) / 2f
                fun map(p: GuidePoint) = Offset(ox + p.x * side, oy + p.y * side)
                // Hindi letters are drawn from their exact printed outline (Stroke Studio).
                val outline = if (card.outline.isNotEmpty()) outlinePath(card.outline, ::map) else null
                val tw = side * (card.strokeWidth?.coerceIn(0.05f, 0.14f) ?: 0.11f)

                when (val l = card.lines) {
                    TraceLines.Notebook -> drawNotebookLines(ox, oy, side, lineSoft, lineMain)
                    is TraceLines.Hindi -> drawHindiLines(ox, oy, side, l, lineSoft, lineMain)
                }

                val showTrack = round != MEMORY || done || roundCheer != null
                if (showTrack) {
                    if (outline != null) drawPath(outline, track)
                    else card.strokes.forEach { drawPolyline(it.points.map(::map), track, tw * TraceInk.GUIDE) }
                }

                // What the child has filled so far, snapped to clean ink.
                val filled = if (done || roundCheer != null) card.strokes.map { it.points }
                else card.strokes.mapIndexedNotNull { i, st ->
                    val f = follower.fractionOf(i)
                    if (f > 0f) TraceDemo.prefix(st.points, f) else null
                }
                val pieces = card.pieces
                if (outline != null && (done || roundCheer != null)) {
                    // A finished letter fills its whole printed shape, tails and all.
                    drawPath(outline, fill)
                } else if (outline != null && pieces.size == card.strokes.size && pieces.all { it.isNotEmpty() }) {
                    // Each stroke owns its exact piece of the printed letter: a finished stroke fills
                    // its whole piece, the current one fills its piece as far as the finger has come.
                    card.strokes.forEachIndexed { i, st ->
                        val f = follower.fractionOf(i)
                        if (f >= 1f) outlinePath(pieces[i], ::map).let { pp ->
                            drawPath(pp, fill)
                            drawPath(pp, fill, style = Stroke(width = 1.dp.toPx())) // hides seams between pieces
                        }
                        else if (f > 0f) clipPath(outlinePath(pieces[i], ::map)) {
                            drawPolyline(TraceDemo.prefix(st.points, f).map(::map), fill, tw * 3f)
                        }
                    }
                } else if (outline != null) {
                    // Wide ink, clipped to the letter, so the fill takes the exact printed shape.
                    clipPath(outline) { filled.forEach { drawPolyline(it.map(::map), fill, tw * 2.2f) } }
                } else {
                    // The ink stays thin, the same while tracing and once the letter is done.
                    filled.forEach { drawPolyline(it.map(::map), fill, tw * TraceInk.TRACING) }
                }
                // From memory: the child's own writing stays on the page until it is checked.
                if (round == MEMORY && !done && roundCheer == null) {
                    memInk.forEach { st -> drawPolyline(st.map(::map), fill.copy(alpha = 0.8f), tw * TraceInk.TRACING) }
                }

                if (fullDemoOn) {
                    TraceDemo.visible(card.strokes, fullDemo.value).forEach { drawPolyline(it.map(::map), pen.copy(alpha = 0.85f), tw * TraceInk.TRACING) }
                    TraceDemo.penAt(card.strokes, fullDemo.value)?.let { drawPen(map(it), tw, pen, dot) }
                    return@Canvas
                }
                if (done || roundCheer != null) return@Canvas

                val i = follower.strokeIndex
                val current = card.strokes.getOrNull(i)
                if (current != null && round == GUIDED) {
                    // Dotted path and arrow for the rest of the current stroke only.
                    val from = follower.fractionOf(i)
                    val pts = current.points.map(::map)
                    val rest = TraceDemo.prefix(current.points.reversed(), 1f - from).reversed().map(::map)
                    if (StrokeLen.of(pts) > tw * 0.6f) {
                        drawPolyline(rest, guide, 3.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 7.dp.toPx())))
                        drawArrowHead(pts, guide, 3.dp.toPx())
                    }
                    if (strokeDemoOn) {
                        val part = TraceDemo.prefix(current.points, strokeDemo.value)
                        drawPolyline(part.map(::map), pen.copy(alpha = 0.5f), tw * TraceInk.TRACING)
                        drawPen(map(part.last()), tw, pen, dot)
                    }
                }
                if (showDot && !strokeDemoOn) follower.anchor()?.let { a ->
                    drawCircle(start, tw * 0.62f, map(a))
                    drawCircle(dot, tw * 0.22f, map(a))
                }
                if (live.size > 1) drawPolyline(live.toList(), liveColor, 3.dp.toPx())
            }
        }

        // Ollie's line has a row of its own, always the same height, so nothing jumps when it changes.
        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
            when {
                done -> OllieSays("You traced it! Listen: ${card.sound}", Modifier.fillMaxWidth(), ollieSize = 48.dp, mood = OllieMood.Joyful)
                hint != null -> OllieSays(hint!!, Modifier.fillMaxWidth(), ollieSize = 48.dp, mood = OllieMood.Idea)
                card.lookalike != null && round == GUIDED -> LookalikeRow(card)
            }
        }

        // Small picture buttons instead of four text buttons: watch, hear, start again, next.
        IconActionRow {
            IconAction(Icons.Filled.PlayArrow, "Show me", { showMe() })
            IconAction(Icons.AutoMirrored.Filled.VolumeUp, "Hear sound", { speak() })
            IconAction(Icons.Filled.Refresh, "Start again", {
                done = false
                round = GUIDED
                roundCheer = null
                hint = null
                attempt++
                live.clear()
                redraw++
            })
            if (lesson != null) {
                IconAction(if (done) Icons.AutoMirrored.Filled.ArrowForward else Icons.Filled.SkipNext, if (done) "Continue" else "Skip for now", {
                    saveToMemory(completed = done)
                    lesson.onFinish(lastOutcome ?: if (done) Outcome.EASY else Outcome.HELPED)
                }, highlight = done)
            } else {
                IconAction(Icons.AutoMirrored.Filled.ArrowForward, "Next letter", {
                    if (session.index < session.cards.size - 1) {
                        session.next()
                        cardIndex = session.index
                    } else {
                        // Last letter of the group: on to the next group (matras: the next letter's).
                        val (g, b) = TraceLibrary.nextGroup(group, base)
                        val sn = sessions.getOrPut(g to b) { TraceSession(TraceLibrary.cards(g, b)) }
                        sn.goTo(0)
                        group = g
                        base = b
                        cardIndex = 0
                    }
                }, highlight = done)
            }
        }
        Box(Modifier.padding(bottom = 12.dp))
    }
}

private object StrokeLen {
    fun of(pts: List<Offset>): Float = pts.zipWithNext { a, b -> (b - a).getDistance() }.sum()
}

/** Three small dots for the three rounds: filled when finished. Not a score, never a timer. */
@Composable
private fun RoundDots(rounds: Int, finished: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.semantics { contentDescription = "Round ${min(finished + 1, rounds)} of $rounds" }) {
        repeat(rounds) { i ->
            Box(
                Modifier.size(10.dp).clip(CircleShape)
                    .background(if (i < finished) AksharColors.Primary else AksharColors.Surface)
                    .border(1.5.dp, if (i <= finished) AksharColors.Primary else AksharColors.SurfaceBorder, CircleShape),
            )
        }
    }
}

/** The letter next to its look-alike, both drawn from strokes, with a short tip. */
@Composable
private fun LookalikeRow(card: TraceCard) {
    val other = card.lookalike ?: return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MiniLetter(card.letter, AksharColors.Primary)
        Text("vs", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
        MiniLetter(other, AksharColors.TextSecondary.copy(alpha = 0.5f))
        Text(lookalikeTip(card.letter), style = AksharType.BodyMd, color = AksharColors.TextPrimary, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MiniLetter(letter: String, color: Color) {
    val letterLabel = com.aksharlens.ui.components.tr("Letter {0}").replace("{0}", letter)
    val strokes = TracePaths.forLetter(letter)
    Box(
        Modifier.size(52.dp).clip(Shapes.Default).background(AksharColors.Surface)
            .border(1.dp, AksharColors.SurfaceBorder, Shapes.Default)
            .semantics { contentDescription = letterLabel },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension
            strokes.forEach { st -> drawPolyline(st.points.map { Offset(it.x * s, it.y * s) }, color, s * 0.1f) }
        }
    }
}

/** A short, kind tip that tells the two look-alikes apart. */
internal fun lookalikeTip(letter: String): String = when (letter) {
    "b" -> "b: line first, then the tummy."
    "d" -> "d: tummy first, then the line."
    "p" -> "p: line goes down, tummy on the right."
    "q" -> "q: tummy on the left, line goes down."
    "m" -> "m has two bumps on top."
    "w" -> "w has two dips at the bottom."
    "n" -> "n has one bump on top."
    "u" -> "u is a cup, open at the top."
    else -> "Look closely at the shape."
}

/** Notebook lines: top and baseline solid, the middle line dashed, the tail line faint. */
private fun DrawScope.drawNotebookLines(ox: Float, oy: Float, side: Float, soft: Color, main: Color) {
    val x0 = ox + side * 0.06f
    val x1 = ox + side * 0.94f
    val w = 1.5.dp.toPx()
    fun y(v: Float) = oy + v * side
    drawLine(soft, Offset(x0, y(TracePaths.TOP)), Offset(x1, y(TracePaths.TOP)), strokeWidth = w)
    drawLine(soft, Offset(x0, y(TracePaths.MID)), Offset(x1, y(TracePaths.MID)), strokeWidth = w,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
    drawLine(main, Offset(x0, y(TracePaths.BASE)), Offset(x1, y(TracePaths.BASE)), strokeWidth = w * 1.3f)
    drawLine(soft, Offset(x0, y(TracePaths.DROP) - w), Offset(x1, y(TracePaths.DROP) - w), strokeWidth = w,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx())))
}

private fun DrawScope.drawPolyline(pts: List<Offset>, color: Color, width: Float, effect: PathEffect? = null) {
    if (pts.isEmpty()) return
    if (pts.size == 1 || StrokeLen.of(pts) < width * 0.2f) {
        drawCircle(color, width / 2f, pts.first())
        return
    }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (k in 1 until pts.size) lineTo(pts[k].x, pts[k].y)
    }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect))
}

private fun DrawScope.drawPen(at: Offset, tw: Float, pen: Color, inner: Color) {
    drawCircle(pen, tw * 0.5f, at)
    drawCircle(inner, tw * 0.18f, at)
}

private fun DrawScope.drawArrowHead(pts: List<Offset>, color: Color, width: Float) {
    if (pts.size < 2) return
    val head = pts.last()
    // Use a point a little way back so the arrow follows the curve's end direction.
    var k = pts.size - 2
    while (k > 0 && (head - pts[k]).getDistance() < 12.dp.toPx()) k--
    val d = head - pts[k]
    val len = d.getDistance()
    if (len < 1f) return
    val u = Offset(d.x / len, d.y / len)
    val n = Offset(-u.y, u.x)
    val a = 11.dp.toPx()
    drawLine(color, head, head - u * a + n * (a * 0.6f), strokeWidth = width, cap = StrokeCap.Round)
    drawLine(color, head, head - u * a - n * (a * 0.6f), strokeWidth = width, cap = StrokeCap.Round)
}

/** The printed letter as one path (rings, even-odd fill). */
private fun outlinePath(rings: List<List<GuidePoint>>, map: (GuidePoint) -> Offset): Path = Path().apply {
    fillType = PathFillType.EvenOdd
    rings.forEach { ring ->
        val first = map(ring[0])
        moveTo(first.x, first.y)
        for (k in 1 until ring.size) map(ring[k]).let { lineTo(it.x, it.y) }
        close()
    }
}

/** Hindi lines: the headline (shirorekha) solid and soft, the base line a little stronger. */
private fun DrawScope.drawHindiLines(ox: Float, oy: Float, side: Float, l: TraceLines.Hindi, soft: Color, main: Color) {
    val x0 = ox + side * 0.06f
    val x1 = ox + side * 0.94f
    val w = 1.5.dp.toPx()
    drawLine(soft, Offset(x0, oy + l.headline * side), Offset(x1, oy + l.headline * side), strokeWidth = w,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
    drawLine(main, Offset(x0, oy + l.base * side), Offset(x1, oy + l.base * side), strokeWidth = w * 1.3f)
}

/** How thick the ink is (the child's, and Show me's), as a share of the grey guide's width. */
internal object TraceInk {
    /** As thick as the grey guide, so the ink fills the track; the same while tracing and once done. */
    const val TRACING = 0.6f

    /**
     * The grey guide is drawn at this share of the letter's stroke width, a little thinner so
     * letters read clearly. Only the drawing: where the finger counts (the band) is unchanged.
     */
    const val GUIDE = 0.6f
}
