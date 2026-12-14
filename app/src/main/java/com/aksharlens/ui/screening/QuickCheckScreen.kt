package com.aksharlens.ui.screening

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.ItemResponse
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ScreeningRound
import com.aksharlens.core.di.AppGraph
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.StepProgress
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Stitch "find_screening_check". Works end-to-end on fakes.
 * Child-safe: every answer gets the same warm response; nothing says right/wrong; no timer shown.
 * TODO(Track C): illustrations per iconKey, English item set, round intro cards, polish.
 */
@Composable
fun QuickCheckScreen(graph: AppGraph, onBack: () -> Unit, onFinished: () -> Unit) {
    val lang = Lang.HINDI
    val items = remember { graph.screeningContent.itemsFor(lang) }
    var index by remember { mutableIntStateOf(0) }
    var replays by remember { mutableIntStateOf(0) }
    var shownAt by remember { mutableLongStateOf(graph.clock.nowMs()) }
    var selected by remember { mutableStateOf<String?>(null) }
    val responses = remember { mutableStateListOf<ItemResponse>() }
    val scope = rememberCoroutineScope()
    val item = items[index]
    val roundNumber = ScreeningRound.entries.indexOf(item.round) + 1

    LaunchedEffect(index) {
        selected = null
        replays = 0
        shownAt = graph.clock.nowMs()
        graph.speaker.speak(item.spokenPrompt, item.lang)
    }

    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                IconButton(onClick = onBack, Modifier.size(Spacing.TouchTarget)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Go back", tint = AksharColors.TextPrimary)
                }
                StepProgress((index + 1f) / items.size, Modifier.weight(1f))
                PillBadge("Round $roundNumber of 3", container = AksharColors.Surface, content = AksharColors.TextSecondary)
                IconButton(
                    onClick = { replays++; graph.speaker.speak(item.spokenPrompt, item.lang) },
                    Modifier.size(Spacing.TouchTarget).clip(CircleShape).background(AksharColors.PrimarySoft),
                ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Repeat question audio", tint = AksharColors.Primary) }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(item.prompt, style = AksharType.HeadlineMd, color = AksharColors.TextPrimary)
                Box(Modifier.clip(CircleShape).background(AksharColors.PrimarySoft.copy(alpha = 0.6f)).padding(12.dp)) {
                    Box(Modifier.clip(CircleShape).background(AksharColors.PrimarySoft).padding(10.dp)) {
                        Box(
                            Modifier
                                .size(Spacing.PlayButton)
                                .clip(CircleShape)
                                .background(AksharColors.Primary)
                                .clickable { replays++; graph.speaker.speak(item.spokenPrompt, item.lang) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.PlayArrow, "Play word sound", tint = AksharColors.OnPrimary, modifier = Modifier.size(34.dp)) }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
                    item.options.forEach { option ->
                        val isSel = option.id == selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = Spacing.AnswerCardHeight)
                                .clip(Shapes.Lg)
                                .background(if (isSel) AksharColors.PrimarySoft else AksharColors.Surface)
                                .border(if (isSel) 2.dp else 1.dp, if (isSel) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Lg)
                                .clickable(enabled = selected == null) {
                                    selected = option.id
                                    responses += ItemResponse(
                                        itemId = item.id,
                                        round = item.round,
                                        chosenOptionId = option.id,
                                        matchedExpected = option.id == item.expectedOptionId,
                                        responseMs = graph.clock.nowMs() - shownAt,
                                        replays = replays,
                                    )
                                    scope.launch {
                                        delay(700) // same calm pause for every answer
                                        if (index < items.lastIndex) index++ else {
                                            graph.profileRepository.saveScreening(
                                                graph.screeningScorer.score(responses.toList(), lang, graph.clock.nowMs()),
                                            )
                                            onFinished()
                                        }
                                    }
                                }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(option.label, style = AksharType.ReadingWord, color = AksharColors.TextPrimary)
                        }
                    }
                }
            }

            OllieSays(if (selected == null) "You're doing great! Take your time." else "Nice listening!")
        }
    }
}
