package com.aksharlens.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.ReadingProfile
import com.aksharlens.core.contracts.SupportFlag
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.CheckItem
import com.aksharlens.ui.components.ComingSoonItems
import com.aksharlens.ui.components.ComingSoonPill
import com.aksharlens.ui.components.NavRow
import com.aksharlens.ui.components.OfflineBadge
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.QrCode
import com.aksharlens.ui.components.SectionLabel
import com.aksharlens.ui.components.SupportPill
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.copy.ParentCopy
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Sizes
import com.aksharlens.ui.theme.Spacing
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/**
 * Stitch "share_parent_profile" (TASKS C6). Everything comes from Room on this phone.
 * The flag is "On track" or "May need some support", always with the not-a-diagnosis footer.
 */
@Composable
fun ParentProfileScreen(
    graph: AppGraph,
    onBack: () -> Unit,
    onTeacherView: () -> Unit,
    onSettings: () -> Unit,
    onDeleted: () -> Unit,
    onProgress: () -> Unit = {},
    onWritingCheck: () -> Unit = {},
) {
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    var confirmDelete by remember { mutableStateOf(false) }
    var pdfTapped by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // The profile loads from Room after the first frame, so the page is short at first and a
    // restored scroll position gets clamped to the top. Keep the wanted position and put it back
    // once the profile is there (coming back from Teacher Card used to land at the top).
    val scroll = rememberScrollState()
    var wantedScroll by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(profile != null) {
        if (profile != null && wantedScroll > 0) {
            androidx.compose.runtime.withFrameNanos { }
            scroll.scrollTo(wantedScroll)
        }
        androidx.compose.runtime.snapshotFlow { scroll.value }.collect { v -> if (profile != null) wantedScroll = v }
    }

    AksharScreen {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar("Parent Reading Profile", onBack)
            OfflineBadge()
            com.aksharlens.ui.profile.SampleDataLabel()
            val memory = remember { com.aksharlens.data.progress.SkillMemory.get(context) }
            val skills by memory.skills.collectAsState()
            val report = remember(skills, profile) {
                com.aksharlens.data.progress.ParentReportBuilder.build(skills, memory.days.value, profile?.trickyWords.orEmpty(), System.currentTimeMillis(), memory.model.value.weights)
            }
            ProgressTeaser(report, onProgress)
            val p = profile
            if (p == null) {
                Text("No reading profile on this phone yet.", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
            } else {
                SummaryCard(p)
                QrCard(graph.teacherCardEncoder.encode(graph.teacherCardEncoder.toCard(p).let { c -> c.copy(tips = com.aksharlens.data.progress.TeacherCardExtras.tips(report, c.tips)) }))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                // Export PDF is not built yet ("Coming soon"), so it stays hidden with the other such items.
                if (ComingSoonItems.SHOW) AksharButton("Export PDF", { pdfTapped = true }, Modifier.weight(1f), ButtonStyle.OutlinedAmber)
                AksharButton("Show to teacher", onTeacherView, Modifier.weight(1f))
            }
            if (pdfTapped) ComingSoonPill()
            NavRow("Check my child's writing", Icons.Filled.PhotoCamera, onWritingCheck)
            NavRow("Settings", Icons.Filled.Settings, onSettings)
            NavRow("Delete all data", Icons.Filled.DeleteOutline, { confirmDelete = true }, tint = AksharColors.SoftCoral)
            Text(ParentCopy.PRIVATE_FOOTER, style = AksharType.LabelSm, color = AksharColors.TextSecondary)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = AksharColors.Background,
            title = { Text("Delete all data?", style = AksharType.TitleMd) },
            text = { Text(ParentCopy.DELETE_CONFIRM, style = AksharType.BodyMd) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        // Everything the app kept on this phone, incl. demo recordings, letter samples,
                        // the crash note and the copies it saved to Downloads/Pictures (DataWipe).
                        com.aksharlens.data.settings.DataWipe.everything(context, graph)
                        onDeleted()
                    }
                }) { Text("Delete", style = AksharType.LabelLg, color = AksharColors.SoftCoral) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Keep", style = AksharType.LabelLg, color = AksharColors.Primary) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(p: ReadingProfile) {
    AksharCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Ollie(Sizes.Avatar)
                Column {
                    Text("${p.child.firstName} • Age ${p.child.age}", style = AksharType.TitleMd, color = AksharColors.TextPrimary)
                    p.child.classLabel?.let { Text(it, style = AksharType.LabelMd, color = AksharColors.TextSecondary) }
                }
            }

            val s = p.latestScreening
            SectionLabel("Quick Check")
            if (s == null) {
                Text(ParentCopy.NO_SCREENING_YET, style = AksharType.BodyMd, color = AksharColors.TextSecondary)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                    if (s.flag == SupportFlag.ON_TRACK) {
                        PillBadge(s.flag.parentText, container = AksharColors.PrimarySoft, content = AksharColors.SageGreen)
                    } else {
                        SupportPill(s.flag.parentText)
                    }
                    Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(s.takenAtMs)), style = AksharType.LabelSm, color = AksharColors.TextSecondary)
                }
            }

            SectionLabel("Reading Strengths")
            if (p.strengths.isEmpty()) {
                Text("—", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
            } else {
                p.strengths.forEach { CheckItem(it.label) }
            }

            SectionLabel("Support Areas")
            if (p.supportAreas.isEmpty()) {
                Text("—", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap), verticalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                    p.supportAreas.forEach { SupportPill(it.parentLabel) }
                }
            }

            SectionLabel("Tricky words")
            if (p.trickyWords.isEmpty()) {
                Text(ParentCopy.NO_TRICKY_WORDS, style = AksharType.BodyMd, color = AksharColors.TextSecondary)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap), verticalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                    p.trickyWords.forEach { w ->
                        Box(
                            Modifier.clip(Shapes.Default).background(AksharColors.Background).border(1.dp, AksharColors.SurfaceBorder, Shapes.Default)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) { Text(w, style = AksharType.BodyHindi, color = AksharColors.TextPrimary) }
                    }
                }
            }

            Text(ParentCopy.NOT_A_DIAGNOSIS, style = AksharType.LabelSm, color = AksharColors.TextSecondary)
        }
    }
}

@Composable
private fun QrCard(text: String) {
    Box(
        Modifier.fillMaxWidth().clip(Shapes.Lg).background(AksharColors.SecondarySoft).border(1.5.dp, AksharColors.Secondary, Shapes.Lg),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(Spacing.CardPaddingLg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Teacher Support QR Card", style = AksharType.TitleSm, color = AksharColors.TextPrimary)
            QrCode(text)
            Text(
                "Teacher: scan with your phone camera to read the classroom tips (1.5x line spacing, extra matra time). Works offline. No data leaves this phone.",
                style = AksharType.LabelMd,
                color = AksharColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Top of the profile: the one or two biggest support areas, and the way into the full Progress page. */
@Composable
private fun ProgressTeaser(report: com.aksharlens.data.progress.ParentReport, onOpen: () -> Unit) {
    AksharCard(Modifier.fillMaxWidth().clip(Shapes.Lg).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpen)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Progress and support", style = AksharType.TitleSm, color = AksharColors.TextPrimary)
            val lines = report.support.take(2).map { it.title }
            Text(
                when {
                    !report.hasData -> "Fills in as your child practises. See how it works."
                    lines.isEmpty() -> "Nothing needs extra support right now. See area by area."
                    else -> "Needs more support: " + lines.joinToString("; ")
                },
                style = AksharType.BodyMd, color = AksharColors.TextSecondary,
            )
            Text("Open progress  ›", style = AksharType.LabelLg, color = AksharColors.Primary)
        }
    }
}

/** Shown on the parent pages while Developer mode's made-up sample practice is in the history. */
@Composable
fun SampleDataLabel() {
    val context = LocalContext.current
    val sample by LocalSettings.get(context).sampleData.collectAsState()
    if (!sample) return
    Text(
        "Sample data for screenshots, not a real child's practice",
        style = AksharType.LabelMd,
        color = AksharColors.TextPrimary,
        modifier = Modifier.clip(Shapes.Full).background(AksharColors.SecondarySoft).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
