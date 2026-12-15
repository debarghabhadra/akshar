package com.aksharlens.lens.ocr

import android.graphics.Bitmap
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.debug.DevLog
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * ONE OCR pass over an upright page bitmap (TASKS A6). The bundled ML Kit v2 Devanagari
 * recogniser reads the page first (it also reads Latin script). When that finds English lines,
 * the bundled Latin recogniser reads the same photo too and [OcrMerge] takes its English lines
 * (DECISIONS 2026-12-15). Works offline: both models are inside the APK. The caller decides WHEN
 * to run it (LensPipeline: once per page, never per frame).
 */
class MlKitPageReader {
    private val recognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    // Created on first use: Hindi-only pages never load the Latin model.
    private val latin by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    @Volatile private var latinUsed = false

    /** [bitmap] must already be upright; boxes come back in its pixel coordinates. */
    suspend fun read(bitmap: Bitmap, nowMs: Long): PageText {
        val started = System.currentTimeMillis()
        val image = InputImage.fromBitmap(bitmap, 0)
        var lines = toLines(recognizer.process(image).await())
        if (OcrMerge.hasEnglish(lines)) {
            val english = runCatching {
                latinUsed = true
                toLines(latin.process(image).await())
            }.onFailure { DevLog.w("lens", "English OCR pass skipped: ${it.message}") }.getOrNull()
            if (english != null) {
                lines = OcrMerge.merge(lines, english)
                DevLog.i("lens", "English OCR pass: ${english.size} lines merged")
            }
        }
        val page = OcrPageBuilder.build(pageId = 0, lines = lines, imageWidth = bitmap.width, imageHeight = bitmap.height, nowMs = nowMs)
        val ms = System.currentTimeMillis() - started
        DevLog.i("lens", "OCR ${bitmap.width}x${bitmap.height}: ${page.lines.size} lines, ${page.words.size} words in $ms ms")
        DevLog.metric("lens.ocrMs", ms.toString())
        return page
    }

    fun close() {
        recognizer.close()
        if (latinUsed) latin.close()
    }

    private fun toLines(text: Text): List<OcrLine> = text.textBlocks.flatMap { block ->
        block.lines.map { line ->
            OcrLine(
                line.elements.mapNotNull { el ->
                    val b = el.boundingBox ?: return@mapNotNull null
                    // Drop words ML Kit itself doubts (decorative fonts, pictures); 0 = not reported.
                    if (el.confidence > 0f && el.confidence < MIN_CONFIDENCE) return@mapNotNull null
                    OcrWord(el.text, b.left, b.top, b.right, b.bottom)
                },
            )
        }
    }
}

private const val MIN_CONFIDENCE = 0.4f

private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
