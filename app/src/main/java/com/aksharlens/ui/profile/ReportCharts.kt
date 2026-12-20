package com.aksharlens.ui.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.progress.AreaChange
import com.aksharlens.data.progress.Band
import com.aksharlens.data.progress.FeatureCount
import com.aksharlens.data.progress.LetterCell
import com.aksharlens.data.progress.SilentPage
import com.aksharlens.data.progress.WordStatus
import com.aksharlens.data.progress.WordTrail
import com.aksharlens.ui.components.Text
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes

/** The parent report's small charts (parents only, behind the lock). Colours always come with a label. */

fun bandColor(b: Band): Color = when (b) {
    Band.SUPPORT -> AksharColors.BandSupport
    Band.GETTING_THERE -> AksharColors.BandGettingThere
    Band.COMFORTABLE -> AksharColors.BandComfortable
}

/** Overview, Skills, Reading: a segmented switch at the top of the report. */
@Composable
fun ReportTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(Shapes.Md).background(AksharColors.SurfaceBorder.copy(alpha = 0.6f)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEachIndexed { i, t ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(Shapes.Sm)
                    .background(if (on) AksharColors.Surface else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) { Text(t, style = AksharType.LabelLg, color = if (on) AksharColors.Primary else AksharColors.TextSecondary) }
        }
    }
}

/** A big number with what it was last week. */
@Composable
fun StatTile(value: String, label: String, before: String?, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(Shapes.Md).background(AksharColors.Surface).border(1.dp, AksharColors.SurfaceBorder, Shapes.Md).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = AksharType.HeadlineMd, color = AksharColors.TextPrimary)
        // Two lines kept for the label and for last week's value, so three tiles in a row line up
        // without forcing one height on them: a long line wraps instead of being cut ("was 0 last
        // week" lost "week" on narrow phones, audit3).
        Text(label, style = AksharType.LabelMd, color = AksharColors.TextSecondary, minLines = 2)
        Text(before ?: "", style = AksharType.LabelSm, color = AksharColors.TextSecondary, minLines = 2)
    }
}

private fun minutesColor(ms: Long): Color {
    val m = ms / 60_000.0
    return when {
        ms < 0 -> Color.Transparent
        ms == 0L -> AksharColors.ChartTrack
        m < 5 -> AksharColors.Primary.copy(alpha = 0.25f)
        m < 9 -> AksharColors.Primary.copy(alpha = 0.55f)
        m < 14 -> AksharColors.Primary
        else -> AksharColors.OnPrimarySoft
    }
}

/** Four weeks of practice, one square per day, darker for more minutes. No streaks. */
@Composable
fun PracticeCalendar(calendar: List<Long>, modifier: Modifier = Modifier) {
    val weeks = listOf("3 wk ago", "2 wk ago", "Last wk", "This wk")
    // Weekday initials in the family's language (सो मं बु गु शु श र for Hindi).
    val dayNames = if (com.aksharlens.ui.components.LocalAppLanguage.current == com.aksharlens.data.settings.AppLanguage.HINDI)
        listOf("सो", "मं", "बु", "गु", "शु", "श", "र") else listOf("M", "T", "W", "T", "F", "S", "S")
    val minTpl = com.aksharlens.ui.components.tr("{0} min")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(Modifier.width(56.dp))
            dayNames.forEach { Text(it, style = AksharType.LabelSm, color = AksharColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        calendar.chunked(7).forEachIndexed { w, days ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(weeks.getOrElse(w) { "" }, style = AksharType.LabelSm, color = AksharColors.TextSecondary, modifier = Modifier.width(56.dp))
                days.forEach { ms ->
                    val mins = if (ms > 0) maxOf(1, Math.round(ms / 60_000.0).toInt()) else 0
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(minutesColor(ms))
                            .clearAndSetSemantics { if (ms >= 0) contentDescription = minTpl.replace("{0}", "$mins") },
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            Text("0 min", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
            listOf(0L, 60_000L, 6 * 60_000L, 10 * 60_000L, 20 * 60_000L).forEach {
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(minutesColor(it)))
            }
            Text("15+ min", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
        }
    }
}

/** Tries per activity this week, longest bar first, each with its number. */
@Composable
fun FeatureBars(features: List<FeatureCount>, modifier: Modifier = Modifier) {
    val max = features.maxOfOrNull { it.tries }?.coerceAtLeast(1) ?: 1
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        features.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(f.feature.parentText, style = AksharType.LabelMd, color = AksharColors.TextPrimary, modifier = Modifier.width(128.dp))
                Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(AksharColors.ChartTrack)) {
                    Box(Modifier.fillMaxWidth(f.tries.toFloat() / max).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(AksharColors.Primary))
                }
                Text("${f.tries}", style = AksharType.LabelLg, color = AksharColors.TextPrimary, textAlign = TextAlign.End, modifier = Modifier.width(32.dp))
            }
        }
    }
}

/** One area on a three-part scale: a dashed ring where it was, a dot where it is now. */
@Composable
fun AreaMeter(a: AreaChange, modifier: Modifier = Modifier) {
    val now = a.band
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(a.kind.parentArea, style = AksharType.LabelLg, color = AksharColors.TextPrimary, modifier = Modifier.weight(1f))
            Box(Modifier.clip(Shapes.Full).background(bandColor(now)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text(now.parentText, style = AksharType.LabelSm, color = AksharColors.OnPrimary)
            }
        }
        val zones = listOf(AksharColors.BandSupport, AksharColors.BandGettingThere, AksharColors.BandComfortable)
        val ink = AksharColors.TextPrimary
        val ghost = AksharColors.TextSecondary
        val ring = AksharColors.Surface
        val dot = bandColor(now)
        val spoken = "${com.aksharlens.ui.components.tr(a.kind.parentArea)}: ${com.aksharlens.ui.components.tr(now.parentText)}"
        Canvas(Modifier.fillMaxWidth().height(26.dp).clearAndSetSemantics {
            contentDescription = spoken
        }) {
            // Bands: support below 0.5, getting there to 0.8, comfortable above (as SkillRules.band).
            val cuts = listOf(0f, 0.5f, 0.8f, 1f)
            val y = size.height / 2
            val gap = 2.dp.toPx()
            for (i in 0..2) {
                val x0 = cuts[i] * size.width + if (i > 0) gap / 2 else 0f
                val x1 = cuts[i + 1] * size.width - if (i < 2) gap / 2 else 0f
                drawRoundRect(zones[i].copy(alpha = 0.3f), Offset(x0, y - 4.dp.toPx()), Size(x1 - x0, 8.dp.toPx()), CornerRadius(4.dp.toPx()))
            }
            val xn = a.now.coerceIn(0.02f, 0.98f) * size.width
            a.then?.let { t ->
                val xt = t.coerceIn(0.02f, 0.98f) * size.width
                drawLine(ghost, Offset(xt, y), Offset(xn, y), 2.dp.toPx())
                drawCircle(ring, 6.dp.toPx(), Offset(xt, y))
                drawCircle(ghost, 6.dp.toPx(), Offset(xt, y), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))))
            }
            drawCircle(ink, 10.dp.toPx(), Offset(xn, y))
            drawCircle(ring, 8.5f.dp.toPx(), Offset(xn, y))
            drawCircle(dot, 7.dp.toPx(), Offset(xn, y))
        }
    }
}

/** The letters as tiles coloured by band; dashed tiles are letters not practised yet. */
@Composable
fun LetterGrid(cells: List<LetterCell>, lang: Lang, modifier: Modifier = Modifier) {
    val perRow = 7
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        cells.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { c ->
                    val b = c.band
                    val spoken = "${c.letter}: ${com.aksharlens.ui.components.tr(b?.parentText ?: "not practised yet")}"
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(Shapes.Sm)
                            .background(if (b == null) AksharColors.Surface else bandColor(b))
                            .then(if (b == null) Modifier.border(1.dp, AksharColors.SurfaceBorder, Shapes.Sm) else Modifier)
                            .clearAndSetSemantics { contentDescription = spoken },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            c.letter,
                            style = if (lang == Lang.HINDI) AksharType.BodyHindi else AksharType.TitleSm,
                            color = if (b == null) AksharColors.TextSecondary.copy(alpha = 0.6f) else AksharColors.OnPrimary,
                        )
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The colour key for bands, always shown beside band colours. */
@Composable
fun BandKey(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Band.entries.forEach { b ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(bandColor(b)))
                Text(b.parentText, style = AksharType.LabelSm, color = AksharColors.TextSecondary)
            }
        }
    }
}

/** Share of tries done without help, week by week (one line, the latest value labelled). */
@Composable
fun SmoothLine(values: List<Int?>, weekLabels: List<String>, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val line = AksharColors.Primary
    val grid = AksharColors.ChartTrack
    val label = AksharColors.TextSecondary
    val ink = AksharColors.TextPrimary
    val surface = AksharColors.Surface
    val small = AksharType.LabelSm.copy(fontSize = 10.sp, color = label)
    val bold = AksharType.LabelLg.copy(fontSize = 12.sp, color = ink)
    val last = values.indexOfLast { it != null }
    val noPractice = com.aksharlens.ui.components.tr("no practice")
    val spoken = com.aksharlens.ui.components.tr("Done without help by week") + ": " + values.mapIndexed { i, v -> "${weekLabels.getOrElse(i) { "" }} ${v?.let { "$it%" } ?: noPractice}" }.joinToString(", ")
    Canvas(modifier.fillMaxWidth().height(170.dp).clearAndSetSemantics {
        contentDescription = spoken
    }) {
        val l = 34.dp.toPx(); val r = 12.dp.toPx(); val t = 16.dp.toPx(); val b = 22.dp.toPx()
        val w = size.width - l - r; val h = size.height - t - b
        fun x(i: Int) = l + if (values.size <= 1) w / 2 else i * w / (values.size - 1)
        fun y(p: Int) = t + (100 - p) / 100f * h
        listOf(0, 50, 100).forEach { p ->
            drawLine(grid, Offset(l, y(p)), Offset(size.width - r, y(p)), 1.dp.toPx())
            val tl = measurer.measure("$p%", small)
            drawText(tl, topLeft = Offset(l - 6.dp.toPx() - tl.size.width, y(p) - tl.size.height / 2))
        }
        weekLabels.forEachIndexed { i, s ->
            val tl = measurer.measure(s, small)
            drawText(tl, topLeft = Offset(x(i) - tl.size.width / 2, size.height - tl.size.height))
        }
        // Line through the weeks that had practice (a gap week is skipped, not drawn as zero).
        val pts = values.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }
        if (pts.size >= 2) {
            val path = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
            drawPath(path, line, style = Stroke(2.5f.dp.toPx(), join = StrokeJoin.Round))
        }
        values.forEachIndexed { i, v ->
            if (v == null) return@forEachIndexed
            val big = i == last
            drawCircle(surface, (if (big) 7 else 5).dp.toPx(), Offset(x(i), y(v)))
            drawCircle(line, (if (big) 5f else 3.5f).dp.toPx(), Offset(x(i), y(v)))
        }
        if (last >= 0) {
            val v = values[last]!!
            val tl = measurer.measure("$v%", bold)
            val lx = (x(last) - tl.size.width - 8.dp.toPx()).coerceAtLeast(l)
            drawText(tl, topLeft = Offset(lx, (y(v) - tl.size.height - 6.dp.toPx()).coerceAtLeast(0f)))
        }
    }
}

/** Each try at a book word, oldest first: filled when the child asked Ollie, empty when read alone. */
@Composable
fun WordTrailRow(w: WordTrail, onHear: () -> Unit, modifier: Modifier = Modifier) {
    val spoken = com.aksharlens.ui.components.tr("Hear {0}").replace("{0}", w.word) + ". " + com.aksharlens.ui.components.tr(w.status.parentText)
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Shapes.Sm).clickable(role = Role.Button, onClick = onHear)
            .semantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            w.word, style = if (w.lang == Lang.HINDI) AksharType.BodyHindi else AksharType.LabelLg, color = AksharColors.TextPrimary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(84.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            w.asked.forEach { asked ->
                Box(Modifier.size(width = 10.dp, height = 16.dp).clip(RoundedCornerShape(3.dp)).background(if (asked) AksharColors.Primary else AksharColors.ChartTrack))
            }
        }
        Text(
            w.status.parentText, style = AksharType.LabelSm,
            color = when (w.status) { WordStatus.ALONE -> AksharColors.BandComfortable; else -> AksharColors.OnSecondarySoft },
        )
    }
}

/** Silent Reading readings: words a minute as bars, with reading time and looking away under each. */
@Composable
fun SilentBars(pages: List<SilentPage>, modifier: Modifier = Modifier) {
    val top = (pages.mapNotNull { it.wordsPerMinute }.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
        pages.forEachIndexed { i, p ->
            Column(Modifier.width(44.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.wordsPerMinute?.toString() ?: "–", style = AksharType.LabelSm, color = AksharColors.TextPrimary)
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(AksharColors.ChartTrack), contentAlignment = Alignment.BottomCenter) {
                    val f = (p.wordsPerMinute ?: 0).toFloat() / top
                    if (f > 0f) Box(Modifier.fillMaxWidth().fillMaxHeight(f).clip(RoundedCornerShape(4.dp)).background(AksharColors.Primary))
                }
                Text("${p.seconds} sec", style = AksharType.LabelSm, color = AksharColors.TextSecondary, maxLines = 1)
                Text(if (p.lookAways == 0) "on page" else "away ${p.lookAways}", style = AksharType.LabelSm, color = AksharColors.TextSecondary, maxLines = 1)
            }
        }
    }
}
