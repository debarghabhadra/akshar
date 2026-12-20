package com.aksharlens.ui.screening

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.theme.Shapes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningItem
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.recordAll
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.AdaptiveOptions
import com.aksharlens.ui.components.AnswerCard
import com.aksharlens.ui.components.BilingualText
import com.aksharlens.ui.components.ChoiceChip
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.PlayButton
import com.aksharlens.ui.components.SpeakerButton
import com.aksharlens.ui.components.StepProgress
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.copy.ChildCopy
import com.aksharlens.ui.copy.Say
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.aksharlens.ui.components.OllieMood

/**
 * Stitch "find_screening_check" (TASKS C4). Language choice -> 3 rounds x 3 items -> done.
 * Child-safe: every tap gets the same calm teal hold. A tap that doesn't match gets "Let's listen
 * and try again" at once (never "Nice listening!"), the sound again and another try (that card fades and can't be tapped);
 * nothing says "wrong". No timer is shown; replays are unlimited. Only the first tap of each item
 * is saved for the parent profile, never shown here.
 */
@Composable
fun QuickCheckScreen(graph: AppGraph, onBack: () -> Unit, onFinished: () -> Unit) {
    var lang by remember { mutableStateOf<Lang?>(null) }
    val chosen = lang
    if (chosen == null) {
        LanguageChoice(onBack = onBack, onStart = { lang = it })
    } else {
        QuickCheckGame(graph, chosen, onBack, onFinished)
    }
}

@Composable
private fun LanguageChoice(onBack: () -> Unit, onStart: (Lang) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var pick by remember { mutableStateOf(com.aksharlens.data.settings.LocalSettings.get(context).defaultLang.value) }
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            TopBar("Quick Check", onBack)
            // Ollie and the question in the middle, the two languages as big cards, the button at the bottom.
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            ) {
                Ollie(112.dp, mood = OllieMood.Curious)
                BilingualText(ChildCopy.quickCheckHello, align = Alignment.CenterHorizontally, style = AksharType.TitleMd)
                Spacer(Modifier.height(4.dp))
                BilingualText(ChildCopy.chooseLanguage, align = Alignment.CenterHorizontally, style = AksharType.TitleSm, color = AksharColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap), modifier = Modifier.fillMaxWidth()) {
                    LanguageCard("अ", "हिंदी", pick == Lang.HINDI, { pick = Lang.HINDI }, Modifier.weight(1f))
                    LanguageCard("A", "English", pick == Lang.ENGLISH, { pick = Lang.ENGLISH }, Modifier.weight(1f))
                }
            }
            AksharButton("Let's play", { onStart(pick) }, Modifier.fillMaxWidth())
        }
    }
}

/** A big language card: the first letter large, the language name under it. */
@Composable
private fun LanguageCard(letter: String, name: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .heightIn(min = 132.dp)
            .clip(Shapes.Lg)
            .background(if (selected) AksharColors.PrimarySoft else AksharColors.Surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Lg)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(letter, style = AksharType.DisplayReading.copy(fontSize = 44.sp, lineHeight = 56.sp), color = if (selected) AksharColors.Primary else AksharColors.TextPrimary)
        Text(name, style = AksharType.TitleMd, color = if (selected) AksharColors.Primary else AksharColors.TextSecondary)
    }
}

@Composable
private fun QuickCheckGame(graph: AppGraph, lang: Lang, onBack: () -> Unit, onFinished: () -> Unit) {
    val session = remember(lang) { QuickCheckSession(graph.screeningContent.itemsFor(lang), graph.clock) }
    var step by remember { mutableStateOf(session.step) }
    var selected by remember { mutableStateOf<String?>(null) }
    var tried by remember { mutableStateOf(emptySet<String>()) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    com.aksharlens.ui.practise.CountPracticeTime()

    fun speak(item: ScreeningItem) = graph.speaker.speak(item.spokenPrompt, item.lang)

    LaunchedEffect(step) {
        when (val s = step) {
            is QuickCheckSession.Step.Item -> speak(s.item) // once per item; replays are on the buttons
            QuickCheckSession.Step.Finished -> {
                val result = graph.screeningScorer.score(session.responses, lang, graph.clock.nowMs())
                graph.profileRepository.saveScreening(result)
                val memory = com.aksharlens.data.progress.SkillMemory.get(context)
                session.responses.forEach { r ->
                    session.items.firstOrNull { it.id == r.itemId }?.let { item ->
                        memory.recordAll(com.aksharlens.data.progress.Signals.quickCheck(item, r))
                    }
                }
                DevLog.i("ui", "quick check finished (${lang.name}, ${session.responses.size} answers)")
                onFinished()
            }
            is QuickCheckSession.Step.RoundIntro -> Unit
        }
    }

    AksharScreen {
        when (val s = step) {
            is QuickCheckSession.Step.RoundIntro -> RoundIntro(
                roundNumber = s.roundNumber,
                roundCount = session.roundCount,
                title = s.round.childTitle,
                say = ChildCopy.roundIntro.getValue(s.round.name),
                progress = session.progress,
                onBack = onBack,
                onGo = { session.startRound(); step = session.step },
            )
            is QuickCheckSession.Step.Item -> ItemView(
                item = s.item,
                roundNumber = session.roundNumberOf(s.item.round),
                roundCount = session.roundCount,
                progress = session.progress,
                selected = selected,
                selectedMatches = selected?.let { session.matches(it) } == true,
                tried = tried,
                onBack = onBack,
                onReplay = { session.replay(); speak(s.item) },
                onAnswer = { id ->
                    if (selected != null) return@ItemView
                    selected = id
                    // Say the tapped word, so a child who can't read it yet hears what they chose.
                    s.item.options.firstOrNull { it.id == id }?.let { graph.speaker.speak(it.label, s.item.lang) }
                    scope.launch {
                        delay(QUICK_CHECK_HOLD_MS) // the same calm pause for every answer, long enough to hear the word
                        val movedOn = session.answer(id)
                        selected = null
                        tried = session.tried
                        if (movedOn) step = session.step else speak(s.item) // listen once more
                        DevLog.i("ui", "quick check ${s.item.id}: ${if (movedOn) "matched" else "listen again"}")
                    }
                },
            )
            QuickCheckSession.Step.Finished -> Unit
        }
    }
}

@Composable
private fun GameTopBar(roundNumber: Int, roundCount: Int, progress: Float, onBack: () -> Unit, onReplay: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
        IconButton(onClick = onBack, Modifier.size(Spacing.TouchTarget)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, com.aksharlens.ui.components.tr("Go back"), tint = AksharColors.TextPrimary)
        }
        StepProgress(progress, Modifier.weight(1f))
        PillBadge("Round $roundNumber of $roundCount", container = AksharColors.Surface, content = AksharColors.TextSecondary)
        if (onReplay != null) SpeakerButton(onReplay, "Repeat question audio")
    }
}

@Composable
private fun RoundIntro(
    roundNumber: Int, roundCount: Int, title: String, say: Say, progress: Float,
    onBack: () -> Unit, onGo: () -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
        GameTopBar(roundNumber, roundCount, progress, onBack, onReplay = null)
        // One calm block in the middle: a listening picture, the round's name, what to do, and
        // Ollie's encouragement. The top bar already says which round it is.
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.size(112.dp).clip(CircleShape).background(AksharColors.PrimarySoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Hearing, contentDescription = null, tint = AksharColors.Primary, modifier = Modifier.size(56.dp))
            }
            Text(title, style = AksharType.HeadlineLg, color = AksharColors.TextPrimary, textAlign = TextAlign.Center)
            BilingualText(say, align = Alignment.CenterHorizontally, color = AksharColors.TextSecondary)
            Spacer(Modifier.height(12.dp))
            OllieSays(if (roundNumber == 1) ChildCopy.takeYourTime else ChildCopy.niceListening, mood = OllieMood.Listening)
        }
        AksharButton("Let's go", onGo, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ItemView(
    item: ScreeningItem,
    roundNumber: Int,
    roundCount: Int,
    progress: Float,
    selected: String?,
    selectedMatches: Boolean,
    tried: Set<String>,
    onBack: () -> Unit,
    onReplay: () -> Unit,
    onAnswer: (String) -> Unit,
) {
    val latin = item.lang == Lang.ENGLISH
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
        GameTopBar(roundNumber, roundCount, progress, onBack, onReplay)
        // No scrolling: the prompt and the play button keep their size, and the options share
        // what is left (one per row on most phones, two columns only on very short ones).
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.prompt, style = AksharType.HeadlineMd, color = AksharColors.TextPrimary, textAlign = TextAlign.Center)
                // In the Hindi version the prompt above is already Hindi, so no second line.
                ChildCopy.promptHindi[item.round.name]?.takeIf { com.aksharlens.ui.components.LocalAppLanguage.current != com.aksharlens.data.settings.AppLanguage.HINDI }?.let {
                    Text(it, style = AksharType.BodyHindi, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                }
            }
            PlayButton(onReplay, "Play word sound")
            AdaptiveOptions(item.options, Modifier.weight(1f)) { option, height, mod ->
                val faded = option.id in tried
                AnswerCard(
                    label = option.label,
                    selected = option.id == selected,
                    enabled = selected == null && !faded,
                    onClick = { onAnswer(option.id) },
                    modifier = mod.height(height).then(if (faded) Modifier.alpha(0.4f) else Modifier),
                    // No pictures: only some words had one, which looked like a hint.
                    iconKey = null,
                    labelStyle = if (latin) AksharType.HeadlineLg else AksharType.ReadingWord,
                )
            }
        }
        OllieSays(
            when {
                // Right after the tap: "Nice listening!" only for the matching one.
                selected != null && selectedMatches -> ChildCopy.niceListening
                selected != null || tried.isNotEmpty() -> ChildCopy.tryAgain
                else -> ChildCopy.takeYourTime
            },
            mood = if (selected != null && selectedMatches) OllieMood.Joyful else OllieMood.Listening,
        )
    }
}

/** Pause after a tap: the tapped word is spoken, then the next question comes. */
private const val QUICK_CHECK_HOLD_MS = 1200L
