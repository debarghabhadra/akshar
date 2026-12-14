package com.aksharlens.ui.teach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aksharlens.core.di.AppGraph
import com.aksharlens.language.matra.MatraBreakdownCard
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.OfflineBadge
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing

/**
 * STRETCH — Stitch "read_aloud_teach_ollie" (child-as-teacher).
 * TODO(Track C UI, Track B read-aloud): mic button -> graph.readAloudChecker.check(expected, lang).
 * MATCHED -> "Ollie learned it!"; anything else -> "Let's listen once more together". Never "wrong".
 */
@Composable
fun TeachOllieScreen(graph: AppGraph, onBack: () -> Unit) {
    val word = remember { graph.wordDecoder.decode("किताब") }
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar("Teach Ollie", onBack)
            OfflineBadge("Offline Mic")
            OllieSays("Ooh, 'किताब' is tricky! Can you read it slowly for me?")
            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("वह किताब पढ़ रहा है।", style = AksharType.ReadingWord)
                    Text("The boy reads his book.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                }
            }
            MatraBreakdownCard(
                word = word,
                onSpeakWord = { graph.speaker.speak(word.original, word.lang) },
                onSpeakGlyph = { graph.speaker.speak(it.text, word.lang) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                AksharButton("Hear Hint", { graph.speaker.speak(word.original, word.lang) }, Modifier.weight(1f), ButtonStyle.Outlined, Icons.AutoMirrored.Filled.VolumeUp)
                AksharButton("Skip Word", onBack, Modifier.weight(1f), ButtonStyle.Outlined, Icons.Filled.SkipNext)
            }
        }
    }
}

