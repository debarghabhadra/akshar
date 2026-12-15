package com.aksharlens.ui.practise.trace

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.StepProgress
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing

/** Stitch "practise_letter_trace": trace a confusable letter with gentle haptics and sound. */
@Composable
fun LetterTraceScreen(graph: AppGraph, onBack: () -> Unit) {
    val session = remember { TraceSession() }
    var cardIndex by remember { mutableIntStateOf(0) }
    var stars by remember { mutableIntStateOf(0) }
    val card = session.cards[cardIndex]
    val context = LocalContext.current
    val view = LocalView.current
    val typeface = remember(card.lang) { GlyphRender.typefaceFor(context, card.lang) }
    val glyph = remember(card.letter, typeface) { GlyphRender(card.letter, typeface) }
    val lookalike = remember(card.lookalike, typeface) { GlyphRender(card.lookalike, typeface) }

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val mask = remember(card.letter, boxSize) {
        if (boxSize.width > 0) glyph.mask(boxSize.width.toFloat(), boxSize.height.toFloat()) else null
    }
    val scorer = remember(mask) { mask?.let { TraceScorer(it) } }
    val strokes = remember(cardIndex) { mutableListOf<MutableList<Offset>>() }
    var redraw by remember { mutableIntStateOf(0) }
    var done by remember(cardIndex) { mutableStateOf(session.isDone(cardIndex)) }
    var hint by remember(cardIndex) { mutableStateOf<String?>(null) }

    fun speak() = graph.speaker.speak(card.sound, card.lang)

    AksharScreen {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar("Letter Trace", onBack) {
                Text("Card ${cardIndex + 1} of ${session.cards.size}", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }
            StepProgress((cardIndex + 1f) / session.cards.size, Modifier.fillMaxWidth())
            PillBadge("${card.letter}  vs  ${card.lookalike}", container = AksharColors.SecondarySoft, content = AksharColors.OnSecondarySoft)
            Text("Trace the letter with your finger", style = AksharType.TitleSm, color = AksharColors.TextPrimary)

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.GridGap), modifier = Modifier.fillMaxWidth()) {
                // Active card: the child traces here.
                Box(
                    Modifier
                        .weight(1.4f)
                        .aspectRatio(0.72f)
                        .clip(Shapes.Lg)
                        .background(AksharColors.Surface)
                        .border(2.dp, AksharColors.Primary, Shapes.Lg)
                        .onSizeChanged { boxSize = it }
                        .semantics { contentDescription = "Tracing area for ${card.letter}" }
                        .pointerInput(scorer) {
                            val s = scorer ?: return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val stroke = mutableListOf<Offset>()
                                strokes += stroke
                                fun handle(p: Offset) {
                                    stroke += p
                                    val fb = s.add(p.x / size.width, p.y / size.height)
                                    if (fb.tick) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    if (fb.justCompleted) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        session.markDone()
                                        stars = session.finishedCount
                                        done = true
                                        hint = null
                                        speak()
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
                                if (!s.isComplete && !s.startedNear(card.strokes.first().start) && s.coverage < 0.3f) {
                                    hint = "Let's start at the green dot together."
                                }
                            }
                        },
                ) {
                    val textGuide = AksharColors.SurfaceBorder.toArgb()
                    val dots = AksharColors.TextSecondary.toArgb()
                    val trailColor = AksharColors.Primary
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
                                    strokeWidth = 3f
                                    pathEffect = DashPathEffect(floatArrayOf(6f, 10f), 0f)
                                },
                            )
                        }
                        // Glowing trail, only where it lies on the letter.
                        clipPath(glyph.path(w, h).asComposePath()) {
                            strokes.forEach { st ->
                                for (i in 1 until st.size) {
                                    drawLine(trailColor, st[i - 1], st[i], strokeWidth = w * 0.11f, cap = StrokeCap.Round)
                                }
                                if (st.size == 1) drawCircle(trailColor, w * 0.055f, st[0])
                            }
                        }
                        // Stroke-order guides, numbered, mapped to the letter's box.
                        val m = mask
                        if (m != null && !done) {
                            val b = m.bounds
                            fun map(p: GuidePoint) = Offset((b[0] + p.x * (b[2] - b[0])) * w, (b[1] + p.y * (b[3] - b[1])) * h)
                            card.strokes.forEachIndexed { i, st ->
                                val pts = st.points.map(::map)
                                for (k in 1 until pts.size) {
                                    drawLine(guideColor.copy(alpha = 0.7f), pts[k - 1], pts[k], strokeWidth = 4f, cap = StrokeCap.Round,
                                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                                }
                                val tail = pts[pts.size - 2]; val head = pts.last()
                                val d = head - tail
                                val len = d.getDistance().coerceAtLeast(1f)
                                val u = Offset(d.x / len, d.y / len)
                                val n = Offset(-u.y, u.x)
                                val a = 16f
                                drawLine(guideColor, head, head - u * a + n * (a * 0.6f), strokeWidth = 4f, cap = StrokeCap.Round)
                                drawLine(guideColor, head, head - u * a - n * (a * 0.6f), strokeWidth = 4f, cap = StrokeCap.Round)
                                val r = if (i == 0) 15f else 12f
                                drawCircle(if (i == 0) startColor else guideColor, r, pts.first())
                                drawIntoCanvas { c ->
                                    c.nativeCanvas.drawText(
                                        "${i + 1}", pts.first().x, pts.first().y + 7f,
                                        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 20f; textAlign = Paint.Align.CENTER; isFakeBoldText = true },
                                    )
                                }
                            }
                        }
                    }
                }
                // Look-alike card: shown muted, not traced.
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(0.72f)
                        .clip(Shapes.Lg)
                        .background(AksharColors.Surface)
                        .border(1.dp, AksharColors.SurfaceBorder, Shapes.Lg),
                ) {
                    val muted = AksharColors.TextSecondary.copy(alpha = 0.55f).toArgb()
                    Canvas(Modifier.fillMaxSize()) {
                        drawIntoCanvas { c ->
                            lookalike.draw(c.nativeCanvas, size.width, size.height, lookalike.paint(size.width, size.height).apply { color = muted })
                        }
                    }
                }
            }

            PillBadge("(( )) Haptic Pulse Active", container = AksharColors.PrimarySoft, content = AksharColors.Primary)

            when {
                done -> OllieSays("You traced it! Listen: ${card.sound}", Modifier.fillMaxWidth(), ollieSize = 48.dp)
                hint != null -> OllieSays(hint!!, Modifier.fillMaxWidth(), ollieSize = 48.dp)
            }

            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Practice: $stars/${session.cards.size} letters", style = AksharType.LabelLg, color = AksharColors.TextPrimary, modifier = Modifier.weight(1f))
                        repeat(session.cards.size) { i ->
                            Icon(
                                if (i < stars) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = null,
                                tint = if (i < stars) AksharColors.Secondary else AksharColors.SurfaceBorder,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AksharButton("Hear Sound", { speak() }, Modifier.weight(1f), ButtonStyle.Outlined)
                        AksharButton("Clear", {
                            scorer?.clear()
                            strokes.clear()
                            done = false
                            hint = null
                            redraw++
                        }, Modifier.weight(1f), ButtonStyle.Outlined)
                        AksharButton("Next", {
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
