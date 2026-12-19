package com.aksharlens.ui.practise.lesson

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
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
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.LessonPlanner
import com.aksharlens.data.progress.LessonSession
import com.aksharlens.data.progress.LessonStep
import com.aksharlens.data.progress.Lookalikes
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.StepProgress
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.practise.CountPracticeTime
import com.aksharlens.ui.practise.trace.LetterTraceContent
import com.aksharlens.ui.practise.trace.TraceCard
import com.aksharlens.ui.practise.trace.TraceCards
import com.aksharlens.ui.practise.trace.TraceLesson
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.components.OllieMood

/**
 * "Today with Ollie": a short lesson built from the child's skill memory (weak items first,
 * then review, then something new). Steps adapt while it runs. Progress shows steps, never time.
 */
@Composable
fun TodayLessonScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val memory = remember { SkillMemory.get(context) }
    val child by graph.profileRepository.observeChild().collectAsState(initial = null)
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    val langs = child?.languages?.ifEmpty { null } ?: setOf(Lang.HINDI, Lang.ENGLISH)
    var started by remember { mutableStateOf(false) }
    val check by com.aksharlens.ui.practise.rememberPracticeCheck()
    val session = remember(started) {
        if (!started) null else {
            // Same inputs and seed as the parent's "Next lesson" card, so the card shows this lesson.
            val skills = memory.skills.value
            val now = System.currentTimeMillis()
            LessonSession(
                LessonPlanner.plan(
                    skills, langs, now, seed = LessonPlanner.seedFor(skills, now),
                    model = memory.model.value, bookWords = profile?.trickyWords.orEmpty(), check = check,
                ),
            ).also { s -> DevLog.i("ui", "today lesson: ${s.total} steps") }
        }
    }
    var tick by remember { mutableIntStateOf(0) }
    CountPracticeTime()

    AksharScreen {
        Column(
            // No page scroll: drawing steps shrink to fit, so Continue / Next stay on screen.
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar("Today with Ollie", onBack) {
                if (session != null && !session.isDone) {
                    Text("${session.index + 1} of ${session.total}", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                }
            }
            check(tick >= 0)
            when {
                session == null -> Intro(onStart = { started = true })
                session.isDone -> Finished(session.finished, onAgain = { started = false }, onBack = onBack)
                else -> {
                    StepProgress(session.progress, Modifier.fillMaxWidth())
                    val step = session.current!!
                    fun finish(r: StepResult) {
                        // An easier step (Ollie showed it first) counts as a hint for the learning model.
                        val ev = if (step.easier && r.evidence.hints == 0) r.evidence.copy(hints = 1) else r.evidence
                        memory.record(step.skill, r.outcome, r.detail, ev, step.activity)
                        r.extra.forEach { (id, o) -> memory.record(id, o, r.detail) }
                        session.complete(r.outcome)
                        tick++
                    }
                    StepView(graph, step, key = session.index, onDone = ::finish, onTraceDone = { o ->
                        // Letter Trace already remembered its own signal.
                        session.complete(o)
                        tick++
                    })
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Intro(onStart: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Ollie(120.dp, mood = OllieMood.Reading)
    Text("Today's practice", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
    Text(
        "A few short games, picked just for you: letters, sounds and words. Take your time!",
        style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center,
    )
    // The start button sits at the bottom, where the thumb is, like the other screens.
    Spacer(Modifier.weight(1f))
    AksharButton("Let's start", onStart, Modifier.fillMaxWidth().padding(bottom = 8.dp))
}

@Composable
private fun ColumnScope.Finished(count: Int, onAgain: () -> Unit, onBack: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Ollie(120.dp, mood = OllieMood.Amazed)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) { Icon(Icons.Filled.Star, null, tint = AksharColors.Secondary, modifier = Modifier.size(40.dp)) }
    }
    Text("Lovely practice!", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
    Text("You practised $count things today. Ollie will remember what to play next time.", style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
    Spacer(Modifier.weight(1f))
    AksharButton("Done", onBack, Modifier.fillMaxWidth())
    AksharButton("A little more", onAgain, Modifier.fillMaxWidth().padding(bottom = 8.dp), com.aksharlens.ui.components.ButtonStyle.Outlined)
}

@Composable
private fun ColumnScope.StepView(graph: AppGraph, step: LessonStep, key: Int, onDone: (StepResult) -> Unit, onTraceDone: (com.aksharlens.data.progress.Outcome) -> Unit) {
    androidx.compose.runtime.key(key) {
        when (step) {
            is LessonStep.Trace -> {
                val card = TraceCards.forLetter(step.skill.key, step.skill.lang)
                Text("Trace the letter", style = AksharType.HeadlineMd, color = AksharColors.TextPrimary)
                LetterTraceContent(graph, onBack = {}, lesson = TraceLesson(card, step.easier, onTraceDone), modifier = Modifier.weight(1f))
            }
            is LessonStep.Spot -> if (step.word == null) PickOne(
                graph, "Find ${step.target}", say = "", target = step.target, options = step.options, lang = step.skill.lang,
                hearFirst = true, tip = if (step.easier) lookTip(step.target) else null, modifier = Modifier.weight(1f), onDone = onDone,
            ) else PickOne(
                graph, "Which letter fits?", say = "That's ${step.word}.", target = step.target, options = step.options, lang = step.skill.lang,
                hearFirst = true, tip = if (step.easier) lookTip(step.target) else null, hear = step.word, prompt = step.prompt, modifier = Modifier.weight(1f), onDone = onDone,
            )
            is LessonStep.HearFind -> PickOne(
                graph, "Listen, then find the letter", say = "", target = step.target, options = step.options, lang = step.skill.lang,
                hearFirst = true, tip = if (step.easier) "Tap the speaker to hear it again." else null, modifier = Modifier.weight(1f), onDone = onDone,
            )
            is LessonStep.Matra -> if (step.word == null) PickOne(
                graph, "Which one do you hear?", say = "Listen to the long and short sound.", target = step.target, options = step.options,
                lang = Lang.HINDI, hearFirst = true, tip = if (step.easier) matraTip(step.skill.key) else null, modifier = Modifier.weight(1f), onDone = onDone,
            ) else PickOne(
                graph, "Which one fits the word?", say = "That's ${step.word}.", target = step.target, options = step.options,
                lang = Lang.HINDI, hearFirst = true, tip = if (step.easier) matraTip(step.skill.key) else null,
                hear = step.word, prompt = step.prompt, modifier = Modifier.weight(1f), onDone = onDone,
            )
            is LessonStep.FirstSound -> PickOne(
                graph, "Which letter does it start with?", say = "${step.word} starts with ${step.target}.", target = step.target, options = step.options,
                lang = step.skill.lang, hearFirst = true, tip = if (step.easier) "Say the word slowly. Listen to the very first sound." else null,
                hear = step.word, modifier = Modifier.weight(1f), onDone = onDone,
            )
            is LessonStep.Rhyme -> PickOne(
                graph, "Which one sounds like ${step.word}?", say = "${step.word} and ${step.target} rhyme.", target = step.target, options = step.options,
                lang = step.skill.lang, hearFirst = true, tip = if (step.easier) "Listen to the end of the word. Tap the speaker to hear it again." else null,
                hear = step.word, modifier = Modifier.weight(1f), onDone = onDone,
            )
            is LessonStep.BuildWord -> BuildWord(graph, step.word, step.skill.lang, step.easier, Modifier.weight(1f), onDone)
            is LessonStep.WriteWord -> com.aksharlens.ui.practise.write.WriteWordCard(graph, step.word, step.skill.lang, step.easier, Modifier.weight(1f)) { r ->
                onDone(StepResult(r.outcome, r.check?.takeIf { it.status == com.aksharlens.data.progress.WordCheck.Status.DIFFERENT }?.let { "wrote ${it.example}" },
                    r.signals.filter { it.id != step.skill }.map { it.id to it.outcome }))
            }
        }
    }
}

private fun matraTip(pair: String): String {
    val (short, long) = pair.split('|').let { p -> p[0] to p.getOrElse(1) { p[0] } }
    return "$short is short, $long is long. Listen for the length."
}

private fun lookTip(letter: String): String = when (letter) {
    "b" -> "b has its line first, then the tummy."
    "d" -> "d has its tummy first, then the line."
    "p" -> "p has its tummy on the right."
    "q" -> "q has its tummy on the left."
    "m" -> "m has two bumps on top."
    "w" -> "w has two dips at the bottom."
    "n" -> "n has one bump on top."
    "u" -> "u is a cup, open at the top."
    else -> Lookalikes.map[letter]?.let { "Look closely: $letter is a little different from $it." } ?: "Look closely at the shape."
}
