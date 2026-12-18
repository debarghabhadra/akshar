package com.aksharlens.ui.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.handwriting.WritingPage
import com.aksharlens.data.handwriting.WritingPageStore
import com.aksharlens.data.progress.AreaRow
import com.aksharlens.data.progress.Band
import com.aksharlens.data.progress.Lookalikes
import com.aksharlens.data.progress.NextLesson
import com.aksharlens.data.progress.ParentReportBuilder
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.data.progress.SupportNote
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.OfflineBadge
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.components.WrittenWordLine
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing

/**
 * Parent "Progress and support" page (behind the parent lock): where the child needs more
 * support right now (with an example and a tip), what the next lesson will practise and why,
 * what is getting easier, each area with a 7-day view, tricky words grouped by why they are hard,
 * and practice this week.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParentProgressScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val memory = remember { SkillMemory.get(context) }
    val skills by memory.skills.collectAsState()
    val days by memory.days.collectAsState()
    val model by memory.model.collectAsState()
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    val child by remember { graph.profileRepository.observeChild() }.collectAsState(initial = null)
    val name = profile?.child?.firstName?.substringBefore(' ') ?: "your child"
    val report = remember(skills, days, profile, model) {
        ParentReportBuilder.build(skills, days, profile?.trickyWords.orEmpty(), System.currentTimeMillis(), model.weights)
    }
    // The last page checked with "Show Ollie my writing", word by word.
    val lastPage = remember(skills) { WritingPageStore.get(context).read()?.takeIf { it.words.isNotEmpty() } }
    val check by com.aksharlens.ui.practise.rememberPracticeCheck()
    val next = remember(skills, model, profile, child, check) {
        // The same languages and words Today with Ollie uses, so the card shows that lesson.
        val langs = child?.languages?.ifEmpty { null } ?: setOf(com.aksharlens.core.contracts.Lang.HINDI, com.aksharlens.core.contracts.Lang.ENGLISH)
        NextLesson.preview(skills, model, langs, profile?.trickyWords.orEmpty(), System.currentTimeMillis(), check)
    }

    AksharScreen {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
        ) {
            TopBar("Progress and support", onBack)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { OfflineBadge() }
            Section("This week") {
                Text(
                    when (report.daysThisWeek) {
                        0 -> "No practice yet this week."
                        1 -> "Practised on 1 day, about ${report.minutesThisWeek} min in all."
                        else -> "Practised on ${report.daysThisWeek} days, about ${report.minutesThisWeek} min in all."
                    },
                    style = AksharType.BodyMd, color = AksharColors.TextPrimary,
                )
                Text("Short, regular practice (5 to 10 minutes a day) helps more than long sessions.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }

            if (!report.hasData) {
                Section("Getting started") {
                    Text(
                        "This page fills in as $name plays Today with Ollie, Letter Trace, Quick Check or reads with the lens. Come back after a few days of practice.",
                        style = AksharType.BodyMd, color = AksharColors.TextPrimary,
                    )
                }
            }

            if (report.hasData && next.isNotEmpty()) {
                Section("Next lesson") {
                    Text("What Ollie picked for $name's next Today with Ollie, and why:", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                    next.forEach { line ->
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Lightbulb, null, tint = AksharColors.Primary, modifier = Modifier.size(18.dp))
                            Text(line, style = AksharType.BodyMd, color = AksharColors.TextPrimary)
                        }
                    }
                }
            }

            if (report.support.isNotEmpty()) {
                Section("Where $name needs more support right now") {
                    report.support.forEach { SupportItem(it) }
                }
            }

            report.writing?.let { w ->
                Section("From writing") {
                    val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(w.lastMs))
                    Text("Last checked $date \u2022 ${w.wordsChecked} words looked at", style = AksharType.LabelLg, color = AksharColors.TextSecondary)
                    if (w.patterns.isEmpty()) {
                        Text("No repeating patterns yet. Words came out as meant.", style = AksharType.BodyMd, color = AksharColors.TextPrimary)
                    }
                    w.patterns.forEach { SupportItem(it) }
                }
            }

            lastPage?.let { page -> LastPageSection(page, name) }

            if (report.easier.isNotEmpty()) {
                Section("What is getting easier") {
                    report.easier.forEach { line ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.CheckCircle, null, tint = AksharColors.SageGreen, modifier = Modifier.size(20.dp))
                            Text(line, style = AksharType.BodyMd, color = AksharColors.TextPrimary)
                        }
                    }
                }
            }

            if (report.areas.isNotEmpty()) {
                Section("Area by area") {
                    Text("Bars show the last 7 days; taller means it went more smoothly.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                    report.areas.forEach { AreaLine(it) }
                }
            }

            if (report.wordGroups.isNotEmpty()) {
                Section("Tricky words, and why") {
                    Text("Tap a word to hear it.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                    report.wordGroups.forEach { g ->
                        Text(g.reason, style = AksharType.LabelLg, color = AksharColors.TextPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            g.words.forEach { w ->
                                Box(
                                    Modifier.heightIn(min = 48.dp).clip(Shapes.Full).background(AksharColors.Background)
                                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { graph.speaker.speak(w, Lookalikes.langOf(w)) }
                                        .semantics { contentDescription = "Hear $w" }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) { Text(w, style = if (Lookalikes.langOf(w) == com.aksharlens.core.contracts.Lang.HINDI) AksharType.BodyHindi else AksharType.BodyMd, color = AksharColors.TextPrimary) }
                            }
                        }
                    }
                }
            }

            Text(
                "This is not a diagnosis. It shows how practice is going on this phone. If you are worried, talk to $name's teacher or a specialist.",
                style = AksharType.LabelMd, color = AksharColors.TextSecondary,
            )
            Box(Modifier.padding(bottom = 8.dp))
        }
    }
}

/**
 * The last writing page: each word as written, with changed letters highlighted, backwards
 * letters drawn mirrored, the meant word, and "Please check" where Ollie wasn't sure of its
 * reading. Words written just as meant are listed on one line.
 */
@Composable
private fun LastPageSection(page: WritingPage, name: String) {
    Section("Last page Ollie read") {
        val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(page.atMs))
        val right = page.words.filter { it.meant.equals(it.written, ignoreCase = true) && it.backwards.isEmpty() && it.sure }
        val look = page.words.filter { it !in right }
        Text("Checked $date \u2022 ${page.words.size} words", style = AksharType.LabelLg, color = AksharColors.TextSecondary)
        if (look.isEmpty()) {
            Text("Every word came out as meant.", style = AksharType.BodyMd, color = AksharColors.TextPrimary)
        } else {
            Text(
                "Letters that came out differently are highlighted. A letter drawn the other way round was written backwards." +
                    if (page.words.any { it.guessed }) " For $name's own writing, the meant word is Ollie's guess." else "",
                style = AksharType.LabelMd, color = AksharColors.TextSecondary,
            )
            look.take(24).forEach { w ->
                WrittenWordLine(meant = w.meant, written = w.written, backwards = w.backwards, unsure = !w.sure, modifier = Modifier.fillMaxWidth())
            }
        }
        if (right.isNotEmpty()) {
            Text("Written just right: " + right.joinToString(", ") { it.written }, style = AksharType.BodyMd, color = AksharColors.SageGreen)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    AksharCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = AksharType.TitleSm, color = AksharColors.TextPrimary)
            content()
        }
    }
}

@Composable
private fun SupportItem(n: SupportNote) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(n.title, style = AksharType.LabelLg, color = AksharColors.TextPrimary)
        Text(n.example, style = AksharType.BodyMd, color = AksharColors.TextSecondary)
        Row(
            Modifier.fillMaxWidth().clip(Shapes.Sm).background(AksharColors.PrimarySoft).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Filled.Lightbulb, null, tint = AksharColors.Primary, modifier = Modifier.size(18.dp))
            Text("Try at home: ${n.tip}", style = AksharType.LabelMd, color = AksharColors.OnPrimarySoft)
        }
    }
}

@Composable
private fun AreaLine(a: AreaRow) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(a.kind.parentArea, style = AksharType.LabelLg, color = AksharColors.TextPrimary)
            val (bg, fg) = when (a.band) {
                Band.SUPPORT -> AksharColors.SoftCoral.copy(alpha = 0.14f) to AksharColors.OnSoftCoral
                Band.GETTING_THERE -> AksharColors.SecondarySoft to AksharColors.OnSecondarySoft
                Band.COMFORTABLE -> AksharColors.PrimarySoft to AksharColors.OnSageGreen
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                PillBadge(a.band.parentText, container = bg, content = fg)
                if (a.gettingEasier) Text("getting easier", style = AksharType.LabelSm, color = AksharColors.SageGreen)
            }
        }
        WeekBars(a.week, Modifier.size(width = 84.dp, height = 36.dp))
    }
}

@Composable
private fun WeekBars(week: List<Float?>, modifier: Modifier) {
    val bar = AksharColors.Primary
    val empty = AksharColors.SurfaceBorder
    Canvas(modifier.semantics { contentDescription = "Last 7 days" }) {
        val n = week.size.coerceAtLeast(1)
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        week.forEachIndexed { i, v ->
            val x = i * (w + gap)
            if (v == null) {
                drawCircle(empty, 2.dp.toPx(), Offset(x + w / 2, size.height - 2.dp.toPx()))
            } else {
                val h = (0.2f + 0.8f * v) * size.height
                drawRoundRect(bar.copy(alpha = 0.35f + 0.65f * v), Offset(x, size.height - h), Size(w, h), CornerRadius(3.dp.toPx()))
            }
        }
    }
}
