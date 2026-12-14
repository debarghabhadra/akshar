package com.aksharlens.lens.hand

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.debug.DevLog
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean

/**
 * MediaPipe Hand Landmarker in LIVE_STREAM mode (TASKS A5). One hand, low confidence thresholds
 * (RISKS R4), GPU delegate with a CPU fallback. Landmark 8 = index fingertip, reported in the
 * normalised coordinates of the upright bitmap we pass in (the same space as PageText).
 *
 * At most one frame is in flight: [submit] returns false and drops the frame while busy, so a slow
 * phone never builds a queue. Results arrive on MediaPipe's thread via [onResult].
 */
class HandTracker(
    context: Context,
    private val onResult: (tip: FingerTip?, frameTimeMs: Long) -> Unit,
) {
    private val busy = AtomicBoolean(false)
    private var lastTs = 0L
    private val landmarker: HandLandmarker? = create(context, Delegate.GPU) ?: create(context, Delegate.CPU)

    val available: Boolean get() = landmarker != null

    /** [bitmap] must be upright (rotation already applied). Returns false if the frame was dropped. */
    fun submit(bitmap: Bitmap): Boolean {
        val lm = landmarker ?: return false
        if (!busy.compareAndSet(false, true)) return false
        var ts = SystemClock.uptimeMillis()
        if (ts <= lastTs) ts = lastTs + 1 // MediaPipe needs strictly increasing timestamps
        lastTs = ts
        return try {
            lm.detectAsync(BitmapImageBuilder(bitmap).build(), ts)
            true
        } catch (e: Exception) {
            busy.set(false)
            DevLog.e("lens", "hand detectAsync failed", e)
            false
        }
    }

    fun close() {
        try {
            landmarker?.close()
        } catch (e: Exception) {
            DevLog.w("lens", "hand close: ${e.message}")
        }
    }

    private fun handle(result: HandLandmarkerResult, timestampMs: Long) {
        busy.set(false)
        val hand = result.landmarks().firstOrNull()
        val tip = hand?.getOrNull(INDEX_TIP)?.let {
            FingerTip(NPoint(it.x(), it.y()), confidence = 1f, timestampMs = timestampMs)
        }
        onResult(tip, timestampMs)
    }

    private fun create(context: Context, delegate: Delegate): HandLandmarker? = try {
        val base = BaseOptions.builder()
            .setModelAssetPath(MODEL)
            .setDelegate(delegate)
            .build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(1)
            .setMinHandDetectionConfidence(0.3f)
            .setMinHandPresenceConfidence(0.3f)
            .setMinTrackingConfidence(0.3f)
            .setResultListener { result, _ -> handle(result, result.timestampMs()) }
            .setErrorListener { e ->
                busy.set(false)
                DevLog.e("lens", "hand tracker error", e)
            }
            .build()
        HandLandmarker.createFromOptions(context, options).also {
            DevLog.i("lens", "hand tracker ready on $delegate")
            DevLog.metric("lens.handDelegate", delegate.name)
        }
    } catch (e: Throwable) {
        DevLog.w("lens", "hand tracker unavailable on $delegate: ${e.message}")
        null
    }

    companion object {
        const val MODEL = "models/hand_landmarker.task"
        const val INDEX_TIP = 8
    }
}
