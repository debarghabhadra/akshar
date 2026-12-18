package com.aksharlens.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aksharlens.R
import com.aksharlens.ui.guide.guideTarget
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing

/** Cream background, 20dp side padding, centred 480dp reading column (design.md layout). */
@Composable
fun AksharScreen(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AksharColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .widthIn(max = Spacing.ReadingColumnMax)
                .fillMaxSize()
                .padding(horizontal = Spacing.ScreenPadding, vertical = 24.dp),
        ) { content() }
    }
}

/** Back arrow + centred title + optional trailing content. */
@Composable
fun TopBar(
    title: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(Spacing.TouchTarget)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Go back", tint = AksharColors.TextPrimary)
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (title != null) Text(title, style = AksharType.TitleMd, color = AksharColors.TextPrimary)
        }
        trailing()
        val help = com.aksharlens.ui.guide.LocalGuideHelp.current
        if (help != null) com.aksharlens.ui.guide.HelpButton(help)
        else if (onBack != null) Box(Modifier.size(Spacing.TouchTarget)) // keeps the title centred
    }
}

/** White card, 20dp radius, sand hairline, soft shadow. */
@Composable
fun AksharCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    background: Color = if (selected) AksharColors.PrimarySoft else AksharColors.Surface,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .shadow(4.dp, Shapes.Lg, ambientColor = AksharColors.CardShadow, spotColor = AksharColors.CardShadow)
            .clip(Shapes.Lg)
            .background(background)
            .border(if (selected) 2.dp else 1.dp, if (selected) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Lg)
            .padding(Spacing.CardPadding),
    ) { content() }
}

/** Pill badge, e.g. "Offline • On-Device Private". */
@Composable
fun PillBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    container: Color = AksharColors.PrimarySoft,
    content: Color = AksharColors.Primary,
) {
    Row(
        modifier
            .clip(Shapes.Full)
            .background(container)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
        Text(text, style = AksharType.LabelSm, color = content)
    }
}

@Composable
fun OfflineBadge(modifier: Modifier = Modifier, text: String = "Offline • On-Device Private") =
    PillBadge(text, modifier, icon = Icons.Filled.AirplanemodeActive)

/** Full-width 14dp-radius button. Amber = primary CTA, outlined = secondary. */
@Composable
fun AksharButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Amber,
    icon: ImageVector? = null,
) {
    val (bg, fg, border) = when (style) {
        ButtonStyle.Amber -> Triple(AksharColors.Secondary, AksharColors.Surface, null)
        ButtonStyle.Teal -> Triple(AksharColors.Primary, AksharColors.OnPrimary, null)
        ButtonStyle.Outlined -> Triple(AksharColors.Surface, AksharColors.TextPrimary, AksharColors.SurfaceBorder)
        ButtonStyle.OutlinedAmber -> Triple(AksharColors.Surface, AksharColors.TextPrimary, AksharColors.Secondary)
    }
    Surface(
        onClick = onClick,
        modifier = modifier.guideTarget(text).heightIn(min = Spacing.TouchTarget),
        shape = Shapes.Default,
        color = bg,
        contentColor = fg,
        border = border?.let { androidx.compose.foundation.BorderStroke(1.5.dp, it) },
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Box(Modifier.size(8.dp))
            }
            Text(text, style = AksharType.LabelLg, color = fg, textAlign = TextAlign.Center)
        }
    }
}

enum class ButtonStyle { Amber, Teal, Outlined, OutlinedAmber }

/** Thin 8dp amber progress bar. Shows progress through steps, NEVER time. */
@Composable
fun StepProgress(fraction: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.height(8.dp).clip(Shapes.Full),
        color = AksharColors.Secondary,
        trackColor = AksharColors.SurfaceBorder,
        drawStopIndicator = {},
        gapSize = 0.dp,
    )
}

/**
 * Ollie's face for the moment. Only warm moods: no angry, crying or worried Ollie on child screens
 * (docs/TEAM_RULES.md child-safe rules). Art: res/drawable-nodpi/ollie_<mood>.png, cut from Debargha's grid.
 */
enum class OllieMood(@androidx.annotation.DrawableRes val drawable: Int) {
    /** Default: bright eyes, open smile. Greetings and plain instructions. */
    Hello(R.drawable.ollie_hello),
    /** Laughing, eyes shut. Right after the child gets something. */
    Joyful(R.drawable.ollie_joyful),
    /** Hearts. Thank-yous, goodbyes, "lovely". */
    Love(R.drawable.ollie_love),
    /** Wink and sparkle. "You've got this", gentle encouragement. */
    Wink(R.drawable.ollie_wink),
    /** Ears up, small "oh". Listening, and "let's listen and try again". */
    Listening(R.drawable.ollie_listening),
    /** Question mark. Asking the child something. */
    Curious(R.drawable.ollie_curious),
    /** Wing on chin, "…". Working something out, waiting. */
    Thinking(R.drawable.ollie_thinking),
    /** Light bulb. Tips and how-to guides. */
    Idea(R.drawable.ollie_idea),
    /** Calm smile with sparkles. Something finished. */
    Proud(R.drawable.ollie_proud),
    /** Behind a book. Reading time. */
    Reading(R.drawable.ollie_reading),
    /** Zzz. Resting, "see you tomorrow". */
    Sleepy(R.drawable.ollie_sleepy),
    /** Star eyes. Big wins, a whole lesson done. */
    Amazed(R.drawable.ollie_amazed),
}

/** Ollie the owl, a reading buddy (peer, not a teacher). The art is its own rounded tile, so no clip. */
@Composable
fun Ollie(size: Dp = 64.dp, modifier: Modifier = Modifier, mood: OllieMood = OllieMood.Hello) {
    Image(
        painter = painterResource(mood.drawable),
        contentDescription = "Ollie the owl",
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size),
    )
}

/** Ollie + white speech bubble with an English line and an optional simple Hindi line. */
@Composable
fun OllieSays(say: com.aksharlens.ui.copy.Say, modifier: Modifier = Modifier, ollieSize: Dp = 64.dp, mood: OllieMood = OllieMood.Hello) =
    OllieSays(say.en, modifier, ollieSize, hindi = say.hi, mood = mood)

/** The family's language choice; drives which line of bilingual copy is shown. */
val LocalAppLanguage = androidx.compose.runtime.staticCompositionLocalOf { com.aksharlens.data.settings.AppLanguage.BOTH }

/** Which lines of an English + Hindi pair to show for [lang]: Hindi-only falls back to English when there is no Hindi line. */
fun bilingualLines(en: String, hi: String?, lang: com.aksharlens.data.settings.AppLanguage): Pair<String, String?> = when (lang) {
    com.aksharlens.data.settings.AppLanguage.ENGLISH -> en to null
    com.aksharlens.data.settings.AppLanguage.HINDI -> (hi ?: en) to null
    com.aksharlens.data.settings.AppLanguage.BOTH -> en to hi
}

/** Ollie + white speech bubble (Find screen bottom bar, Home banner). */
@Composable
fun OllieSays(text: String, modifier: Modifier = Modifier, ollieSize: Dp = 64.dp, hindi: String? = null, mood: OllieMood = OllieMood.Hello) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap),
    ) {
        Ollie(ollieSize, mood = mood)
        Box(
            Modifier
                .weight(1f)
                .shadow(4.dp, Shapes.Md, ambientColor = AksharColors.CardShadow, spotColor = AksharColors.CardShadow)
                .clip(Shapes.Md)
                .background(AksharColors.Surface)
                .border(1.dp, AksharColors.SurfaceBorder, Shapes.Md)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            val (main, second) = bilingualLines(text, hindi, LocalAppLanguage.current)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(main, style = if (main == hindi) AksharType.BodyHindi.copy(color = AksharColors.TextPrimary) else AksharType.BodyMd, color = AksharColors.TextPrimary)
                if (second != null) Text(second, style = AksharType.BodyHindi, color = AksharColors.TextSecondary)
            }
        }
    }
}

/** Placeholder body used by skeleton screens until the owning track builds them. */
@Composable
fun SkeletonNote(owner: String, what: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(what, style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
        Text("($owner)", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
    }
}
