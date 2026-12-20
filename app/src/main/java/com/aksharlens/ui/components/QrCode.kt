package com.aksharlens.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aksharlens.data.qr.QrMatrix
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Sizes

/**
 * Real, scannable QR (ZXing, error correction H) on a white 12dp-radius frame with Ollie in
 * the middle (Stitch "Share"). Plain text only, so any camera reads it offline.
 */
@Composable
fun QrCode(text: String, size: Dp = Sizes.Qr, modifier: Modifier = Modifier, emblem: Dp = Sizes.QrEmblem) {
    val qrLabel = com.aksharlens.ui.components.tr("Teacher support QR code")
    val matrix = remember(text) { QrMatrix.encode(text) }
    Box(
        modifier
            .clip(Shapes.Sm)
            .background(AksharColors.Surface)
            .padding(10.dp)
            .semantics { contentDescription = qrLabel },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val cell = this.size.width / matrix.size
            for (y in 0 until matrix.size) for (x in 0 until matrix.size) {
                if (matrix[x, y]) drawRect(AksharColors.TextPrimary, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
        // Covers well under H-level's 30 % recovery budget.
        Box(Modifier.size(emblem + 6.dp).clip(Shapes.Full).background(AksharColors.Surface), contentAlignment = Alignment.Center) {
            Ollie(emblem)
        }
    }
}

/** Same QR as an Android bitmap (for "Save to Phone"). Dark modules in charcoal, 4-module quiet zone. */
fun qrBitmap(text: String, pixelsPerModule: Int = 8): Bitmap {
    val m = QrMatrix.encode(text)
    val quiet = 4
    val side = (m.size + quiet * 2) * pixelsPerModule
    val dark = AksharColors.TextPrimary.toArgb()
    val light = AksharColors.Surface.toArgb()
    val pixels = IntArray(side * side) { light }
    for (y in 0 until m.size) for (x in 0 until m.size) if (m[x, y]) {
        for (dy in 0 until pixelsPerModule) {
            val row = (quiet + y) * pixelsPerModule + dy
            val start = row * side + (quiet + x) * pixelsPerModule
            pixels.fill(dark, start, start + pixelsPerModule)
        }
    }
    return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
}
