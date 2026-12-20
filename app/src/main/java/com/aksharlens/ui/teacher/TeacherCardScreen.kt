package com.aksharlens.ui.teacher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FormatLineSpacing
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.qr.PlainTextTeacherCardEncoder
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.CheckItem
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.QrCode
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.copy.ParentCopy
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Sizes
import com.aksharlens.ui.theme.Spacing

/** Stitch "teacher_view_support_card" (TASKS C7). Same text as the QR, shown full screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherCardScreen(graph: AppGraph, onBack: () -> Unit) {
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    var saved by remember { mutableStateOf<Boolean?>(null) }
    val context = LocalContext.current
    val p = profile
    val memory = remember { com.aksharlens.data.progress.SkillMemory.get(context) }
    val skills by memory.skills.collectAsState()
    val card = p?.let { prof ->
        val report = com.aksharlens.data.progress.ParentReportBuilder.build(skills, emptyMap(), prof.trickyWords, System.currentTimeMillis(), memory.model.value.weights)
        graph.teacherCardEncoder.toCard(prof).let { c -> c.copy(tips = com.aksharlens.data.progress.TeacherCardExtras.tips(report, c.tips)) }
    }
    val qrText = card?.let { graph.teacherCardEncoder.encode(it) }
    // The card on screen and the saved picture follow the family's language (Hindi families get
    // Hindi). The QR text stays the short English card so it scans reliably on any phone.
    val hindi = com.aksharlens.ui.components.LocalAppLanguage.current == com.aksharlens.data.settings.AppLanguage.HINDI
    fun t(en: String) = if (hindi) com.aksharlens.ui.copy.HindiCopy.translate(en) ?: en else en

    AksharScreen {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar(null, onBack)
            Column(
                Modifier.fillMaxWidth().clip(Shapes.Lg).background(AksharColors.PrimarySoft).padding(Spacing.CardPaddingLg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.ChipGap),
            ) {
                Text("Akshar • Classroom Support Card", style = AksharType.TitleMd, color = AksharColors.OnPrimarySoft, textAlign = TextAlign.Center)
                PillBadge(ParentCopy.NON_DIAGNOSTIC_BADGE, container = AksharColors.Surface)
            }
            // Made-up practice from Developer mode is labelled here too, like on the parent pages.
            com.aksharlens.ui.profile.SampleDataLabel()
            if (p == null || card == null || qrText == null) {
                Text("No reading profile on this phone yet.", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
                return@Column
            }
            val name = PlainTextTeacherCardEncoder.firstNameOnly(p.child.firstName)
            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Ollie(Sizes.Avatar)
                        Column {
                            val line = p.child.classLabel?.let { "$name (Age ${p.child.age} • $it)" } ?: "$name (Age ${p.child.age})"
                            Text(line, style = AksharType.TitleMd, color = AksharColors.TextPrimary)
                            Text(languagesLine(p.child.languages), style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                        }
                    }
                    Text("What helps $name most", style = AksharType.TitleSm, color = AksharColors.TextPrimary)
                    card.tips.forEach { tip -> TipRow(iconForTip(tip), tip) }
                }
            }
            if (card.strengths.isNotEmpty()) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                    card.strengths.forEach { CheckItem(it) }
                }
            }
            QrCode(qrText, size = Sizes.QrLarge)
            Text("Scan with any phone camera to read these tips. Made offline; no student data is stored on any server.", style = AksharType.LabelMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
            AksharButton("Save to Phone", {
                val bmp = TeacherCardImage.render(
                    context,
                    title = t("Akshar • Classroom Support Card"),
                    heading = name + (p.child.classLabel?.let { " (${t(it)})" } ?: ""),
                    tips = card.tips.map(::t),
                    strengths = card.strengths.map(::t),
                    qrText = qrText,
                    footer = t(card.note),
                    helpsHeading = t("What helps most"),
                    strengthsLabel = t("Strengths"),
                    hindiFont = if (hindi) com.aksharlens.data.settings.LocalSettings.get(context).hindiFont.value else null,
                )
                saved = TeacherCardImage.saveToPictures(context, bmp, "akshar_card_${System.currentTimeMillis()}.png")
            }, Modifier.fillMaxWidth(), ButtonStyle.Teal, Icons.Filled.Download)
            when (saved) {
                true -> PillBadge("Saved to Pictures/Akshar on this phone")
                false -> PillBadge("Saving needs Android 10 or newer. Show this screen instead.", container = AksharColors.SecondarySoft, content = AksharColors.OnSecondarySoft)
                null -> Unit
            }
        }
    }
}

private fun languagesLine(langs: Set<Lang>) = when {
    langs.containsAll(Lang.entries) -> "Bilingual Hindi & English"
    Lang.HINDI in langs -> "Hindi"
    else -> "English"
}

private fun iconForTip(tip: String): ImageVector = when (PlainTextTeacherCardEncoder.TIP_AREAS[tip]) {
    SupportArea.TRICKY_MATRAS -> Icons.Filled.Schedule
    SupportArea.LETTER_REVERSALS -> Icons.Filled.SwapHoriz
    SupportArea.RHYME, SupportArea.FIRST_SOUNDS -> Icons.Filled.Hearing
    SupportArea.LETTER_SOUNDS -> Icons.Filled.Lightbulb
    null -> if (tip.contains("spacing")) Icons.Filled.FormatLineSpacing else Icons.AutoMirrored.Filled.MenuBook
}

@Composable
private fun TipRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
        Box(Modifier.size(32.dp).clip(Shapes.Full).background(AksharColors.PrimarySoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = AksharColors.Primary, modifier = Modifier.size(18.dp))
        }
        Text(text, style = AksharType.BodyMd, color = AksharColors.TextPrimary)
    }
}
