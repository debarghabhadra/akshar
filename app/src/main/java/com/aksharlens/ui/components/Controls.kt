package com.aksharlens.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sailing
import androidx.compose.material.icons.filled.SetMeal
import androidx.compose.material.icons.filled.SportsBaseball
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.copy.Say
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Motion
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Sizes
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.theme.motionMs
import com.aksharlens.ui.theme.rememberReducedMotion
import com.aksharlens.ui.guide.guideTarget

/** 72dp teal play button with two soft, static rings (Stitch "Find"). No looping pulse. */
@Composable
fun PlayButton(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier) {
    val label = tr(contentDescription) // TalkBack in the family's language (audit3)
    Box(modifier.clip(CircleShape).background(AksharColors.PrimarySoft.copy(alpha = 0.6f)).padding(12.dp)) {
        Box(Modifier.clip(CircleShape).background(AksharColors.PrimarySoft).padding(10.dp)) {
            Box(
                Modifier
                    .size(Spacing.PlayButton)
                    .clip(CircleShape)
                    .background(AksharColors.Primary)
                    .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
                    .semantics { this.contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.PlayArrow, null, tint = AksharColors.OnPrimary, modifier = Modifier.size(36.dp)) }
        }
    }
}

/** 48dp mint circle with a teal speaker (popover / top bar). */
@Composable
fun SpeakerButton(onClick: () -> Unit, contentDescription: String, modifier: Modifier = Modifier) {
    val label = tr(contentDescription)
    Box(
        modifier
            .size(Spacing.TouchTarget)
            .clip(CircleShape)
            .background(AksharColors.PrimarySoft)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = AksharColors.Primary) }
}

/**
 * 84dp answer card (Stitch "Find"). Selection is shown the same way for every answer, then the
 * screen moves on: it never says if the answer matched.
 */
@Composable
fun AnswerCard(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconKey: String? = null,
    labelStyle: TextStyle = AksharType.ReadingWord,
) {
    val reduced = rememberReducedMotion()
    val bg by animateColorAsState(
        if (selected) AksharColors.PrimarySoft else AksharColors.Surface,
        tween(motionMs(Motion.StateChange, reduced)), label = "answerBg",
    )
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.AnswerCardHeight)
            .clip(Shapes.Lg)
            .background(bg)
            .border(if (selected) 2.dp else 1.dp, if (selected) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Lg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = Spacing.CardPadding),
        verticalAlignment = Alignment.CenterVertically,
        // With no picture the word sits in the middle of the card.
        horizontalArrangement = if (illustrationFor(iconKey) == null) Arrangement.Center else Arrangement.SpaceBetween,
    ) {
        Text(label, style = labelStyle, color = AksharColors.TextPrimary)
        illustrationFor(iconKey)?.let { Illustration(it) }
    }
}

/** Picture for an answer card. Material glyph on a soft round tile, so no image files are needed. */
@Composable
fun Illustration(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = AksharColors.Primary, background: Color = AksharColors.SecondarySoft) {
    Box(
        modifier.size(Sizes.Illustration).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp)) }
}

/** Maps a ScreeningOption.iconKey to a picture. Unknown keys show no picture. */
fun illustrationFor(iconKey: String?): ImageVector? = when (iconKey) {
    "book" -> Icons.AutoMirrored.Filled.MenuBook
    "sitar", "song" -> Icons.Filled.MusicNote
    "farmer" -> Icons.Filled.Agriculture
    "fish" -> Icons.Filled.SetMeal
    "sun" -> Icons.Filled.WbSunny
    "cat", "dog", "pet" -> Icons.Filled.Pets
    "ball", "bat" -> Icons.Filled.SportsBaseball
    "house" -> Icons.Filled.Home
    "tree" -> Icons.Filled.Park
    "flower", "lotus" -> Icons.Filled.LocalFlorist
    "moon" -> Icons.Filled.NightsStay
    "water" -> Icons.Filled.WaterDrop
    "boat" -> Icons.Filled.Sailing
    "star" -> Icons.Filled.Star
    else -> null
}

/** Small slate section label ("Reading Strengths"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, style = AksharType.LabelMd, color = AksharColors.TextSecondary, modifier = modifier)

/** Sage check + label (Reading Strengths). */
@Composable
fun CheckItem(text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
        Icon(Icons.Filled.CheckCircle, null, tint = AksharColors.SageGreen, modifier = Modifier.size(20.dp))
        Text(text, style = AksharType.BodyMd, color = AksharColors.TextPrimary)
    }
}

/** Coral-on-cream pill (Support Areas). Gentle, never red. */
@Composable
fun SupportPill(text: String, modifier: Modifier = Modifier) =
    PillBadge(text, modifier, container = AksharColors.SecondarySoft, content = AksharColors.SoftCoral)

/** "Coming soon" on pitch-only screens and Export PDF (DESIGN_CHANGES #9, #10). */
@Composable
fun ComingSoonPill(modifier: Modifier = Modifier) =
    PillBadge("Coming soon", modifier, container = AksharColors.SecondarySoft, content = AksharColors.OnSecondarySoft)

/** Big selectable chip (onboarding age/class, language choice). */
@Composable
fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = AksharType.TitleSm,
) {
    Box(
        modifier
            .sizeIn(minWidth = Sizes.ChoiceChip, minHeight = Sizes.ChoiceChip)
            .clip(Shapes.Default)
            .background(if (selected) AksharColors.PrimarySoft else AksharColors.Surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Default)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = style, color = if (selected) AksharColors.Primary else AksharColors.TextPrimary) }
}

/** English line with a smaller Hindi line under it. */
@Composable
fun BilingualText(
    say: Say,
    modifier: Modifier = Modifier,
    style: TextStyle = AksharType.BodyMd,
    color: Color = AksharColors.TextPrimary,
    align: Alignment.Horizontal = Alignment.Start,
) {
    Column(modifier, horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val (main, second) = bilingualLines(say.en, say.hi, LocalAppLanguage.current)
        val center = if (align == Alignment.CenterHorizontally) androidx.compose.ui.text.style.TextAlign.Center else null
        Text(main, style = if (main == say.hi) AksharType.BodyHindi.copy(fontSize = style.fontSize, lineHeight = style.lineHeight) else style, color = color, textAlign = center)
        if (second != null) Text(second, style = AksharType.BodyHindi, color = AksharColors.TextSecondary, textAlign = center)
    }
}

/** Full-width settings-style row with an icon and a chevron (parent area). */
@Composable
fun NavRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AksharColors.TextPrimary,
    trailing: @Composable () -> Unit = {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = AksharColors.TextSecondary)
    },
) {
    Row(
        modifier.then(Modifier.guideTarget(text)).fillMaxWidth().heightIn(min = Spacing.TouchTarget).clip(Shapes.Default)
            .background(AksharColors.Surface).border(1.dp, AksharColors.SurfaceBorder, Shapes.Default)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Text(text, style = AksharType.LabelLg, color = tint, modifier = Modifier.weight(1f))
        trailing()
    }
}

/**
 * Small round icon button for child screens: a picture instead of words, so a child who reads
 * little isn't faced with a row of text buttons. 56 dp (touch target >= 48 dp); [contentDescription]
 * is read by TalkBack. [highlight] marks the one to press next (amber, e.g. Next once a letter is done).
 */
@Composable
fun IconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    enabled: Boolean = true,
) {
    // TalkBack reads the label in the family's language (CT-18).
    val label = tr(contentDescription)
    Box(
        modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (highlight) AksharColors.Secondary else AksharColors.Surface)
            .border(if (highlight) 0.dp else 1.dp, if (highlight) AksharColors.Secondary else AksharColors.SurfaceBorder, CircleShape)
            .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, null,
            tint = when {
                highlight -> AksharColors.OnSecondary
                enabled -> AksharColors.Primary
                else -> AksharColors.TextSecondary.copy(alpha = 0.4f)
            },
            modifier = Modifier.size(28.dp),
        )
    }
}

/** A row of [IconAction]s, spread evenly across the bottom of the screen. */
@Composable
fun IconActionRow(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * One small pill that shows the current choice ("a – z") and opens a short list on tap, in place
 * of a whole row of chips at the top of a screen.
 */
@Composable
fun <T> CompactPicker(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val what = tr(contentDescription)
    Box(modifier) {
        Row(
            Modifier
                .heightIn(min = Spacing.TouchTarget)
                .clip(Shapes.Full)
                .background(AksharColors.PrimarySoft)
                .clickable(role = Role.Button, onClickLabel = what) { open = true }
                .semantics { this.contentDescription = "$what: ${label(selected)}" }
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(label(selected), style = AksharType.TitleSm, color = AksharColors.Primary)
            Icon(Icons.Filled.ArrowDropDown, null, tint = AksharColors.Primary)
        }
        androidx.compose.material3.DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = AksharColors.Surface,
        ) {
            options.forEach { o ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(label(o), style = AksharType.TitleSm, color = if (o == selected) AksharColors.Primary else AksharColors.TextPrimary) },
                    onClick = { open = false; onSelect(o) },
                    modifier = Modifier.heightIn(min = Spacing.TouchTarget),
                )
            }
        }
    }
}
