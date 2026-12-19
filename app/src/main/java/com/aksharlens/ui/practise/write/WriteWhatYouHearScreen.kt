package com.aksharlens.ui.practise.write

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.Curriculum
import com.aksharlens.data.progress.SkillKind
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.data.progress.SkillRules
import com.aksharlens.data.progress.recordAll
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.StepProgress
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.practise.CountPracticeTime
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.components.OllieMood

/** Write what you hear (plan W7): five words, picked from what the child is practising. */
@Composable
fun WriteWhatYouHearScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val memory = remember { SkillMemory.get(context) }
    val child by graph.profileRepository.observeChild().collectAsState(initial = null)
    val langs = child?.languages?.ifEmpty { null } ?: setOf(Lang.ENGLISH)
    var round by remember { mutableIntStateOf(0) }
    val words = remember(round, langs) { pickWords(memory, langs, round) }
    var index by remember(round) { mutableIntStateOf(0) }
    var started by remember { mutableStateOf(false) }
    CountPracticeTime()

    AksharScreen {
        Column(
            // No page scroll: the writing pad shrinks so every button stays on screen.
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar("Write what you hear", onBack) {
                if (started && index < words.size) Text("${index + 1} of ${words.size}", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }
            when {
                !started -> {
                    // Ollie and the words in the middle, the button at the bottom.
                    CentreBlock(Modifier.weight(1f)) {
                        Ollie(140.dp, mood = OllieMood.Listening)
                        Text("Listen and write", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
                        Text(
                            "Ollie says a word. Write it with your finger, one letter in each box. Tap the speaker to hear it again.",
                            style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center,
                        )
                    }
                    AksharButton("Let's start", { started = true }, Modifier.fillMaxWidth())
                }
                index >= words.size -> {
                    CentreBlock(Modifier.weight(1f)) {
                        Ollie(140.dp, mood = OllieMood.Proud)
                        Text("Lovely writing!", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
                        Text("Ollie is learning how you write, and will pick the next words for you.", style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                    }
                    AksharButton("Done", onBack, Modifier.fillMaxWidth())
                    AksharButton("A few more", { round++ }, Modifier.fillMaxWidth(), com.aksharlens.ui.components.ButtonStyle.Outlined)
                }
                else -> {
                    StepProgress(index / words.size.toFloat(), Modifier.fillMaxWidth())
                    val (word, lang) = words[index]
                    androidx.compose.runtime.key(round, index) {
                        WriteWordCard(graph, word, lang, easier = false, modifier = Modifier.weight(1f), retryUntilRight = true) { r ->
                            memory.recordAll(r.signals)
                            index++
                        }
                    }
                }
            }
        }
    }
}

/** Weak writing words first, then words with weak spelling patterns, then everyday words ([WriteWords]). */
private fun pickWords(memory: SkillMemory, langs: Set<Lang>, round: Int): List<Pair<String, Lang>> {
    val now = System.currentTimeMillis()
    val skills = memory.skills.value.values.filter { it.id.lang in langs }
    val w = memory.model.value.weights
    val weak = skills.filter { it.id.kind == SkillKind.WRITE_WORD && SkillRules.effective(it, now, w) < 0.75f }
        .sortedBy { SkillRules.effective(it, now, w) }.map { it.id.key to it.id.lang }
    val patterns = skills.filter { it.id.kind == SkillKind.SPELLING && it.id.lang == Lang.ENGLISH && SkillRules.effective(it, now, w) < 0.75f }
        .flatMap { s -> Curriculum.soundWords[s.id.key.substringBefore('|')].orEmpty().map { it to Lang.ENGLISH } }
    val starters = langs.flatMap { l -> WriteWords.forLang(l).map { it to l } }.shuffled(kotlin.random.Random(now + round))
    return (weak + patterns + starters).distinct().take(5)
}

/** Ollie and a few lines, centred in the space above the screen's buttons. */
@Composable
private fun CentreBlock(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        content = content,
    )
}
