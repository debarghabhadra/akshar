package com.aksharlens.language.matra

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.ColourRole
import com.aksharlens.core.contracts.DecodedWord
import com.aksharlens.core.contracts.Glyph
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.MatraSpec
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Gap between the blocks of one akshara; aksharas are [MatraSpec.BLOCK_GAP_DP] apart. */
private const val INNER_GAP_DP = 4

/**
 * FROZEN SIGNATURE (used by Track A's lens overlay and Track C's Teach Ollie screen).
 * TRACK B owns the body (TASKS B5), timing rules in [MatraMotion]:
 *  - 44dp blocks in spoken order, coloured by [MatraSpec]; one akshara's blocks stay together on a row.
 *  - staggered entry (60 ms apart); a left ि starts in its written place, then slides to its spoken
 *    place (≤ 400 ms, once); caption "written first, said after".
 *  - conjuncts (क्ष, त्र, ज्ञ …) have a dashed outline; ं ँ ः are drawn on ◌.
 *  - reduced motion (system animator scale 0): everything shown at once, no movement.
 *  - tap a block → [onSpeakGlyph]; speaker button → [onSpeakWord].
 *
 * Stitch "live_lens_ar_reading" popover: white card, 20dp radius, 8dp gap, speaker button on the
 * right, phonetic line below.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatraBreakdownCard(
    word: DecodedWord,
    onSpeakWord: () -> Unit,
    onSpeakGlyph: (Glyph) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val reduceMotion = rememberReduceMotion()
    val total = word.syllables.sumOf { it.glyphs.size }
    val showCaption = MatraMotion.hasLeftMatra(word)

    Column(
        modifier
            .widthIn(max = 340.dp)
            .shadow(12.dp, shape)
            .clip(shape)
            .background(AksharColors.Surface)
            .border(1.dp, AksharColors.SurfaceBorder, shape)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        key(word) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    Modifier.weight(1f, fill = false),
                    horizontalArrangement = Arrangement.spacedBy(MatraSpec.BLOCK_GAP_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(MatraSpec.BLOCK_GAP_DP.dp),
                ) {
                    var order = 0
                    word.syllables.forEach { syllable ->
                        val glyphs = syllable.glyphs.sortedBy { it.spokenIndex }
                        val shifts = MatraMotion.slotShifts(glyphs)
                        val first = order
                        order += glyphs.size
                        Row(horizontalArrangement = Arrangement.spacedBy(INNER_GAP_DP.dp)) {
                            glyphs.forEachIndexed { i, g ->
                                AnimatedGlyphBlock(
                                    glyph = g,
                                    lang = word.lang,
                                    entryIndex = first + i,
                                    slotShift = shifts[i],
                                    total = total,
                                    reduceMotion = reduceMotion,
                                    onClick = { onSpeakGlyph(g) },
                                )
                            }
                        }
                    }
                }
                IconButton(
                    onClick = onSpeakWord,
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(AksharColors.PrimarySoft),
                ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, com.aksharlens.ui.components.tr("Listen to ${word.original}"), tint = AksharColors.Primary) }
            }
            // The Latin sound guide (ki • taa • b) helps English readers; a Hindi-only family
            // reads the coloured parts above instead.
            if (com.aksharlens.ui.components.LocalAppLanguage.current != com.aksharlens.data.settings.AppLanguage.HINDI) {
                Text(
                    word.phoneticGuide,
                    style = AksharType.LabelLg,
                    color = AksharColors.TextSecondary,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            if (showCaption) LeftMatraCaption(total, reduceMotion)
        }
    }
}

@Composable
private fun AnimatedGlyphBlock(
    glyph: Glyph,
    lang: Lang,
    entryIndex: Int,
    slotShift: Int,
    total: Int,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val slotPx = with(LocalDensity.current) { (MatraSpec.BLOCK_SIZE_DP + INNER_GAP_DP).dp.toPx() }
    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val shift = remember { Animatable(if (reduceMotion) 0f else slotShift.toFloat()) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            appear.snapTo(1f)
            shift.snapTo(0f)
            return@LaunchedEffect
        }
        launch {
            delay(MatraMotion.entryDelayMs(entryIndex))
            appear.animateTo(1f, tween(MatraMotion.BLOCK_ENTER_MS, easing = FastOutSlowInEasing))
        }
        if (slotShift != 0) {
            delay(MatraMotion.slideDelayMs(total))
            shift.animateTo(0f, tween(MatraSpec.LEFT_MATRA_SLIDE_MS, easing = FastOutSlowInEasing))
        }
    }
    GlyphBlock(
        glyph = glyph,
        lang = lang,
        onClick = onClick,
        modifier = Modifier.graphicsLayer {
            alpha = appear.value
            val s = 0.85f + 0.15f * appear.value
            scaleX = s
            scaleY = s
            translationX = shift.value * slotPx
        },
    )
}

@Composable
private fun GlyphBlock(glyph: Glyph, lang: Lang, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val listenLabel = com.aksharlens.ui.components.tr("Listen to {0}").replace("{0}", glyph.text)
    val bg = Color(MatraSpec.colourFor(glyph))
    val fg = if (MatraMotion.usesDarkText(glyph)) AksharColors.TextPrimary else AksharColors.OnPrimary
    val blockShape = RoundedCornerShape(MatraSpec.BLOCK_RADIUS_DP.dp)
    val isLatin = glyph.role == ColourRole.LATIN_SYLLABLE || lang == Lang.ENGLISH
    val base = modifier
        .height(MatraSpec.BLOCK_SIZE_DP.dp)
        .widthIn(min = MatraSpec.BLOCK_SIZE_DP.dp)
        .clip(blockShape)
        .background(bg)
        .let { if (glyph.role == ColourRole.CONJUNCT) it.dashedOutline(fg) else it }
        .clickable(onClick = onClick)
        .semantics { contentDescription = listenLabel }
        .padding(horizontal = if (isLatin) 10.dp else 0.dp)
    Box(base, contentAlignment = Alignment.Center) {
        Text(
            MatraMotion.blockText(glyph),
            style = if (isLatin) AksharType.HeadlineMd else AksharType.HeadlineMd.copy(fontFamily = com.aksharlens.ui.theme.AppFonts.hindi),
            color = fg,
        )
    }
}

/** Dashed inner outline marking a conjunct (क्ष, त्र, ज्ञ …) as one joined block. */
private fun Modifier.dashedOutline(color: Color): Modifier = drawWithContent {
    drawContent()
    val stroke = 2.dp.toPx()
    val inset = 4.dp.toPx()
    drawRoundRect(
        color = color.copy(alpha = 0.9f),
        topLeft = Offset(inset, inset),
        size = Size(size.width - 2 * inset, size.height - 2 * inset),
        cornerRadius = CornerRadius((MatraSpec.BLOCK_RADIUS_DP - 3).dp.toPx()),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

@Composable
private fun LeftMatraCaption(total: Int, reduceMotion: Boolean) {
    val alpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) { alpha.snapTo(1f); return@LaunchedEffect }
        delay(MatraMotion.slideDelayMs(total) + MatraSpec.LEFT_MATRA_SLIDE_MS)
        alpha.animateTo(1f, tween(MatraMotion.CAPTION_FADE_MS))
    }
    Row(
        Modifier.padding(top = 8.dp).graphicsLayer { this.alpha = alpha.value },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(AksharColors.SoftCoral),
            contentAlignment = Alignment.Center,
        ) { Text("◌ि", style = AksharType.LabelMd.copy(fontFamily = com.aksharlens.ui.theme.AppFonts.hindi), color = AksharColors.TextPrimary) }
        com.aksharlens.ui.components.Text(MatraMotion.LEFT_MATRA_CAPTION, style = AksharType.LabelMd, color = AksharColors.TextSecondary)
    }
}

/** true when the phone's "Remove animations" (animator duration scale 0) is on. */
@Composable
private fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}
