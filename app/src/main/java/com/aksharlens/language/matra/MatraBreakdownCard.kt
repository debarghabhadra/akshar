package com.aksharlens.language.matra

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.ColourRole
import com.aksharlens.core.contracts.DecodedWord
import com.aksharlens.core.contracts.Glyph
import com.aksharlens.core.contracts.MatraSpec
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType

/**
 * FROZEN SIGNATURE (used by Track A's lens overlay and Track C's Teach Ollie screen).
 * TRACK B owns the body: left-ि slide animation, conjunct dashed outline, staggered entry,
 * modifier badges, "written first, said after" caption, reduced-motion support.
 *
 * Stitch "live_lens_ar_reading" popover: white card, 20dp radius, 44dp blocks, 8dp gap,
 * speaker button on the right, phonetic line below.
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                Modifier.weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(MatraSpec.BLOCK_GAP_DP.dp),
                verticalArrangement = Arrangement.spacedBy(MatraSpec.BLOCK_GAP_DP.dp),
            ) {
                word.glyphs.forEach { g -> GlyphBlock(g, onClick = { onSpeakGlyph(g) }) }
            }
            IconButton(
                onClick = onSpeakWord,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(AksharColors.PrimarySoft),
            ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Listen to ${word.original}", tint = AksharColors.Primary) }
        }
        Text(
            word.phoneticGuide,
            style = AksharType.LabelLg,
            color = AksharColors.TextSecondary,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun GlyphBlock(glyph: Glyph, onClick: () -> Unit) {
    val bg = Color(MatraSpec.colourFor(glyph))
    val fg = if (glyph.role == ColourRole.MATRA) AksharColors.TextPrimary else AksharColors.OnPrimary
    Box(
        Modifier
            .size(MatraSpec.BLOCK_SIZE_DP.dp)
            .clip(RoundedCornerShape(MatraSpec.BLOCK_RADIUS_DP.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph.displayText, style = AksharType.HeadlineMd.copy(fontFamily = com.aksharlens.ui.theme.NotoDevanagari), color = fg)
    }
}
