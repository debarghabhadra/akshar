package com.aksharlens.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.aksharlens.core.di.AppGraph
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.OfflineBadge
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing

/** Stitch "home_launchpad". */
@Composable
fun HomeScreen(
    graph: AppGraph,
    onOpenLens: () -> Unit,
    onQuickCheck: () -> Unit,
    onPractise: () -> Unit,
    onParent: () -> Unit,
    onToday: () -> Unit = onPractise,
) {
    val child by remember { graph.profileRepository.observeChild() }.collectAsState(initial = null)
    val context = androidx.compose.ui.platform.LocalContext.current
    val days by remember { com.aksharlens.data.progress.SkillMemory.get(context).days }.collectAsState()
    val practisedDays = com.aksharlens.data.progress.PracticeStats.daysThisWeek(days, System.currentTimeMillis())
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Hi, ${child?.firstName ?: "friend"}!", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
                    OfflineBadge(text = "Offline Ready")
                }
                Row(
                    Modifier
                        .heightIn(min = Spacing.TouchTarget)
                        .clip(Shapes.Full)
                        .background(AksharColors.Surface)
                        .border(1.dp, AksharColors.SurfaceBorder, Shapes.Full)
                        .clickable(onClickLabel = "Open the grown-ups area", role = androidx.compose.ui.semantics.Role.Button, onClick = onParent)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Lock, null, tint = AksharColors.TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Parent", style = AksharType.LabelMd, color = AksharColors.TextPrimary)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
                Box(
                    Modifier.clip(Shapes.Lg).background(AksharColors.PrimarySoft).padding(Spacing.CardPadding),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                        OllieSays(com.aksharlens.ui.copy.ChildCopy.homeHello)
                        com.aksharlens.ui.components.AksharButton("Start today's practice", onToday, Modifier.fillMaxWidth())
                    }
                }

                // Hero: Open Live Lens
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp)
                        .clip(Shapes.Lg)
                        .background(AksharColors.Primary)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpenLens)
                        .padding(Spacing.CardPaddingLg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Open Live Lens", style = AksharType.HeadlineMd, color = AksharColors.OnPrimary)
                        Text("Point at your Hindi or English book", style = AksharType.LabelLg, color = AksharColors.PrimarySoft)
                    }
                    Icon(Icons.Filled.CameraAlt, null, tint = AksharColors.PrimarySoft, modifier = Modifier.size(56.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
                    ModeCard("Quick Check", "5-min sound game", Icons.Filled.PlayCircle, AksharColors.Secondary, AksharColors.SecondarySoft, onQuickCheck, Modifier.weight(1f))
                    ModeCard("Practise", "Letters & reading", Icons.Filled.Draw, AksharColors.SageGreen, AksharColors.PrimarySoft, onPractise, Modifier.weight(1f))
                }
            }

            if (practisedDays > 0) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PillBadge(
                    if (practisedDays == 1) "Practised today with Ollie" else "Practised $practisedDays days this week",
                    icon = Icons.Filled.Star,
                    container = AksharColors.SecondarySoft,
                    content = AksharColors.OnSecondarySoft,
                )
            }
        }
    }
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    iconBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AksharCard(modifier.clip(Shapes.Lg).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(48.dp).clip(Shapes.Md).background(iconBg), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(28.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = AksharType.TitleSm, color = AksharColors.TextPrimary)
                Text(subtitle, style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }
        }
    }
}
