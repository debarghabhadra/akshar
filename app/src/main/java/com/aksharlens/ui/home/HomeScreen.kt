package com.aksharlens.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.settings.AppLanguage
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.LocalAppLanguage
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.bilingualLines
import com.aksharlens.ui.guide.GuideSpeech
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Sizes
import com.aksharlens.ui.theme.Spacing
import java.util.Calendar

/**
 * Home (design option A, "Today first"): Ollie's hello, the Today with Ollie card, Read my book
 * (Live Lens) and the games, in one scrolling column so nothing floats in an empty middle. My stars
 * is a star button in the top row, beside the grown-ups lock.
 */
@Composable
fun HomeScreen(
    graph: AppGraph,
    onOpenLens: () -> Unit,
    onToday: () -> Unit,
    onParent: () -> Unit,
    onGame: (HomeGame) -> Unit,
    onStars: () -> Unit = {},
) {
    val child by remember { graph.profileRepository.observeChild() }.collectAsState(initial = null)
    val appLang = LocalAppLanguage.current
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val hello = HomeGreeting.say(child?.firstName, hour)

    AksharScreen {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
        ) {
            Greeting(
                hello = hello,
                appLang = appLang,
                onHear = {
                    val (text, lang) = GuideSpeech.line(hello, appLang)
                    graph.speaker.speak(text, lang)
                },
                onParent = onParent,
                onStars = onStars,
            )
            TodayHero(onToday)
            ReadMyBookCard(onOpenLens)

            Text("Play with Ollie", style = AksharType.TitleSm, color = AksharColors.TextPrimary)
            // Two equal tiles per row; every tile is the same height, even when a title wraps.
            HomeGame.entries.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                    row.forEach { game -> GameTile(game, { onGame(game) }, Modifier.weight(1f).fillMaxHeight()) }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Greeting(hello: com.aksharlens.ui.copy.Say, appLang: AppLanguage, onHear: () -> Unit, onParent: () -> Unit, onStars: () -> Unit) {
    val (main, second) = bilingualLines(hello.en, hello.hi, appLang)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(main, style = if (main == hello.hi) AksharType.HeadlineLg.copy(fontFamily = com.aksharlens.ui.theme.AppFonts.hindi) else AksharType.HeadlineLg, color = AksharColors.TextPrimary)
            if (second != null) Text(second, style = AksharType.BodyHindi, color = AksharColors.TextSecondary)
        }
        RoundIconButton(Icons.AutoMirrored.Filled.VolumeUp, "Hear Ollie say hello", AksharColors.Primary, onHear)
        // My stars (the night sky), next to the grown-ups lock.
        // Darker amber: the star icon keeps 3:1 contrast on the white button (CT-11).
        RoundIconButton(Icons.Filled.Star, "See my stars", AksharColors.AmberText, onStars)
        RoundIconButton(Icons.Filled.Lock, "Open the grown-ups area", AksharColors.TextSecondary, onParent)
    }
}

@Composable
private fun RoundIconButton(icon: ImageVector, english: String, tint: Color, onClick: () -> Unit) {
    val label = com.aksharlens.ui.components.tr(english) // TalkBack in the family's language (CT-18)
    Box(
        Modifier
            .size(Spacing.TouchTarget)
            .clip(CircleShape)
            .background(AksharColors.Surface)
            .border(1.dp, AksharColors.SurfaceBorder, CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(Sizes.IconMd))
    }
}

/** "Today with Ollie": the adaptive lesson, as the biggest thing on the screen. */
@Composable
private fun TodayHero(onToday: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Shapes.Lg)
            .background(AksharColors.Primary)
            .clickable(role = Role.Button, onClick = onToday)
            .padding(Spacing.CardPaddingLg),
        verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
            Ollie(Sizes.OllieMd)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Today with Ollie", style = AksharType.HeadlineMd, color = AksharColors.OnPrimary)
                BothModeHindi("Today with Ollie", AksharColors.PrimarySoft)
                Text("A few short games, picked for you", style = AksharType.LabelLg, color = AksharColors.PrimarySoft)
            }
        }
        AksharButton("Let's go!", onToday, Modifier.fillMaxWidth())
    }
}

/** Live Lens, in a child's words. Opens the camera straight away. */
@Composable
private fun ReadMyBookCard(onOpenLens: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .clip(Shapes.Lg)
            .background(AksharColors.SecondarySoft)
            .border(1.dp, AksharColors.SurfaceBorder, Shapes.Lg)
            .clickable(role = Role.Button, onClick = onOpenLens)
            .padding(Spacing.CardPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap),
    ) {
        Box(Modifier.size(56.dp).clip(Shapes.Md).background(AksharColors.Secondary), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = AksharColors.OnSecondary, modifier = Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Read my book", style = AksharType.TitleMd, color = AksharColors.TextPrimary)
            BothModeHindi("Read my book", AksharColors.TextSecondary)
            Text("Live Lens · Hindi or English", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
        }
    }
}

@Composable
private fun GameTile(game: HomeGame, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (icon, tint, iconBg) = when (game) {
        HomeGame.TRACE -> Triple(Icons.Filled.Gesture, AksharColors.Primary, AksharColors.PrimarySoft)
        HomeGame.TEACH_OLLIE -> Triple(Icons.Filled.School, AksharColors.Secondary, AksharColors.SecondarySoft)
        HomeGame.WRITE_HEAR -> Triple(Icons.Filled.Edit, AksharColors.SageGreen, AksharColors.PrimarySoft)
        HomeGame.SOUND_GAME -> Triple(Icons.Filled.PlayCircle, AksharColors.SoftCoral, AksharColors.SecondarySoft)
        HomeGame.WRITING_PHOTO -> Triple(Icons.Filled.PhotoCamera, AksharColors.Primary, AksharColors.PrimarySoft)
        HomeGame.SILENT_READING -> Triple(Icons.Filled.Visibility, AksharColors.Secondary, AksharColors.SecondarySoft)
    }
    AksharCard(modifier.heightIn(min = TILE_MIN_HEIGHT).clip(Shapes.Lg).clickable(role = Role.Button, onClick = onClick)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
            Box(Modifier.size(Sizes.Illustration).clip(Shapes.Md).background(iconBg), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
            }
            Text(game.title, style = AksharType.TitleSm, color = AksharColors.TextPrimary, maxLines = 2)
            BothModeHindi(game.title, AksharColors.TextSecondary)
        }
    }
}

/**
 * "Both languages" families: the Hindi name under the English one on Home's cards and tiles, so
 * the mode is really bilingual and not English with one Hindi greeting (audit2). Nothing otherwise.
 */
@Composable
private fun BothModeHindi(english: String, color: Color) {
    if (com.aksharlens.ui.components.LocalAppLanguage.current != AppLanguage.BOTH) return
    val hindi = com.aksharlens.ui.copy.HindiCopy.translate(english) ?: return
    androidx.compose.material3.Text(hindi, style = AksharType.BodyHindi, color = color, maxLines = 2)
}

/** Room for the picture and a two-line title, so tiles match even when only one title wraps. */
private val TILE_MIN_HEIGHT = 140.dp
