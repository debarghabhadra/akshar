package com.aksharlens.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.di.AppGraph
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.OfflineBadge
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.SkeletonNote
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing

/**
 * Stitch "share_parent_profile".
 * TODO(Track C): real QR bitmap via ZXing from graph.teacherCardEncoder, Room-backed data,
 * screening flag text + "not a diagnosis" footer, delete-all, demo-safe-mode toggle.
 */
@Composable
fun ParentProfileScreen(graph: AppGraph, onBack: () -> Unit, onTeacherView: () -> Unit) {
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    AksharScreen {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar("Parent Reading Profile", onBack)
            OfflineBadge()
            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Ollie(44.dp)
                        val c = profile?.child
                        Text(if (c != null) "${c.firstName} • Age ${c.age}" else "…", style = AksharType.TitleMd)
                    }
                    Text("Reading Strengths", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                    profile?.strengths?.forEach {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.CheckCircle, null, tint = AksharColors.SageGreen, modifier = Modifier.size(20.dp))
                            Text(it.label, style = AksharType.BodyMd)
                        }
                    }
                    Text("Support Areas", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                    profile?.supportAreas?.forEach {
                        PillBadge(it.parentLabel, container = AksharColors.SecondarySoft, content = AksharColors.SoftCoral)
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(Shapes.Lg)
                    .background(AksharColors.SecondarySoft)
                    .border(1.5.dp, AksharColors.Secondary, Shapes.Lg),
            ) {
                Column(Modifier.fillMaxWidth().padding20(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Teacher Support QR Card", style = AksharType.TitleSm)
                    Box(Modifier.size(160.dp).clip(Shapes.Sm).background(AksharColors.Surface), contentAlignment = Alignment.Center) {
                        SkeletonNote("Track C", "QR here")
                    }
                    Text(
                        "Scans completely offline to show classroom tips (1.5x line spacing, extra matra time). No data leaves this phone.",
                        style = AksharType.LabelMd,
                        color = AksharColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                AksharButton("Export PDF", onClick = {}, style = ButtonStyle.OutlinedAmber, modifier = Modifier.weight(1f))
                AksharButton("Share Local QR", onClick = onTeacherView, modifier = Modifier.weight(1f))
            }
            Text("100% Private • Stored Locally", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
        }
    }
}

private fun Modifier.padding20() = this.then(Modifier.padding(Spacing.CardPaddingLg))
