package com.aksharlens.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.aksharlens.data.handwriting.LetterMark
import com.aksharlens.data.handwriting.WritingMarks
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes

/**
 * A written word as the child wrote it, for grown-ups: letters that differ from the meant word
 * are highlighted in soft coral, a missing letter shows as a small gap, and a letter written
 * backwards is drawn mirrored and underlined. Then the meant word, what changed, and
 * "Please check" when the reader was not sure of its reading.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrittenWordLine(
    meant: String,
    written: String,
    backwards: List<Int>,
    unsure: Boolean,
    modifier: Modifier = Modifier,
    maybe: List<String> = emptyList(),
) {
    val marked = remember(meant, written, backwards) { WritingMarks.of(meant, written, backwards) }
    val described = buildString {
        append("Wrote $written")
        if (meant.isNotBlank() && !meant.equals(written, ignoreCase = true)) append(", meant $meant")
        if (marked.notes.isNotEmpty()) append(". ").append(marked.notes.joinToString(". "))
        if (unsure) append(". Please check")
    }
    Column(modifier.clearAndSetSemantics { contentDescription = described }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                marked.letters.forEach { l ->
                    if (l.missingBefore) Gap()
                    val changed = l.mark != LetterMark.SAME
                    Text(
                        l.letter.toString(),
                        style = AksharType.TitleMd.copy(textDecoration = if (l.mark == LetterMark.BACKWARDS) TextDecoration.Underline else null),
                        color = if (changed) AksharColors.OnSoftCoral else AksharColors.TextPrimary,
                        modifier = Modifier
                            .clip(Shapes.Sm)
                            .background(if (changed) AksharColors.SoftCoral.copy(alpha = 0.22f) else AksharColors.Background)
                            .graphicsLayer { if (l.mark == LetterMark.BACKWARDS) scaleX = -1f }
                            .padding(horizontal = 2.dp),
                    )
                }
                if (marked.missingAtEnd) Gap()
            }
            if (meant.isNotBlank() && !meant.equals(written, ignoreCase = true)) {
                Text("meant ${meant.trim()}", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
            }
            if (unsure) PillBadge("Please check", container = AksharColors.SecondarySoft, content = AksharColors.OnSecondarySoft)
        }
        if (marked.notes.isNotEmpty()) {
            Text(marked.notes.joinToString(" \u2022 "), style = AksharType.LabelMd, color = AksharColors.TextSecondary)
        }
        val others = maybe.filter { !it.equals(meant.trim(), ignoreCase = true) }.take(2)
        if (others.isNotEmpty()) {
            Text(
                if (meant.isBlank()) "Maybe meant: ${others.joinToString(" or ")}" else "Ollie's guess. Could also be: ${others.joinToString(" or ")}",
                style = AksharType.LabelMd, color = AksharColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun Gap() {
    Text("_", style = AksharType.TitleMd, color = AksharColors.SoftCoral, modifier = Modifier.padding(horizontal = 1.dp))
}
