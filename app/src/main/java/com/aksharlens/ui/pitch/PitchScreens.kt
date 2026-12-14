package com.aksharlens.ui.pitch

import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.sp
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
 * PITCH-ONLY screens (static UI, no logic). Track C polishes them to match Stitch.
 * Each shows a "Coming soon" pill so judges never think it is live.
 */

@Composable
fun PractiseHubScreen(
    onBack: () -> Unit,
    onLetterTrace: () -> Unit,
    onMyStory: () -> Unit,
    onTeachOllie: () -> Unit,
    onSilentReading: () -> Unit,
) {
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            TopBar("Practise", onBack)
            HubRow("Teach Ollie", "Read a tricky word to Ollie", onTeachOllie)
            HubRow("Letter Trace", "b vs d, घ vs ध  • Coming soon", onLetterTrace)
            HubRow("My Story", "Stories about what you love  • Coming soon", onMyStory)
            HubRow("Silent Reading Check", "Read with your eyes  • Coming soon", onSilentReading)
        }
    }
}

@Composable
private fun HubRow(title: String, subtitle: String, onClick: () -> Unit) {
    AksharCard(Modifier.fillMaxWidth().clip(Shapes.Lg).clickable(onClick = onClick)) {
        Column(Modifier.heightIn(min = 56.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = AksharType.TitleSm, color = AksharColors.TextPrimary)
            Text(subtitle, style = AksharType.LabelMd, color = AksharColors.TextSecondary)
        }
    }
}

@Composable
private fun ComingSoon() = PillBadge("Coming soon", container = AksharColors.SecondarySoft, content = AksharColors.OnSecondarySoft)

/** Stitch "practise_letter_trace". */
@Composable
fun LetterTraceScreen(onBack: () -> Unit) {
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar("Letter Trace", onBack) { Text("Card 4 of 8", style = AksharType.LabelMd, color = AksharColors.TextSecondary) }
            StepProgress(0.5f, Modifier.fillMaxWidth())
            ComingSoon()
            PillBadge("b  vs  d", container = AksharColors.SecondarySoft, content = AksharColors.OnSecondarySoft)
            Text("Trace the letter with your finger", style = AksharType.TitleSm)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.GridGap)) {
                listOf("b" to true, "d" to false).forEach { (letter, active) ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(220.dp)
                            .clip(Shapes.Lg)
                            .background(AksharColors.Surface)
                            .border(if (active) 2.dp else 1.dp, if (active) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Lg),
                        contentAlignment = Alignment.Center,
                    ) { Text(letter, fontSize = 140.sp, color = if (active) AksharColors.Primary else AksharColors.TextSecondary) }
                }
            }
            PillBadge("(( )) Haptic Pulse Active")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AksharButton("Hear Sound", {}, Modifier.weight(1f), ButtonStyle.Outlined)
                AksharButton("Clear", {}, Modifier.weight(1f), ButtonStyle.Outlined)
                AksharButton("Next", {}, Modifier.weight(1f))
            }
        }
    }
}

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

/** Stitch "silent_gaze_reading_check". */
@Composable
fun SilentReadingScreen(onBack: () -> Unit) {
    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            TopBar("Silent Reading Check", onBack)
            PillBadge("Camera Processed On-Device • Not Saved")
            ComingSoon()
            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("सुबह का समय था।", style = AksharType.ReadingWord)
                    Text("बच्चे स्कूल जा रहे थे।", style = AksharType.ReadingWord)
                    Text("अध्यापक ने किताब खोली।", style = AksharType.ReadingWord)
                    Text("The teacher opened the book for the class.", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
                }
            }
            Text(
                "No need to speak—just read with your eyes at your own pace.",
                style = AksharType.BodyMd,
                color = AksharColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
            AksharButton("Finish & View Summary", {}, Modifier.fillMaxWidth())
        }
    }
}
