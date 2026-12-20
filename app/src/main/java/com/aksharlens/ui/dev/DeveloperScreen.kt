package com.aksharlens.ui.dev

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.ChoiceChip
import com.aksharlens.ui.components.SectionLabel
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.settings.SwitchRow
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.aksharlens.data.progress.recordAll
import kotlinx.coroutines.launch

/** Pure helpers for the log screen (unit-tested). */
object DevLogView {
    val TAGS = listOf("all", "lens", "language", "data", "ui")

    /** Newest first; "all" keeps every tag. */
    fun filter(entries: List<DevLog.Entry>, tag: String): List<DevLog.Entry> =
        entries.asReversed().filter { tag == "all" || it.tag == tag }

    fun format(e: DevLog.Entry, time: (Long) -> String): String = "${time(e.atMs)} ${e.level.name.first()} [${e.tag}] ${e.message}"
}

/**
 * Hidden Developer mode (TASKS C11): live DevLog lines, metrics and the demo switch.
 * Grown-up only (behind the parent gate). Copy goes to this phone's clipboard only: no files,
 * no share sheet, nothing leaves the phone.
 */
@Composable
fun DeveloperScreen(graph: AppGraph, onBack: () -> Unit, onGazeTest: () -> Unit = {}, onWritingCheck: () -> Unit = {}) {
    val context = LocalContext.current
    val entries by DevLog.entries.collectAsState()
    val metrics by DevLog.metrics.collectAsState()
    val demo by graph.demoSafeMode.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val cleanPhoto by LocalSettings.get(context).cleanWritingPhoto.collectAsState()
    var tag by remember { mutableStateOf("all") }
    var copied by remember { mutableStateOf(false) }
    var exportNote by remember { mutableStateOf<String?>(null) }
    val fmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }
    val shown = DevLogView.filter(entries, tag)
    var collecting by remember { mutableStateOf(false) }
    if (collecting) {
        LetterCollector(onBack = { collecting = false })
        return
    }

    AksharScreen {
        // Destructive buttons ask first: "fill" replaces the child's practice history, "clear" deletes it.
        var confirm by remember { mutableStateOf<String?>(null) }
        var practiceNote by remember { mutableStateOf<String?>(null) }
        fun fillPractice() {
            val memory = com.aksharlens.data.progress.SkillMemory.get(context)
            memory.replaceAll(com.aksharlens.data.progress.DemoPractice.build(System.currentTimeMillis()))
            // The Quick Check card in the parent report reads the latest Quick Check result.
            val items = graph.screeningContent.itemsFor(com.aksharlens.core.contracts.Lang.ENGLISH)
            val answers = com.aksharlens.data.progress.DemoPractice.quickCheckAnswers(items)
            answers.forEach { r -> items.firstOrNull { it.id == r.itemId }?.let { memory.recordAll(com.aksharlens.data.progress.Signals.quickCheck(it, r)) } }
            val result = graph.screeningScorer.score(answers, com.aksharlens.core.contracts.Lang.ENGLISH, System.currentTimeMillis() - 30 * 60_000L)
            val settings = LocalSettings.get(context)
            scope.launch {
                // Only one sample row at a time; remember it so "Clear all practice" removes it.
                settings.sampleQuickCheckAt().takeIf { it > 0L }?.let { graph.profileRepository.deleteScreeningsTakenAt(it) }
                graph.profileRepository.saveScreening(result)
                settings.setSampleQuickCheckAt(result.takenAtMs)
            }
            // Parent pages show a "Sample data" label until practice is cleared.
            LocalSettings.get(context).setSampleData(true)
            DevLog.i("data", "demo practice filled: ${memory.skills.value.size} items, quick check ${result.flag}")
            practiceNote = "Filled. Open the parent report."
        }
        fun clearPractice() {
            com.aksharlens.data.progress.SkillMemory.get(context).clear()
            // The night sky counts practice days: reset it with the practice it was drawn from.
            com.aksharlens.data.progress.SkyStore.get(context).clear()
            // The sample Quick Check row in Room goes too, so no made-up result stays unlabelled (R2-HIGH-02).
            val settings = LocalSettings.get(context)
            val sampleAt = settings.sampleQuickCheckAt()
            if (sampleAt > 0L) scope.launch { graph.profileRepository.deleteScreeningsTakenAt(sampleAt); settings.setSampleQuickCheckAt(0L) }
            settings.setSampleData(false)
            practiceNote = null
        }
        confirm?.let { what ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirm = null },
                containerColor = AksharColors.Background,
                title = { Text(if (what == "fill") "Replace practice with sample data?" else "Clear all practice?", style = AksharType.TitleMd) },
                text = {
                    Text(
                        if (what == "fill") "This replaces the child's real practice history with 4 made-up days for screenshots. The parent pages will show a Sample data label. This cannot be undone."
                        else "This deletes the practice history and the night sky stars. This cannot be undone.",
                        style = AksharType.BodyMd,
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { if (what == "fill") fillPractice() else clearPractice(); confirm = null }) {
                        Text(if (what == "fill") "Replace" else "Clear", style = AksharType.LabelLg, color = AksharColors.SoftCoral)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { confirm = null }) { Text("Keep", style = AksharType.LabelLg, color = AksharColors.Primary) }
                },
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
            TopBar("Developer mode", onBack)
            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwitchRow("Developer mode", "Turn off to hide this page again (7 taps on the version brings it back).", true) {
                        LocalSettings.get(context).setDeveloperMode(false)
                        onBack()
                    }
                    SwitchRow("Demo safe mode", null, demo) {
                        graph.demoSafeMode.value = it
                        LocalSettings.get(context).setDemoSafeMode(it)
                    }
                    SwitchRow("Clean up writing photos", "Show Ollie my writing: crop to the paper and level the lines", cleanPhoto) {
                        LocalSettings.get(context).setCleanWritingPhoto(it)
                    }
                    AksharButton("Writing reader check (dictation sheets)", onWritingCheck, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    AksharButton("Collect handwritten letters", { collecting = true }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    AksharButton(exportNote ?: "Save demo page to Downloads", {
                        exportNote = when (val n = DemoExport.toDownloads(context)) {
                            null -> "No recorded page yet (hold Ollie 2 s in Live Lens)"
                            else -> "Saved $n files to Download/Akshar-demo"
                        }
                    }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    // Screenshots and the demo video: 4 days of practice so the parent report has something to show.
                    AksharButton(practiceNote ?: "Fill 4 days of practice (screenshots)", { confirm = "fill" }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    AksharButton("Clear all practice", { confirm = "clear" }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    // Silent Reading: the follow-the-dot gaze test, and the last run's gaze numbers.
                    AksharButton("Gaze check (follow the dot)", onGazeTest, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    // The last time the app closed on an error: copy it for the team.
                    var crash by remember { mutableStateOf(CrashNote.last(context)) }
                    crash?.let { c ->
                        Text("Last crash: " + c.lineSequence().take(3).joinToString(" | "), style = AksharType.LabelSm.copy(fontFamily = FontFamily.Monospace), color = AksharColors.SoftCoral)
                        AksharButton("Copy last crash", {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            com.aksharlens.core.debug.SensitiveClip.set(cm, "Akshar crash", c)
                        }, Modifier.fillMaxWidth(), ButtonStyle.Outlined, Icons.Filled.ContentCopy)
                        AksharButton("Forget last crash", { CrashNote.clear(context); crash = null }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    }
                    var gazeNote by remember { mutableStateOf<String?>(null) }
                    AksharButton(gazeNote ?: "Save last gaze trace to Downloads", {
                        gazeNote = com.aksharlens.ui.practise.silent.GazeTraceStore.saveToDownloads(context)
                    }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                }
            }
            SectionLabel("Metrics")
            AksharCard(Modifier.fillMaxWidth()) {
                if (metrics.isEmpty()) Text("No metrics yet.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                else Column { metrics.toSortedMap().forEach { (k, v) -> Text("$k = $v", style = AksharType.LabelMd.copy(fontFamily = FontFamily.Monospace)) } }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                DevLogView.TAGS.forEach { t -> ChoiceChip(t, tag == t, { tag = t }, style = AksharType.LabelLg) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                AksharButton(if (copied) "Copied" else "Copy", {
                    val text = shown.joinToString("\n") { DevLogView.format(it) { ms -> fmt.format(Date(ms)) } }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    com.aksharlens.core.debug.SensitiveClip.set(cm, "Akshar log", text)
                    copied = true
                }, Modifier.weight(1f), ButtonStyle.Outlined, Icons.Filled.ContentCopy)
                AksharButton("Clear", { DevLog.clear(); copied = false }, Modifier.weight(1f), ButtonStyle.Outlined, Icons.Filled.DeleteSweep)
            }
            Text("${shown.size} lines (last ${DevLog.CAPACITY} kept in memory)", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
            LazyColumn(
                Modifier.fillMaxWidth().height(420.dp).background(AksharColors.Surface, Shapes.Sm).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(shown) { e ->
                    Text(
                        DevLogView.format(e) { ms -> fmt.format(Date(ms)) },
                        style = AksharType.LabelSm.copy(fontFamily = FontFamily.Monospace, letterSpacing = AksharType.LabelSm.letterSpacing),
                        color = if (e.level == DevLog.Level.ERROR || e.level == DevLog.Level.WARN) AksharColors.SoftCoral else AksharColors.TextPrimary,
                    )
                }
            }
        }
    }
}
