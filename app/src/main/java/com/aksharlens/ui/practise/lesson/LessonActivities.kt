package com.aksharlens.ui.practise.lesson

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.Evidence
import com.aksharlens.data.progress.Lookalikes
import com.aksharlens.data.progress.Outcome
import com.aksharlens.data.progress.SkillId
import com.aksharlens.data.progress.SkillKind
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import kotlin.random.Random
import com.aksharlens.ui.components.OllieMood
import com.aksharlens.ui.components.WordPieceRows

/**
 * What a finished step reports back: how it went, any extra skill to remember, and what the
 * learning model should know about the try (time to first pick, replays, number of choices).
 */
data class StepResult(
    val outcome: Outcome,
    val detail: String? = null,
    val extra: List<Pair<SkillId, Outcome>> = emptyList(),
    val evidence: Evidence = Evidence.NONE,
)

/**
 * Pick-one activity used by Spot the letter, Hear and find, Matra match, First sound and Rhyme.
 * Child-safe: there is no red and no "wrong". After a pick that is not the target, Ollie names
 * what was picked, gently shows the target, and the child taps it to go on.
 * [hear] is what the speaker says (the target, or the whole word); [prompt] is shown big, e.g. a
 * word with a gap ("_ed"). Time to the first pick is measured silently, never shown.
 */
@Composable
fun PickOne(
    graph: AppGraph,
    title: String,
    say: String,
    target: String,
    options: List<String>,
    lang: Lang,
    hearFirst: Boolean,
    tip: String?,
    modifier: Modifier = Modifier,
    hear: String = target,
    prompt: String? = null,
    onDone: (StepResult) -> Unit,
) {
    val hearItAgain = com.aksharlens.ui.components.tr("Hear it again"); val gapLabel = com.aksharlens.ui.components.tr("Word with a gap"); val choiceLabel = com.aksharlens.ui.components.tr("Choice {0}")
    val view = LocalView.current
    var firstPick by remember(target, options) { mutableStateOf<String?>(null) }
    var found by remember(target, options) { mutableStateOf(false) }
    var replays by remember(target, options) { mutableIntStateOf(0) }
    val shownAt = remember(target, options) { System.currentTimeMillis() }
    var firstPickMs by remember(target, options) { mutableStateOf<Long?>(null) }
    fun hear() = graph.speaker.speak(hear, lang)
    LaunchedEffect(target, options) { if (hearFirst) hear() }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.StackGap), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = AksharType.HeadlineMd, color = AksharColors.TextPrimary, textAlign = TextAlign.Center)
        // The word with a gap sits beside the speaker, so the no-scroll layout keeps its height.
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.GridGap), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(72.dp).clip(Shapes.Full).background(AksharColors.PrimarySoft)
                    .clickable(role = Role.Button) { replays++; hear() }
                    .semantics { contentDescription = hearItAgain },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = AksharColors.Primary, modifier = Modifier.size(36.dp)) }
            prompt?.let {
                Text(
                    it,
                    style = (if (lang == Lang.HINDI) AksharType.DisplayReading else AksharType.HeadlineLg).copy(fontSize = 44.sp),
                    color = AksharColors.TextPrimary,
                    modifier = Modifier.semantics { contentDescription = gapLabel },
                )
            }
        }
        tip?.let { OllieSays(it, Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = OllieMood.Idea) }

        options.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.GridGap), modifier = Modifier.fillMaxWidth()) {
                row.forEach { opt ->
                    val isTarget = opt == target
                    val showTarget = firstPick != null && !found && isTarget
                    val picked = opt == firstPick
                    Box(
                        Modifier.weight(1f).height(104.dp).clip(Shapes.Lg)
                            .background(
                                when {
                                    found && isTarget -> AksharColors.PrimarySoft
                                    picked && !isTarget -> AksharColors.Background
                                    else -> AksharColors.Surface
                                },
                            )
                            .border(
                                when { showTarget || (found && isTarget) -> 3.dp; else -> 1.dp },
                                when {
                                    found && isTarget -> AksharColors.SageGreen
                                    showTarget -> AksharColors.Secondary
                                    else -> AksharColors.SurfaceBorder
                                },
                                Shapes.Lg,
                            )
                            .clickable(enabled = !found, role = Role.Button) {
                                if (firstPick == null) { firstPick = opt; firstPickMs = System.currentTimeMillis() - shownAt }
                                if (isTarget) {
                                    found = true
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    graph.speaker.speak(target, lang)
                                } else {
                                    graph.speaker.speak(opt, lang)
                                }
                            }
                            .semantics { contentDescription = choiceLabel.replace("{0}", opt) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(opt, style = (if (lang == Lang.HINDI) AksharType.DisplayReading else AksharType.HeadlineLg).copy(fontSize = 44.sp), color = AksharColors.TextPrimary)
                        if (found && isTarget) Icon(Icons.Filled.Check, null, tint = AksharColors.SageGreen, modifier = Modifier.align(Alignment.TopEnd).size(28.dp))
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }

        val fp = firstPick
        // Ollie's words and the button sit at the bottom, near the thumb.
        Spacer(Modifier.weight(1f))
        when {
            found && fp == target -> OllieSays("Yes! That's $target. $say", Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = OllieMood.Joyful)
            found -> OllieSays("There it is: $target. You found it!", Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = OllieMood.Joyful)
            fp != null -> OllieSays("That one is $fp. Let's find $target together, look for the amber box.", Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = OllieMood.Wink)
        }
        if (found) {
            AksharButton("Continue", {
                val ev = Evidence(responseMs = firstPickMs, replays = replays, hints = if (tip != null) 1 else 0, choices = options.size)
                val outcome = when {
                    fp != target -> Outcome.STRUGGLED
                    replays >= 2 -> Outcome.HELPED
                    replays == 1 || ev.slow -> Outcome.OK
                    else -> Outcome.EASY
                }
                val extra = if (fp != null && fp != target && Lookalikes.map[target] == fp)
                    listOf(SkillId(SkillKind.LOOKALIKE, Lookalikes.pairKey(target, fp), lang) to Outcome.STRUGGLED) else emptyList()
                onDone(StepResult(outcome, if (fp != null && fp != target) "picked $fp for $target" else null, extra, ev))
            }, Modifier.fillMaxWidth())
        }
    }
}

/**
 * Build the word: tap the pieces in order (Hindi syllables, English letters). A piece out of
 * order is just spoken; nothing turns red. Easier: the first piece is already placed.
 */
@Composable
fun BuildWord(graph: AppGraph, word: String, lang: Lang, easier: Boolean, modifier: Modifier = Modifier, onDone: (StepResult) -> Unit) {
    val partsLabel = com.aksharlens.ui.components.tr("Hear the word in parts"); val pieceLabel = com.aksharlens.ui.components.tr("Piece {0}")
    val pieces = remember(word) {
        val split = if (lang == Lang.HINDI) graph.wordDecoder.decode(word).syllables.map { it.text } else word.map { it.toString() }
        split.filter { it.isNotBlank() }.ifEmpty { listOf(word) }
    }
    val tiles = remember(word) { pieces.withIndex().shuffled(Random(word.hashCode())) }
    val syllables = remember(word) { if (lang == Lang.HINDI) pieces else graph.wordDecoder.decode(word).syllables.map { it.text } }
    val placed = remember(word) { mutableStateListOf<Int>().apply { if (easier && pieces.size > 1) add(0) } }
    var misses by remember(word) { mutableIntStateOf(0) }
    val done = placed.size == pieces.size
    LaunchedEffect(word) {
        graph.speaker.speak(word, lang)
        if (easier && lang == Lang.HINDI) graph.speaker.speakParts(pieces, lang)
    }
    LaunchedEffect(done) { if (done) graph.speaker.speak(word, lang) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.StackGap), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Build the word", style = AksharType.HeadlineMd, color = AksharColors.TextPrimary)
        Box(
            Modifier.size(64.dp).clip(Shapes.Full).background(AksharColors.PrimarySoft)
                .clickable(role = Role.Button) { graph.speaker.speakParts(pieces, lang) }
                .semantics { contentDescription = partsLabel },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = AksharColors.Primary, modifier = Modifier.size(32.dp)) }
        // Answer row.
        // A long word wraps onto two rows at a syllable break, so no slot runs off the screen.
        WordPieceRows(pieces, syllables, maxBox = 64.dp, gap = 8.dp) { i, sz ->
            run {
                val shown = i < placed.size
                Box(
                    Modifier.size(width = sz, height = sz + 8.dp).clip(Shapes.Sm)
                        .background(if (shown) AksharColors.PrimarySoft else AksharColors.Surface)
                        .border(if (shown) 2.dp else 1.dp, if (shown) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Sm),
                    contentAlignment = Alignment.Center,
                ) { if (shown) Text(pieces[placed[i]], style = if (lang == Lang.HINDI) AksharType.ReadingWord else AksharType.HeadlineLg, color = AksharColors.TextPrimary) }
            }
        }
        // Tiles to tap.
        tiles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (i, text) ->
                    val used = placed.contains(i)
                    Box(
                        Modifier.size(width = 72.dp, height = 72.dp).clip(Shapes.Sm)
                            .background(if (used) AksharColors.Background else AksharColors.SecondarySoft)
                            .border(1.dp, AksharColors.SurfaceBorder, Shapes.Sm)
                            .clickable(enabled = !used && !done, role = Role.Button) {
                                // A repeated piece (पा in पापा, o in book): either copy fills the next slot.
                                val next = BuildWordOrder.nextSlot(pieces, placed, i)
                                if (next != null) placed.add(next) else { misses++; graph.speaker.speak(text, lang) }
                            }
                            .semantics { contentDescription = pieceLabel.replace("{0}", text) },
                        contentAlignment = Alignment.Center,
                    ) { if (!used) Text(text, style = if (lang == Lang.HINDI) AksharType.ReadingWord else AksharType.HeadlineLg, color = AksharColors.TextPrimary) }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (done) {
            OllieSays("You built $word!", Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = OllieMood.Joyful)
            AksharButton("Continue", {
                val outcome = when { misses == 0 && !easier -> Outcome.EASY; misses <= 1 -> Outcome.OK; else -> Outcome.HELPED }
                onDone(StepResult(outcome, if (misses > 0) "needed $misses extra taps" else null))
            }, Modifier.fillMaxWidth())
        } else if (misses > 0) {
            OllieSays("Listen to the parts again, then tap the next one.", Modifier.fillMaxWidth(), ollieSize = 44.dp, mood = OllieMood.Listening)
        }
        if (!done) AksharButton("Skip for now", { onDone(StepResult(Outcome.HELPED, "skipped")) }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
    }
}

/** Build the word's order rule, kept apart so it is tested without a phone. */
object BuildWordOrder {
    /**
     * The tile to place when the child taps tile [tapped] (an index into [pieces]), or null when
     * it is not the next piece. A tile counts when its text is the next piece's text, so either
     * copy of a repeated piece fits. [placed] holds the tiles already placed, in slot order.
     */
    fun nextSlot(pieces: List<String>, placed: List<Int>, tapped: Int): Int? {
        val slot = placed.size
        if (slot >= pieces.size || tapped in placed) return null
        return if (pieces[tapped] == pieces[slot]) tapped else null
    }
}
