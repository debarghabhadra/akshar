package com.aksharlens.ui.pitch

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import com.aksharlens.ui.components.ComingSoonPill
import com.aksharlens.ui.components.Illustration
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.StepProgress
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing

/*
 * Practise hub plus the PITCH-ONLY screens (static UI, no logic) that show a "Coming soon" pill.
 * Letter Trace is live: see ui.practise.trace.LetterTraceScreen.
 */

/** Which hub rows are shown. My Story ("Coming soon") is hidden for now; its screen and route stay, so it can come back. */
object PractiseHub {
    const val SHOW_MY_STORY = com.aksharlens.ui.components.ComingSoonItems.SHOW
}

@Composable
fun PractiseHubScreen(
    onBack: () -> Unit,
    onLetterTrace: () -> Unit,
    onMyStory: () -> Unit,
    onTeachOllie: () -> Unit,
    onSilentReading: () -> Unit,
    onToday: () -> Unit = {},
    onWriteHear: () -> Unit = {},
    onWritingPhoto: () -> Unit = {},
) {
    AksharScreen {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            TopBar("Practise", onBack)
            TodayCard(onToday)
            Text("Or pick a game", style = AksharType.LabelLg, color = AksharColors.TextSecondary)
            HubRow("Teach Ollie", "Read a tricky word to Ollie", Icons.Filled.School, false, onTeachOllie)
            HubRow("Letter Trace", "Every letter, with look-alikes", Icons.Filled.Gesture, false, onLetterTrace)
            HubRow("Write what you hear", "Listen to Ollie, then write the word", Icons.Filled.Edit, false, onWriteHear)
            HubRow("Show Ollie my writing", "Take a photo with a grown-up", Icons.Filled.PhotoCamera, false, onWritingPhoto)
            if (PractiseHub.SHOW_MY_STORY) HubRow("My Story", "Stories about what you love", Icons.AutoMirrored.Filled.MenuBook, true, onMyStory)
            HubRow("Silent Reading Check", "Read with your eyes", Icons.Filled.Visibility, false, onSilentReading)
        }
    }
}

/** "Today with Ollie": the adaptive lesson, on top of the hub (free play stays below). */
@Composable
fun TodayCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .clip(Shapes.Lg)
            .background(AksharColors.Primary)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(Spacing.CardPaddingLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap),
    ) {
        com.aksharlens.ui.components.Ollie(56.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Today with Ollie", style = AksharType.HeadlineMd, color = AksharColors.OnPrimary)
            Text("A few short games picked just for you", style = AksharType.LabelLg, color = AksharColors.PrimarySoft)
        }
    }
}

@Composable
private fun HubRow(title: String, subtitle: String, icon: ImageVector, comingSoon: Boolean, onClick: () -> Unit) {
    AksharCard(Modifier.fillMaxWidth().clip(Shapes.Lg).clickable(onClick = onClick)) {
        Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
            Illustration(icon, tint = if (comingSoon) AksharColors.TextSecondary else AksharColors.Primary, background = AksharColors.PrimarySoft)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = AksharType.TitleSm, color = AksharColors.TextPrimary)
                Text(subtitle, style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            }
            if (comingSoon) ComingSoon()
        }
    }
}

@Composable
private fun ComingSoon() = ComingSoonPill()

/** Stitch "my_story_personalized". */
@Composable
fun MyStoryScreen(onBack: () -> Unit) {
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            TopBar("My Story", onBack)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                PillBadge("Cricket", container = AksharColors.SecondarySoft, content = AksharColors.OnSecondarySoft)
                PillBadge("Focus: ि / ी matras")
                ComingSoon()
            }
            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("रवि की क्रिकेट किट (Ravi's Cricket Kit)", style = AksharType.HeadlineLg)
                    Text("रवि के पास एक नई क्रिकेट किट है।", style = AksharType.ReadingWord)
                    Text("उस की गेंद नीली और बहुत तेज़ है।", style = AksharType.ReadingWord)
                    Text("Ravi hits the ball and cheers with Ollie!", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
                }
            }
            AksharButton("Read Along with Ollie", {}, Modifier.fillMaxWidth(), ButtonStyle.Teal)
            AksharButton("New Story (Offline)", {}, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
        }
    }
}
