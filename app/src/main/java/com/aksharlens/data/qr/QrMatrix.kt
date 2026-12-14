package com.aksharlens.data.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Square QR module grid. `get(x, y)` is true for a dark module. Pure Kotlin + ZXing core. */
class QrMatrix(val size: Int, private val dark: BooleanArray) {
    operator fun get(x: Int, y: Int): Boolean = dark[y * size + x]

    companion object {
        /**
         * High error correction (H, ~30 %) so the owl emblem in the middle can cover a few
         * modules and the code still scans. Margin is 1 module; the UI adds its own white frame.
         */
        fun encode(text: String): QrMatrix {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H,
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1,
            )
            val bits = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
            val n = bits.width
            return QrMatrix(n, BooleanArray(n * n) { i -> bits.get(i % n, i / n) })
        }
    }
}
