package com.aksharlens.ui.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.progress.ProgressChartsBuilder
import com.aksharlens.data.progress.SkillRules
import com.aksharlens.ui.components.ChoiceChip
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.OllieMood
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
    val log by memory.log.collectAsState()
    val model by memory.model.collectAsState()
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    val child by remember { graph.profileRepository.observeChild() }.collectAsState(initial = null)
    val name = profile?.child?.firstName?.substringBefore(' ') ?: "your child"
    val report = remember(skills, days, profile, model) {
        ParentReportBuilder.build(skills, days, profile?.trickyWords.orEmpty(), System.currentTimeMillis(), model.weights)
    }
    val charts = remember(skills, days, log, model) { ProgressChartsBuilder.build(skills, days, log, System.currentTimeMillis(), model.weights) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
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
            SampleDataLabel()
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { OfflineBadge() }
            ReportTabs(listOf("Overview", "Skills", "Reading"), tab, { tab = it })
            when (tab) {
                0 -> {
                    AksharCard(Modifier.fillMaxWidth(), background = AksharColors.PrimarySoft) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Ollie(64.dp, mood = OllieMood.Proud)
                            Text(ProgressChartsBuilder.summary(charts, report, name), style = AksharType.BodyMd, color = AksharColors.OnPrimarySoft, modifier = Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        StatTile("${charts.days.thisWeek}", if (charts.days.thisWeek == 1) "day practised" else "days practised", "was ${charts.days.lastWeek} last week", Modifier.weight(1f).fillMaxHeight())
                        StatTile("${charts.minutes.thisWeek}", "minutes", "was ${charts.minutes.lastWeek} last week", Modifier.weight(1f).fillMaxHeight())
                        StatTile(
                            charts.smooth.thisWeek?.let { "$it%" } ?: "–", "done without help",
                            charts.smooth.lastWeek?.let { "was $it% last week" }, Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Section("Practice days") {
                        Text("The last 4 weeks. Darker means more minutes that day.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                        PracticeCalendar(charts.calendar, Modifier.fillMaxWidth())
                        Text("Short, regular practice (5 to 10 minutes a day) helps more than long sessions.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                    }
                    if (charts.features.isNotEmpty()) {
                        Section("What $name did this week") {
                            Text("Number of tries in each activity.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                            FeatureBars(charts.features, Modifier.fillMaxWidth())
                        }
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

                }
                1 -> {
                    if (charts.areas.isNotEmpty()) {
                        Section("How each area is going") {
                            if (charts.thenDaysAgo > 0) {
                                Text("Dashed ring: ${charts.thenDaysAgo} days ago. Dot: now.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                            } else {
                                Text("Where each area is now. In a week or two, this also shows how far it has moved.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                            }
                            charts.areas.forEach { AreaMeter(it) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("May need some support", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
                                Text("Getting there", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
                                Text("Comfortable", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
                            }
                        }
                    }
                    val langs = remember(child) { child?.languages?.ifEmpty { null } ?: setOf(Lang.ENGLISH, Lang.HINDI) }
                    var letterLang by rememberSaveable { mutableStateOf(if (Lang.ENGLISH in langs) Lang.ENGLISH else Lang.HINDI) }
                    Section("Letters at a glance") {
                        if (langs.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChoiceChip("English", letterLang == Lang.ENGLISH, { letterLang = Lang.ENGLISH })
                                ChoiceChip("हिंदी", letterLang == Lang.HINDI, { letterLang = Lang.HINDI })
                            }
                        }
                        Text("Letters $name has practised. Pale letters are not practised yet.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                        LetterGrid(charts.letters[letterLang].orEmpty(), letterLang, Modifier.fillMaxWidth())
                        BandKey()
                    }
                if (report.support.isNotEmpty()) {
                    Section("Where $name needs more support right now") {
                        report.support.forEach { SupportItem(it) }
                    }
                }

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
                }
                else -> {
                    if (charts.weeklySmooth.any { it != null }) {
                        Section("Done without help") {
                            Text("Share of tries each week that went smoothly, with no hint or replay.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                            val fmt = remember { java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()) }
                            SmoothLine(charts.weeklySmooth, charts.weekStarts.map { fmt.format(java.util.Date(it * SkillRules.DAY_MS)) })
                        }
                    }
                    if (charts.words.isNotEmpty()) {
                        Section("Book words Ollie helped with") {
                            Text("Each block is one try, oldest first. Filled means $name asked Ollie; empty means read alone. Tap a word to hear it.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                            charts.words.forEach { w -> WordTrailRow(w, { graph.speaker.speak(w.word, w.lang) }) }
                        }
                    }
                    if (charts.silent.isNotEmpty()) {
                        Section("Silent Reading") {
                            Text("Words a minute for each reading, with reading time and how often the eyes left the page.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                            SilentBars(charts.silent)
                            Text("Reading speed grows slowly. Looking away now and then is normal.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                        }
                    }
                    if (charts.words.isEmpty() && charts.silent.isEmpty() && charts.weeklySmooth.all { it == null }) {
                        Section("Reading") {
                            Text("This fills in as $name reads with Live Lens, Today with Ollie and Silent Reading.", style = AksharType.BodyMd, color = AksharColors.TextPrimary)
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
