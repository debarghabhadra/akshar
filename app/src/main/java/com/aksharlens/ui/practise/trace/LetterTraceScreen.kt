package com.aksharlens.ui.practise.trace

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.ChoiceChip
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.StepProgress
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.theme.rememberReducedMotion
import com.aksharlens.data.progress.Signals
import com.aksharlens.data.progress.Outcome
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.data.progress.recordAll
import com.aksharlens.ui.practise.CountPracticeTime
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Stitch "practise_letter_trace": every English and Hindi letter. Each card first shows Ollie's
 * pen writing the letter stroke by stroke ("watch me"), then the child traces it with gentle
 * haptics and sound. Letters children often mix up show their look-alike muted beside them.
 */
@Composable
fun LetterTraceScreen(graph: AppGraph, onBack: () -> Unit) {
    AksharScreen { LetterTraceContent(graph, onBack, lesson = null) }
}

/** One letter inside a "Today with Ollie" lesson: no set chips or letter strip; Continue reports how it went. */
data class TraceLesson(val card: TraceCard, val easier: Boolean, val onFinish: (Outcome) -> Unit)

@Composable
fun LetterTraceContent(graph: AppGraph, onBack: () -> Unit, lesson: TraceLesson?) {
    var set by remember { mutableStateOf(TraceSet.MIXED_UP) }
    val sessions = remember { mutableMapOf<TraceSet, TraceSession>() }
    val session = if (lesson != null) remember(lesson.card) { TraceSession(listOf(lesson.card)) }
    else sessions.getOrPut(set) { TraceSession(TraceCards.forSet(set)) }
    var cardIndex by remember(set) { mutableIntStateOf(session.index) }
    var stars by remember(set) { mutableIntStateOf(session.finishedCount) }
    val card = session.cards[cardIndex]
    val key: Any = if (lesson != null) lesson.card else set to cardIndex

    val context = LocalContext.current
    val view = LocalView.current
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val typeface = remember(card.lang) { GlyphRender.typefaceFor(context, card.lang) }
    val glyph = remember(card.letter, typeface) { GlyphRender(card.letter, typeface) }
    val lookalike = remember(card.lookalike, typeface) { card.lookalike?.let { GlyphRender(it, typeface) } }

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val mask = remember(card.letter, boxSize) {
        if (boxSize.width > 0) glyph.mask(boxSize.width.toFloat(), boxSize.height.toFloat()) else null
    }
    val scorer = remember(mask, key) { mask?.let { TraceScorer(it) } }
    val strokes = remember(key) { mutableListOf<MutableList<Offset>>() }
    var redraw by remember { mutableIntStateOf(0) }
    var done by remember(key) { mutableStateOf(session.isDone(cardIndex)) }
    var hint by remember(key) { mutableStateOf<String?>(if (lesson?.easier == true && card.strokes.isNotEmpty()) "Start at the green dot and follow the arrows." else null) }
    var lastOutcome by remember(key) { mutableStateOf<Outcome?>(null) }

    // What we remember about this card for the skill memory (never shown to the child).
    val memory = remember { SkillMemory.get(context) }
    var hints by remember(key) { mutableIntStateOf(0) }
    var replays by remember(key) { mutableIntStateOf(0) }
    var onSamples by remember(key) { mutableIntStateOf(0) }
    var offSamples by remember(key) { mutableIntStateOf(0) }
    var recorded by remember(key) { mutableStateOf(false) }
    fun saveToMemory(completed: Boolean) {
        if (recorded || onSamples + offSamples < 5) return
        recorded = true
        val total = (onSamples + offSamples).coerceAtLeast(1)
        val signals = Signals.trace(card.letter, card.lang, completed, hints, replays, offSamples / total.toFloat(), scorer?.coverage ?: 0f)
        lastOutcome = signals.first().outcome
        memory.recordAll(signals)
    }
    DisposableEffect(key) { onDispose { saveToMemory(completed = false) } }
    if (lesson == null) CountPracticeTime()

    // "Watch me" animation: progress runs 0..strokes (or 0..1 for the outline animation).
    val demoEnd = if (card.strokes.isEmpty()) 1f else card.strokes.size.toFloat()
    val demo = remember(key) { Animatable(0f) }
    var demoRun by remember(key) { mutableIntStateOf(0) }
    var demoPlaying by remember(key) { mutableStateOf(!reduced) }

    fun speak() = graph.speaker.speak(card.sound, card.lang)
    fun skipDemo() {
        demoPlaying = false
        scope.launch { demo.snapTo(demoEnd) }
    }

    LaunchedEffect(key, demoRun, boxSize.width > 0) {
        if (boxSize.width == 0) return@LaunchedEffect
        if (reduced) {
            demo.snapTo(demoEnd)
            demoPlaying = false
            return@LaunchedEffect
        }
        demoPlaying = true
        demo.snapTo(0f)
        delay(250)
        speak()
        try {
            if (card.strokes.isEmpty()) {
                demo.animateTo(1f, tween(TraceDemo.OUTLINE_MS, easing = LinearEasing))
            } else {
                for (i in card.strokes.indices) {
                    demo.animateTo(i + 1f, tween(TraceDemo.STROKE_MS, easing = FastOutSlowInEasing))
                    delay(TraceDemo.REST_MS.toLong())
                }
            }
        } finally {
            demoPlaying = false
        }
    }

    run {
        Column(
            Modifier.fillMaxWidth().then(if (lesson == null) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (lesson == null) TopBar("Letter Trace", onBack) {
                Text("Card ${cardIndex + 1} of ${session.cards.size}", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }
            // Letter sets.
            if (lesson == null) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TraceSet.entries.forEach { s ->
                    ChoiceChip(
                        s.label, s == set, { set = s },
                        style = if (s == TraceSet.HINDI_VOWELS || s == TraceSet.HINDI_CONSONANTS) AksharType.BodyHindi else AksharType.LabelLg,
                    )
                }
            }
            if (lesson == null) {
                LetterStrip(session, cardIndex, stars) { i ->
                    session.goTo(i)
                    cardIndex = session.index
                }
                StepProgress((cardIndex + 1f) / session.cards.size, Modifier.fillMaxWidth())
            }
            card.lookalike?.let { other ->
                PillBadge("${card.letter}  vs  $other", container = AksharColors.SecondarySoft, content = AksharColors.OnSecondarySoft)
            }
            Text(
                if (demoPlaying) "Watch Ollie's pen first" else "Your turn! Trace it with your finger",
                style = AksharType.TitleSm, color = AksharColors.TextPrimary,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.GridGap, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                // Active card: the pen demo plays here, then the child traces here.
                Box(
                    Modifier
                        .then(if (lookalike != null) Modifier.weight(1.4f) else Modifier.fillMaxWidth(0.7f))
                        .aspectRatio(0.72f)
                        .clip(Shapes.Lg)
                        .background(AksharColors.Surface)
                        .border(2.dp, AksharColors.Primary, Shapes.Lg)
                        .onSizeChanged { boxSize = it }
                        .semantics { contentDescription = "Tracing area for ${card.letter}" }
                        .pointerInput(scorer, key) {
                            val s = scorer ?: return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                if (demoPlaying) {
                                    // A touch during the demo skips it; that touch is not traced.
                                    skipDemo()
                                    down.consume()
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }
                                val stroke = mutableListOf<Offset>()
                                strokes += stroke
                                fun handle(p: Offset) {
                                    stroke += p
                                    val fb = s.add(p.x / size.width, p.y / size.height)
                                    if (fb.onLetter) onSamples++ else offSamples++
                                    if (fb.tick) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    if (fb.justCompleted) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        session.markDone()
                                        stars = session.finishedCount
                                        done = true
                                        hint = null
                                        speak()
                                        saveToMemory(completed = true)
                                        DevLog.i("ui", "letter trace done: ${card.letter}")
                                    }
                                    redraw++
                                }
                                handle(down.position)
                                down.consume()
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    handle(change.position)
                                    change.consume()
                                }
                                s.lift()
                                val first = card.strokes.firstOrNull()
                                if (!s.isComplete && first != null && !s.startedNear(first.start) && s.coverage < 0.3f) {
                                    if (hint == null) hints++
                                    hint = "Let's start at the green dot together."
                                }
                            }
                        },
                ) {
                    val textGuide = AksharColors.SurfaceBorder.toArgb()
                    val dots = AksharColors.TextSecondary.toArgb()
                    val trailColor = AksharColors.Primary
                    val penColor = AksharColors.Secondary
                    val guideColor = AksharColors.Secondary
                    val startColor = AksharColors.SageGreen
                    Canvas(Modifier.fillMaxSize()) {
                        check(redraw >= 0) // read so the canvas redraws on each finger sample
                        val w = size.width
                        val h = size.height
                        drawIntoCanvas { c ->
                            glyph.draw(c.nativeCanvas, w, h, glyph.paint(w, h).apply { color = textGuide })
                            glyph.draw(
                                c.nativeCanvas, w, h,
                                glyph.paint(w, h, Paint.Style.STROKE).apply {
                                    color = dots
                                    strokeWidth = 1.5.dp.toPx()
                                    pathEffect = DashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()), 0f)
                                },
                            )
                        }
                        val m = mask ?: return@Canvas
                        val b = m.bounds
                        fun map(p: GuidePoint) = Offset((b[0] + p.x * (b[2] - b[0])) * w, (b[1] + p.y * (b[3] - b[1])) * h)

                        if (demoPlaying) {
                            val progress = demo.value
                            if (card.strokes.isEmpty()) {
                                drawOutlineDemo(glyph.path(w, h), progress, trailColor.toArgb())
                            } else {
                                clipPath(glyph.path(w, h).asComposePath()) {
                                    TraceDemo.visible(card.strokes, progress).forEach { pts ->
                                        val o = pts.map(::map)
                                        for (i in 1 until o.size) drawLine(trailColor, o[i - 1], o[i], strokeWidth = w * 0.11f, cap = StrokeCap.Round)
                                    }
                                }
                                TraceDemo.penAt(card.strokes, progress)?.let { p ->
                                    drawCircle(penColor, w * 0.045f, map(p))
                                    drawCircle(AksharColors.Surface, w * 0.018f, map(p))
                                }
                            }
                            return@Canvas
                        }

                        // Child's trail, only where it lies on the letter.
                        clipPath(glyph.path(w, h).asComposePath()) {
                            strokes.forEach { st ->
                                for (i in 1 until st.size) {
                                    drawLine(trailColor, st[i - 1], st[i], strokeWidth = w * 0.11f, cap = StrokeCap.Round)
                                }
                                if (st.size == 1) drawCircle(trailColor, w * 0.055f, st[0])
                            }
                        }
                        // Stroke-order guides, numbered, mapped to the letter's box.
                        if (!done) {
                            card.strokes.forEachIndexed { i, st ->
                                val pts = st.points.map(::map)
                                for (k in 1 until pts.size) {
                                    drawLine(guideColor.copy(alpha = 0.8f), pts[k - 1], pts[k], strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
                                }
                                drawArrowHead(pts, guideColor)
                                val r = (if (i == 0) 12 else 10).dp.toPx()
                                drawCircle(if (i == 0) startColor else guideColor, r, pts.first())
                                drawIntoCanvas { c ->
                                    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        color = android.graphics.Color.WHITE; textSize = 13.dp.toPx(); textAlign = Paint.Align.CENTER; isFakeBoldText = true
                                    }
                                    c.nativeCanvas.drawText("${i + 1}", pts.first().x, pts.first().y - (label.ascent() + label.descent()) / 2f, label)
                                }
                            }
                        }
                    }
                }
                // Look-alike card: shown muted, not traced. Only for commonly mixed-up letters.
                if (lookalike != null) {
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.72f)
                            .clip(Shapes.Lg)
                            .background(AksharColors.Surface)
                            .border(1.dp, AksharColors.SurfaceBorder, Shapes.Lg)
                            .semantics { contentDescription = "Look-alike letter ${card.lookalike}" },
                    ) {
                        val muted = AksharColors.TextSecondary.copy(alpha = 0.55f).toArgb()
                        Canvas(Modifier.fillMaxSize()) {
                            drawIntoCanvas { c ->
                                lookalike.draw(c.nativeCanvas, size.width, size.height, lookalike.paint(size.width, size.height).apply { color = muted })
                            }
                        }
                    }
                }
            }

            if (lesson == null) PillBadge("(( )) Haptic Pulse Active", container = AksharColors.PrimarySoft, content = AksharColors.Primary)

            when {
                done -> OllieSays("You traced it! Listen: ${card.sound}", Modifier.fillMaxWidth(), ollieSize = 48.dp)
                hint != null -> OllieSays(hint!!, Modifier.fillMaxWidth(), ollieSize = 48.dp)
                card.lookalike != null && !demoPlaying ->
                    OllieSays(lookalikeTip(card), Modifier.fillMaxWidth(), ollieSize = 48.dp)
            }

            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (lesson == null) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Practice: $stars/${session.cards.size} letters", style = AksharType.LabelLg, color = AksharColors.TextPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.Star, contentDescription = null, tint = if (stars > 0) AksharColors.Secondary else AksharColors.SurfaceBorder, modifier = Modifier.size(18.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AksharButton("Show me", {
                            scorer?.clear()
                            strokes.clear()
                            hint = null
                            if (!demoPlaying) replays++
                            demoRun++
                            redraw++
                        }, Modifier.weight(1f), ButtonStyle.Outlined)
                        AksharButton("Hear Sound", { speak() }, Modifier.weight(1f), ButtonStyle.Outlined)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AksharButton("Clear", {
                            scorer?.clear()
                            strokes.clear()
                            done = false
                            hint = null
                            redraw++
                        }, Modifier.weight(1f), ButtonStyle.Outlined)
                        if (lesson != null) {
                            AksharButton(if (done) "Continue" else "Skip for now", {
                                saveToMemory(completed = done)
                                lesson.onFinish(lastOutcome ?: if (done) Outcome.EASY else Outcome.HELPED)
                            }, Modifier.weight(1f), if (done) ButtonStyle.Amber else ButtonStyle.Outlined)
                        } else AksharButton("Next", {
                            session.next()
                            cardIndex = session.index
                        }, Modifier.weight(1f))
                    }
                }
            }
            Box(Modifier.padding(bottom = 8.dp))
        }
    }
}

/** A short, kind tip that tells the two look-alikes apart. */
private fun lookalikeTip(card: TraceCard): String = when (card.letter) {
    "b" -> "b has its line first, then the tummy."
    "d" -> "d has its tummy first, then the line."
    "p" -> "p goes down below the line, tummy on the right."
    "q" -> "q goes down below the line, tummy on the left."
    "m" -> "m has two bumps on top."
    "w" -> "w has two dips at the bottom."
    "n" -> "n has one bump on top."
    "u" -> "u is a cup, open at the top."
    else -> if (card.lang == Lang.HINDI) "Look closely: ${card.letter} and ${card.lookalike} differ by one small stroke." else "Look closely at the shape."
}

/** Scrollable strip of every letter in the set; finished letters are amber. */
@Composable
private fun LetterStrip(session: TraceSession, current: Int, stars: Int, onPick: (Int) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(current, session) { state.animateScrollToItem((current - 2).coerceAtLeast(0)) }
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        itemsIndexed(session.cards, key = { i, c -> "$i${c.letter}$stars" }) { i, c ->
            val selected = i == current
            val finished = session.isDone(i)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(Shapes.Default)
                    .background(
                        when {
                            selected -> AksharColors.PrimarySoft
                            finished -> AksharColors.SecondarySoft
                            else -> AksharColors.Surface
                        },
                    )
                    .border(if (selected) 2.dp else 1.dp, if (selected) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Default)
                    .clickable { onPick(i) }
                    .semantics { contentDescription = "Letter ${c.letter}" + if (finished) ", traced" else "" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    c.letter,
                    style = if (c.lang == Lang.HINDI) AksharType.BodyHindi.copy(fontSize = 19.sp) else AksharType.TitleSm,
                    color = if (selected) AksharColors.Primary else AksharColors.TextPrimary,
                )
            }
        }
    }
}

private fun DrawScope.drawArrowHead(pts: List<Offset>, color: androidx.compose.ui.graphics.Color) {
    if (pts.size < 2) return
    val tail = pts[pts.size - 2]; val head = pts.last()
    val d = head - tail
    val len = d.getDistance()
    if (len < 1f) return
    val u = Offset(d.x / len, d.y / len)
    val n = Offset(-u.y, u.x)
    val a = 10.dp.toPx()
    val sw = 2.5.dp.toPx()
    drawLine(color, head, head - u * a + n * (a * 0.6f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, head, head - u * a - n * (a * 0.6f), strokeWidth = sw, cap = StrokeCap.Round)
}

/**
 * Outline animation for letters with no stroke guide: the outline draws itself over the
 * first 75 % of the time, then the letter fills in.
 */
private fun DrawScope.drawOutlineDemo(path: Path, progress: Float, color: Int) {
    val contours = mutableListOf<Pair<PathMeasure, Float>>()
    val pm = PathMeasure(path, false)
    do {
        if (pm.length > 0f) contours += PathMeasure().also { it.setPath(Path().also { seg -> pm.getSegment(0f, pm.length, seg, true) }, false) } to pm.length
    } while (pm.nextContour())
    val total = contours.sumOf { it.second.toDouble() }.toFloat()
    val outline = (progress / 0.75f).coerceIn(0f, 1f) * total
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = size.width * 0.025f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    drawIntoCanvas { c ->
        var left = outline
        for ((m, len) in contours) {
            if (left <= 0f) break
            val seg = Path()
            m.getSegment(0f, minOf(left, len), seg, true)
            c.nativeCanvas.drawPath(seg, stroke)
            left -= len
        }
        val fill = ((progress - 0.75f) / 0.25f).coerceIn(0f, 1f)
        if (fill > 0f) {
            c.nativeCanvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; alpha = (fill * 255).toInt() })
        }
    }
}
