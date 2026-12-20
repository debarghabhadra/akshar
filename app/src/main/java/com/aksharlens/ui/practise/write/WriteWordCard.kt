package com.aksharlens.ui.practise.write

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.SkipNext
import com.aksharlens.ui.components.IconAction
import com.aksharlens.ui.components.IconActionRow
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.Outcome
import com.aksharlens.data.progress.Signal
import com.aksharlens.data.progress.Signals
import com.aksharlens.data.progress.WordCheck
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.FlexSquare
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import kotlinx.coroutines.launch
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.components.OllieMood
import com.aksharlens.ui.components.WordPieceRows

/** What one Write-what-you-hear word gave: how it went and the skill signals to remember. */
data class WriteResult(val outcome: Outcome, val check: WordCheck?, val signals: List<Signal>)

/**
 * Write what you hear (plan W7): Ollie says [word], the child writes it one letter (English) or
 * one akshara (Hindi) at a time on a big pad. The on-device recogniser reads each box; Ollie then
 * writes the word neatly underneath. Matching letters get a soft sage tick; nothing is marked as
 * a mistake. No timers: the child moves on with "Next letter".
 *
 * With [retryUntilRight], a word that is not right yet asks the child to try again, as many times
 * as they like, or to go on to the next word ([WordTries]).
 */
@Composable
fun WriteWordCard(
    graph: AppGraph, word: String, lang: Lang, easier: Boolean, modifier: Modifier = Modifier,
    retryUntilRight: Boolean = false, onDone: (WriteResult) -> Unit,
) {
    val padTpl = com.aksharlens.ui.components.tr("Writing pad, box {0} of {1}")
    val hearAgainLabel = com.aksharlens.ui.components.tr("Hear the word again")
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val view = LocalView.current
    val hindi = lang == Lang.HINDI
    val units = remember(word) {
        val u = if (hindi) graph.wordDecoder.decode(word).syllables.map { it.text }.filter { it.isNotBlank() } else WriteCandidates.englishUnits(word)
        u.ifEmpty { listOf(word) }
    }
    // Where a long word may break onto a second row (Hindi pieces are syllables already).
    val syllables = remember(word) { if (hindi) units else graph.wordDecoder.decode(word).syllables.map { it.text } }
    val boxes = remember(word) { mutableStateListOf<List<List<Pt>>>() }
    val current = remember(word) { mutableStateListOf<List<Pt>>() }
    var redraw by remember(word) { mutableIntStateOf(0) }
    var padSize by remember { mutableStateOf(1f to 1f) }
    var replays by remember(word) { mutableIntStateOf(0) }
    var recognizer by remember(word) { mutableStateOf<HandwritingRecognizer?>(null) }
    var result by remember(word) { mutableStateOf<Triple<List<String?>, WordCheck, List<Signal>>?>(null) }

    // Just the word, once. The speaker button says it again when the child asks.
    fun hear() = graph.speaker.speak(word, lang)
    LaunchedEffect(word) {
        hear()
        recognizer = runCatching { WritingModels.recognizer(context, lang, units) }.getOrNull()
    }

    // Hindi: the offline reader cannot tell aksharas apart reliably (tested on real writing,
    // 2026-12-15), so the child compares their writing with Ollie's and says if it matches.
    var selfCheck by remember(word) { mutableStateOf(false) }
    // Hindi with [retryUntilRight]: the child said theirs does not match yet.
    var hindiMiss by remember(word) { mutableStateOf(false) }
    val tries = remember(word) { WordTries() }

    /** Clears the boxes so the child can write the word again, and says it once more. */
    fun tryAgain(notRight: WriteResult) {
        tries.tryAgain(notRight)
        boxes.clear()
        current.clear()
        result = null
        selfCheck = false
        hindiMiss = false
        DevLog.i("ui", "write what you hear: try ${tries.tries}")
        hear()
    }

    fun finish() {
        val rec = recognizer
        if (rec == null) {
            // Still getting Ollie's letters ready: wait for them rather than read nothing.
            scope.launch {
                recognizer = runCatching { WritingModels.recognizer(context, lang, units) }.getOrNull()
                when {
                    recognizer != null -> finish()
                    // Hindi still works without Ollie's letters, as before: the child compares.
                    hindi -> { selfCheck = true; hear() }
                    else -> DevLog.w("ui", "write what you hear: letters not ready")
                }
            }
            return
        }
        val hindiReader = if (hindi && units.all { HindiAkshara.split(it) != null }) HindiLetterReader.get(context) else null
        if (hindiReader != null) {
            // Every akshara is one the trained Hindi reader knows: read each box, as in English.
            val read = boxes.mapIndexed { i, strokes ->
                if (strokes.isEmpty()) null else {
                    val (b, m) = hindiReader.probabilities(strokes)
                    val r = HindiAkshara.decide(b, m, units[i])
                    val tb = b.indices.sortedByDescending { b[it] }.take(2).joinToString(" ") { "${HindiAkshara.BASES.getOrElse(it) { "#" }} %.2f".format(b[it]) }
                    val tm = m.indices.sortedByDescending { m[it] }.take(2).joinToString(" ") { "${HindiAkshara.MATRAS[it].ifEmpty { "-" }} %.2f".format(m[it]) }
                    DevLog.i("ui", "write top ${units[i]}: $tb | $tm -> ${r ?: "?"}")
                    r
                }
            }
            val check = WriteReading.check(word, units, units.indices.map { !boxes.getOrNull(it).isNullOrEmpty() }, read)
            val signals = Signals.writing(listOf(check), dictation = true)
            DevLog.i("ui", "write what you hear: ${units.size} boxes, Hindi reader, ${check.status}")
            boxes.forEachIndexed { i, strokes -> if (strokes.isNotEmpty()) DevLog.i("ui", "write ink ${units.getOrNull(i)} ${padSize.first.toInt()}x${padSize.second.toInt()}: ${InkLog.encodeInBox(strokes, padSize.first, padSize.second)}") }
            result = Triple(read, check, signals)
            hear()
            return
        }
        if (hindi) {
            // Ollie can't tell aksharas apart reliably, but can tell a scribble from writing:
            // only real writing goes on to "Does yours look the same?".
            val unclear = WriteReading.hindiUnclear(rec, units, boxes.toList())
            DevLog.i("ui", "write what you hear: ${units.size} boxes, ${unclear.size} unclear, Hindi self check")
            if (unclear.isEmpty()) selfCheck = true
            else result = Triple(units.indices.map { if (it in unclear) null else units[it] }, WordCheck(word, "", WordCheck.Status.UNREADABLE), emptyList())
            hear()
            return
        }
        // English: the trained letter readers (picture + path) when bundled; else the old matcher.
        val reader = LetterReader.get(context)
        val probs = arrayOfNulls<FloatArray>(boxes.size)
        val results = boxes.mapIndexed { i, strokes ->
            when {
                strokes.isEmpty() -> null
                reader != null -> reader.read(strokes, units.getOrNull(i)).also { probs[i] = it.second }.first
                else -> rec.recognise(strokes, null, units.getOrNull(i))
            }
        }
        val read: List<String?> = results.map { r -> r?.takeIf { it.sure }?.best }
        // Learn this child's handwriting only from letters read clearly as the one they meant.
        val ink = WritingModels.personal(context)
        if (reader == null) boxes.forEachIndexed { i, strokes ->
            val r = results.getOrNull(i)
            if (r != null && r.clear && r.best == units.getOrNull(i)) ink.add(units[i], strokes)
        }
        WritingModels.save(context)
        val unsure = boxes.indices.count { boxes[it].isNotEmpty() && read.getOrNull(it) == null }
        // An empty box is a letter left out; a box Ollie can't read is not counted as right.
        val check = WriteReading.check(word, units, units.indices.map { !boxes.getOrNull(it).isNullOrEmpty() }, read)
        val signals = Signals.writing(listOf(check), dictation = true)
        DevLog.i("ui", "write what you hear: ${units.size} boxes, $unsure not sure, ${check.status}")
        // What each box was read as, so a report from the phone shows why a letter didn't count.
        DevLog.i("ui", "write what you hear: " + results.mapIndexed { i, r -> "${units.getOrNull(i)}=" + (r?.let { "${it.best}${if (it.sure) "" else "?"} %.2f/${it.second} %.2f".format(it.bestScore, it.secondScore) } ?: "-") }.joinToString(" "))
        // The ink itself, small and rounded (no picture), so real handwriting can be checked later.
        probs.forEachIndexed { i, p -> if (p != null) DevLog.i("ui", "write top ${units.getOrNull(i)}: " + LetterDecision.CLASSES.indices.sortedByDescending { p[it] }.take(3).joinToString(" ") { "${LetterDecision.CLASSES[it]} %.2f".format(p[it]) }) }
        boxes.forEachIndexed { i, strokes -> if (strokes.isNotEmpty()) DevLog.i("ui", "write ink ${units.getOrNull(i)} ${padSize.first.toInt()}x${padSize.second.toInt()}: ${InkLog.encodeInBox(strokes, padSize.first, padSize.second)}") }
        result = Triple(read, check, signals)
        hear()
    }

    // [modifier] must give a bounded height (the pad shrinks to fit so the buttons stay on screen).
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.StackGap), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Write what you hear", style = AksharType.HeadlineMd, color = AksharColors.TextPrimary)
        Box(
            Modifier.size(64.dp).clip(Shapes.Full).background(AksharColors.PrimarySoft)
                .clickable(role = Role.Button) { replays++; hear() }
                .semantics { contentDescription = hearAgainLabel },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = AksharColors.Primary, modifier = Modifier.size(32.dp)) }

        // The child's boxes so far (small), then Ollie's neat version once done.
        // A long word wraps onto two rows at a syllable break, so no box runs off the screen.
        WordPieceRows(units, syllables) { i, sz ->
            val active = result == null && !selfCheck && i == boxes.size
            Box(
                Modifier.size(sz).clip(Shapes.Sm)
                    .background(AksharColors.Surface)
                    .border(if (active) 2.dp else 1.dp, if (active) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Sm),
            ) { boxes.getOrNull(i)?.let { InkView(it, Modifier.fillMaxSize()) } }
        }
        val done = result
        if (selfCheck) {
            WordPieceRows(units, syllables) { i, sz ->
                Box(Modifier.size(width = sz, height = sz + 12.dp), contentAlignment = Alignment.Center) {
                    Text(units[i], style = AksharType.ReadingWord, color = AksharColors.TextPrimary, textAlign = TextAlign.Center)
                }
            }
            if (hindiMiss) {
                OllieSays("That's okay! Look at how Ollie writes $word, then let's try once more.", Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = OllieMood.Wink)
                val notQuite = WriteResult(Outcome.HELPED, null, emptyList())
                Spacer(Modifier.weight(1f))
                AksharButton("Try again", { tryAgain(notQuite) }, Modifier.fillMaxWidth())
                AksharButton("Next word", { onDone(tries.next(notQuite)) }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
            } else {
                OllieSays("This is how Ollie writes $word. Does yours look the same?", Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = OllieMood.Curious)
                Spacer(Modifier.weight(1f))
                AksharButton("Yes, it matches", {
                    val check = WordCheck(word, word, WordCheck.Status.SAME)
                    onDone(tries.right(WriteResult(if (replays == 0 && !easier) Outcome.OK else Outcome.HELPED, check, Signals.writing(listOf(check), dictation = true))))
                }, Modifier.fillMaxWidth())
                AksharButton("Not quite", {
                    if (retryUntilRight) hindiMiss = true
                    else onDone(WriteResult(Outcome.HELPED, null, emptyList()))
                }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
            }
        } else if (done != null) {
            val (read, check, signals) = done
            val same = check.status == WordCheck.Status.SAME
            val unreadable = check.status == WordCheck.Status.UNREADABLE
            // A clear, gentle answer first: "You got it!" or "Almost!" (never "wrong").
            PillBadge(
                when { same -> "You got it!"; unreadable -> "Let's look together"; else -> "Almost!" },
                icon = if (same) Icons.Filled.Check else null,
                container = if (same) AksharColors.SageGreen.copy(alpha = 0.15f) else AksharColors.SecondarySoft,
                content = if (same) AksharColors.SageGreen else AksharColors.OnSecondarySoft,
            )
            WordPieceRows(units, syllables) { i, sz ->
                run {
                    val u = units[i]
                    val r = read.getOrNull(i)
                    // Unreadable: mark the boxes Ollie couldn't read (Hindi: [read] holds only those as null).
                    val differs = boxes.getOrNull(i).isNullOrEmpty() || (r != null && r != u) || (unreadable && r == null)
                    Column(Modifier.size(width = sz, height = sz + 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            u, style = if (hindi) AksharType.ReadingWord else AksharType.HeadlineLg,
                            color = if (differs) AksharColors.SoftCoral else AksharColors.TextPrimary, textAlign = TextAlign.Center,
                        )
                        when {
                            differs -> Box(Modifier.size(width = 22.dp, height = 4.dp).clip(Shapes.Full).background(AksharColors.SoftCoral))
                            !unreadable -> Icon(Icons.Filled.Check, com.aksharlens.ui.components.tr("Matches"), tint = AksharColors.SageGreen, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            val firstDiff = units.indices.firstOrNull { i -> boxes.getOrNull(i).isNullOrEmpty() || (read.getOrNull(i) != null && read[i] != units[i]) }
            val firstUnclear = units.indices.firstOrNull { i -> !boxes.getOrNull(i).isNullOrEmpty() && read.getOrNull(i) == null }
            OllieSays(
                when {
                    same -> "You wrote $word! Lovely."
                    unreadable && firstUnclear != null -> "Ollie couldn't read the ${units[firstUnclear]} clearly. This is how Ollie writes $word."
                    unreadable -> "Ollie couldn't read it clearly. This is how Ollie writes $word."
                    firstDiff != null && boxes.getOrNull(firstDiff).isNullOrEmpty() -> "So close! Don't forget the ${units[firstDiff]}."
                    firstDiff != null -> "So close! Look at the ${units[firstDiff]} in $word."
                    else -> "So close! This is how Ollie writes $word."
                } + if (retryUntilRight && !same) " Let's try once more!" else "",
                Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = if (same) OllieMood.Joyful else OllieMood.Wink,
            )
            val outcome = when {
                same && replays == 0 && !easier -> Outcome.EASY
                same -> Outcome.OK
                else -> Outcome.HELPED
            }
            val thisTry = WriteResult(outcome, check, signals)
            // Buttons at the bottom, one under the other, full width.
            Spacer(Modifier.weight(1f))
            if (retryUntilRight && !same) {
                AksharButton("Try again", { tryAgain(thisTry) }, Modifier.fillMaxWidth())
                AksharButton("Next word", { onDone(tries.next(thisTry)) }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
            } else {
                AksharButton("Continue", { onDone(tries.right(thisTry)) }, Modifier.fillMaxWidth())
            }
        } else {
            val unit = units.getOrNull(boxes.size)
            // The writing pad for the current box.
            FlexSquare(
                0.8f,
                Modifier.clip(Shapes.Md)
                    .background(AksharColors.Surface)
                    .border(2.dp, AksharColors.SurfaceBorder, Shapes.Md)
                    .semantics { contentDescription = padTpl.replace("{0}", "${boxes.size + 1}").replace("{1}", "${units.size}") }
                    .onSizeChanged { padSize = it.width.toFloat() to it.height.toFloat() }
                    .pointerInput(word) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val stroke = mutableListOf(Pt(down.position.x, down.position.y))
                            current += stroke.toList()
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                stroke += Pt(change.position.x, change.position.y)
                                current[current.lastIndex] = stroke.toList()
                                change.consume()
                            }
                            redraw++
                        }
                    },
            ) {
                if (easier && boxes.isEmpty() && unit != null) {
                    Text(unit, style = if (hindi) AksharType.DisplayReading.copy(fontSize = 120.sp, lineHeight = 140.sp) else AksharType.TraceLetter, color = AksharColors.SurfaceBorder)
                }
                check(redraw >= 0)
                InkView(current.toList(), Modifier.fillMaxSize(), width = 10f, fit = false)
            }
            // One row of small picture buttons (no text to read): back, clear, skip, next.
            IconActionRow {
                IconAction(Icons.AutoMirrored.Filled.Undo, "Back one letter", {
                    current.clear()
                    current.addAll(boxes.removeAt(boxes.lastIndex))
                }, enabled = boxes.isNotEmpty())
                IconAction(Icons.Filled.CleaningServices, "Clear", { current.clear() })
                IconAction(Icons.Filled.SkipNext, "Skip for now", { onDone(tries.next()) })
                val last = boxes.size == units.size - 1
                IconAction(if (last) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward, if (last) "Done" else "Next letter", {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    boxes += current.toList()
                    current.clear()
                    if (boxes.size >= units.size) finish()
                }, highlight = current.isNotEmpty())
            }
        }
    }
}

/** Draws strokes; [fit] scales them into the box (small previews), else draws them as touched. */
@Composable
private fun InkView(strokes: List<List<Pt>>, modifier: Modifier, width: Float = 4f, fit: Boolean = true) {
    Canvas(modifier) {
        val all = strokes.flatten()
        if (all.isEmpty()) return@Canvas
        val (sx, sy, s) = if (fit) {
            val x0 = all.minOf { it.x }
            val y0 = all.minOf { it.y }
            val w = (all.maxOf { it.x } - x0).coerceAtLeast(1f)
            val h = (all.maxOf { it.y } - y0).coerceAtLeast(1f)
            val scale = minOf(size.width * 0.75f / w, size.height * 0.75f / h)
            Triple(size.width / 2f - (x0 + w / 2f) * scale, size.height / 2f - (y0 + h / 2f) * scale, scale)
        } else Triple(0f, 0f, 1f)
        for (st in strokes) {
            if (st.size == 1) {
                drawCircle(AksharColors.TextPrimary, width / 2f, Offset(sx + st[0].x * s, sy + st[0].y * s))
                continue
            }
            val path = androidx.compose.ui.graphics.Path()
            st.forEachIndexed { i, p -> if (i == 0) path.moveTo(sx + p.x * s, sy + p.y * s) else path.lineTo(sx + p.x * s, sy + p.y * s) }
            drawPath(path, AksharColors.TextPrimary, style = Stroke(width, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}
