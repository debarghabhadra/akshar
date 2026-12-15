package com.aksharlens.lens.ocr

import android.graphics.Bitmap
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.debug.DevLog
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * ONE OCR pass over an upright page bitmap (TASKS A6), with the bundled ML Kit v2 Devanagari
 * recogniser, which also reads Latin script (DECISIONS 2026-12-15). Works offline: the model is
 * inside the APK. The caller decides WHEN to run it (LensPipeline: once per page, never per frame).
 */
class MlKitPageReader {
    private val recognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())

    /** [bitmap] must already be upright; boxes come back in its pixel coordinates. */
    suspend fun read(bitmap: Bitmap, nowMs: Long): PageText {
        val started = System.currentTimeMillis()
        val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val page = OcrPageBuilder.build(pageId = 0, lines = toLines(text), imageWidth = bitmap.width, imageHeight = bitmap.height, nowMs = nowMs)
        val ms = System.currentTimeMillis() - started
        DevLog.i("lens", "OCR ${bitmap.width}x${bitmap.height}: ${page.lines.size} lines, ${page.words.size} words in $ms ms")
        DevLog.metric("lens.ocrMs", ms.toString())
        return page
    }

    fun close() = recognizer.close()

    private fun toLines(text: Text): List<OcrLine> = text.textBlocks.flatMap { block ->
        block.lines.map { line ->
            OcrLine(
                line.elements.mapNotNull { el ->
                    val b = el.boundingBox ?: return@mapNotNull null
                    OcrWord(el.text, b.left, b.top, b.right, b.bottom)
                },
            )
        }
    }
}

private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
