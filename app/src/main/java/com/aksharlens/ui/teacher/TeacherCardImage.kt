package com.aksharlens.ui.teacher

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withTranslation
import com.aksharlens.R
import com.aksharlens.core.debug.DevLog
import com.aksharlens.ui.components.qrBitmap
import com.aksharlens.ui.theme.AksharColors

/**
 * Draws the classroom card (title, tips, strengths, QR, footer) to a PNG and saves it to
 * Pictures/Akshar with MediaStore (TASKS C7). Needs no permission on Android 10+.
 * On Android 8-9 it returns false and the screen says so; we never ask for storage permission.
 */
object TeacherCardImage {
    private const val W = 1080
    private const val PAD = 64f

    /**
     * [helpsHeading] and [strengthsLabel] come already in the family's language, and [hindiFont]
     * draws a Hindi card with the family's Hindi letters (audit3): the saved picture matches the
     * screen instead of mixing English headings and fallback Devanagari into a Hindi card.
     */
    fun render(
        context: Context, title: String, heading: String, tips: List<String>, strengths: List<String>, qrText: String, footer: String,
        helpsHeading: String = "What helps most",
        strengthsLabel: String = "Strengths",
        hindiFont: com.aksharlens.data.settings.HindiFont? = null,
    ): Bitmap {
        val (regularRes, boldRes) = when (hindiFont) {
            null -> R.font.lexend_400 to R.font.lexend_700
            com.aksharlens.data.settings.HindiFont.NOTO -> R.font.noto_devanagari_400 to R.font.noto_devanagari_700
            com.aksharlens.data.settings.HindiFont.BALOO -> R.font.baloo2_400 to R.font.baloo2_700
            com.aksharlens.data.settings.HindiFont.MUKTA -> R.font.mukta_400 to R.font.mukta_700
        }
        val lexend = runCatching { ResourcesCompat.getFont(context, regularRes) }.getOrNull() ?: Typeface.DEFAULT
        val lexendBold = runCatching { ResourcesCompat.getFont(context, boldRes) }.getOrNull() ?: Typeface.create(lexend, Typeface.BOLD)
        fun paint(sizePx: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sizePx; this.color = color; typeface = if (bold) lexendBold else lexend
        }
        val textW = (W - 2 * PAD).toInt()
        fun layout(text: String, p: TextPaint) = StaticLayout.Builder.obtain(text, 0, text.length, p, textW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.4f).build()

        val primary = AksharColors.TextPrimary.toArgb()
        val secondary = AksharColors.TextSecondary.toArgb()
        val blocks = buildList {
            add(layout(title, paint(44f, AksharColors.Primary.toArgb(), bold = true)))
            add(layout(heading, paint(52f, primary, bold = true)))
            add(layout(helpsHeading, paint(36f, secondary, bold = true)))
            tips.forEach { add(layout("•  $it", paint(38f, primary))) }
            if (strengths.isNotEmpty()) add(layout("$strengthsLabel: " + strengths.joinToString(", "), paint(38f, AksharColors.SageGreen.toArgb(), bold = true)))
        }
        val qr = qrBitmap(qrText, pixelsPerModule = 10)
        val qrSide = 560
        val footerLayout = layout(footer, paint(30f, secondary))
        val height = (PAD * 2 + blocks.sumOf { it.height + 28 } + qrSide + 40 + footerLayout.height).toInt()

        val bmp = createBitmap(W, height)
        val c = Canvas(bmp)
        c.drawColor(AksharColors.Background.toArgb())
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AksharColors.Surface.toArgb() }
        c.drawRoundRect(RectF(24f, 24f, W - 24f, height - 24f), 40f, 40f, card)
        var y = PAD
        blocks.forEach { l -> c.withTranslation(PAD, y) { l.draw(this) }; y += l.height + 28 }
        c.drawBitmap(qr.scale(qrSide, qrSide, filter = false), (W - qrSide) / 2f, y, null)
        y += qrSide + 40
        c.withTranslation(PAD, y) { footerLayout.draw(this) }
        return bmp
    }

    /** Returns true when the PNG was saved. */
    fun saveToPictures(context: Context, bitmap: Bitmap, fileName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Akshar")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return false
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            DevLog.i("ui", "teacher card saved to Pictures/Akshar")
            true
        }.getOrElse { DevLog.e("ui", "teacher card not saved", it); false }
    }
}
