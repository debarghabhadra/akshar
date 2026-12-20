package com.aksharlens.ui.practise.trace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aksharlens.core.contracts.Lang
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing

/** The pill under Letter Trace's title: the letter being traced. Tapping it opens the library. */
@Composable
fun LetterPill(letter: String, onClick: () -> Unit) {
    val pickLabel = com.aksharlens.ui.components.tr("Pick a letter"); val tracingLabel = com.aksharlens.ui.components.tr("Tracing {0}. Pick a letter").replace("{0}", letter)
    Row(
        Modifier
            .heightIn(min = Spacing.TouchTarget)
            .clip(RoundedCornerShape(28.dp))
            .background(AksharColors.PrimarySoft)
            .clickable(role = Role.Button, onClickLabel = pickLabel, onClick = onClick)
            .semantics { contentDescription = tracingLabel }
            .padding(horizontal = 22.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(letter, style = AksharType.ReadingWord.copy(fontSize = 24.sp, lineHeight = 36.sp), color = AksharColors.Primary)
        Icon(Icons.Filled.ExpandMore, contentDescription = null, tint = AksharColors.Primary)
    }
}

/**
 * The letter library (approved mock-up): English and हिंदी tabs, groups shown as chips with their
 * own letters, and big tiles. Under मात्रा the child picks a letter first, then its matra forms.
 * Tapping a tile closes the library and starts that letter.
 */
@Composable
fun LetterLibrary(
    current: TraceCard,
    currentGroup: TraceGroup,
    currentBase: String?,
    onPick: (group: TraceGroup, base: String?, index: Int) -> Unit,
    onClose: () -> Unit,
) {
    val closeLabel = com.aksharlens.ui.components.tr("Close")
    var tab by remember { mutableStateOf(currentGroup.tab) }
    var group by remember { mutableStateOf(currentGroup) }
    var base by remember { mutableStateOf(if (currentGroup == TraceGroup.MATRA) currentBase else null) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(AksharColors.Background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.ScreenPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = Spacing.TouchTarget), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.align(Alignment.CenterStart).size(Spacing.TouchTarget).clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = closeLabel, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Close, closeLabel, tint = AksharColors.TextPrimary) }
                Text("Pick a letter", style = AksharType.HeadlineMd, color = AksharColors.TextPrimary)
            }

            // Tabs: English | हिंदी.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(AksharColors.Surface)
                    .border(1.dp, AksharColors.SurfaceBorder, RoundedCornerShape(28.dp)).padding(4.dp),
            ) {
                TraceTab.entries.filter { TraceLibrary.groups(it).isNotEmpty() }.forEach { t ->
                    val on = t == tab
                    Box(
                        Modifier.weight(1f).heightIn(min = Spacing.TouchTarget).clip(RoundedCornerShape(24.dp))
                            .background(if (on) AksharColors.Primary else AksharColors.Surface)
                            .clickable(role = Role.Tab) {
                                if (!on) { tab = t; group = TraceLibrary.groups(t).first(); base = null }
                            }
                            .semantics { selected = on },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            t.label,
                            style = if (t == TraceTab.HINDI) AksharType.ReadingWord.copy(fontSize = 18.sp, lineHeight = 28.sp) else AksharType.TitleMd,
                            color = if (on) AksharColors.OnPrimary else AksharColors.TextSecondary,
                        )
                    }
                }
            }

            // Groups, as chips that show their own letters.
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TraceLibrary.groups(tab).forEach { g ->
                    val on = g == group
                    val groupTitle = com.aksharlens.ui.components.tr(g.title)
                    Box(
                        Modifier.heightIn(min = Spacing.TouchTarget).clip(Shapes.Lg)
                            .background(if (on) AksharColors.PrimarySoft else AksharColors.Surface)
                            .border(if (on) 2.dp else 1.dp, if (on) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Lg)
                            .clickable(role = Role.Button) { group = g; base = null }
                            .semantics { selected = on; contentDescription = groupTitle }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(g.chip, style = AksharType.ReadingWord.copy(fontSize = 18.sp, lineHeight = 28.sp), color = if (on) AksharColors.Primary else AksharColors.TextPrimary)
                    }
                }
            }

            // What the tiles are; under matras, a way back to the letters.
            val pickingBase = group == TraceGroup.MATRA && base == null
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (group == TraceGroup.MATRA && base != null) {
                    Row(
                        Modifier.heightIn(min = Spacing.TouchTarget).clip(Shapes.Md).clickable(role = Role.Button) { base = null }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, com.aksharlens.ui.components.tr("Back to the letters"), tint = AksharColors.Primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Letters", style = AksharType.LabelLg, color = AksharColors.Primary)
                    }
                    Text("मात्रा · $base", style = AksharType.BodyHindi, color = AksharColors.TextSecondary)
                } else {
                    Text(group.title, style = AksharType.BodyHindi, color = AksharColors.TextSecondary)
                }
            }

            val tiles: List<TraceCard> = if (pickingBase) TraceLibrary.matraBases() else TraceLibrary.cards(group, base)
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                itemsIndexed(tiles, key = { i, c -> "$i${c.letter}" }) { i, c ->
                    val now = !pickingBase && c.letter == current.letter
                    Box(
                        Modifier.aspectRatio(1f).clip(Shapes.Lg)
                            .background(AksharColors.Surface)
                            .border(if (now) 3.dp else 1.dp, if (now) AksharColors.Secondary else AksharColors.SurfaceBorder, Shapes.Lg)
                            .clickable(role = Role.Button) {
                                if (pickingBase) base = c.letter else onPick(group, base, i)
                            }
                            .semantics { contentDescription = c.letter },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            c.letter,
                            style = if (c.lang == Lang.HINDI) AksharType.ReadingWord.copy(fontSize = 30.sp, lineHeight = 44.sp)
                            else AksharType.HeadlineLg.copy(fontSize = 32.sp, lineHeight = 40.sp),
                            color = AksharColors.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
