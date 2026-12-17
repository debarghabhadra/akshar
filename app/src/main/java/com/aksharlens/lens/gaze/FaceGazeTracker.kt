package com.aksharlens.lens.gaze

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.LifecycleOwner
import android.util.Size
import com.aksharlens.core.debug.DevLog
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class GazeStatus { STARTING, NO_FACE, TRACKING, UNAVAILABLE }

/**
 * Front camera + MediaPipe Face Landmarker (bundled `face_landmarker.task`) for the Silent
 * Reading Check. Emits one [GazeSample] per processed frame: the horizontal iris position between
 * the eye corners, averaged over both eyes. Frames are processed in memory and never saved.
 * Runs off the main thread with at most one frame in flight, like the hand tracker.
 *
 * To keep up with the eyes, the frame copy and rotation reuse two bitmaps instead of making new
 * ones each frame, and if the screen ever falls behind, the oldest samples are dropped rather
 * than the newest. Once a second it reports frame rate, landmarker time and lag to Developer mode
 * (`gaze.fps`, `gaze.inferMs`, `gaze.lagMs`), and to Logcat in debug builds only (numbers only).
 */
class FaceGazeTracker(private val context: Context, owner: LifecycleOwner) {
    private val _samples = MutableSharedFlow<GazeSample>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val samples: SharedFlow<GazeSample> = _samples
    private val _status = MutableStateFlow(GazeStatus.STARTING)
    val status: StateFlow<GazeStatus> = _status.asStateFlow()

    private val executor: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "akshar-gaze") }
    private val closed = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)
    private var landmarker: FaceLandmarker? = null
    private var analysis: ImageAnalysis? = null
    private var lastTs = 0L
    private var noFaceStreak = 0

    // Reused frame buffers. Only touched on the gaze thread, and only while no frame is in flight
    // (the busy flag), so the landmarker never sees a bitmap being overwritten.
    private var srcBuf: Bitmap? = null
    private var uprightBuf: Bitmap? = null
    private val rotate = Matrix()
    private val rect = RectF()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    // Timing, for the once-a-second report. Arrival and submit times are uptime ms.
    @Volatile private var arrivedMs = 0L
    private val stats = GazeTiming()
    private val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    init {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (closed.get()) return@addListener
            try {
                val useCase = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                            .build(),
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                useCase.setAnalyzer(executor, ::analyze)
                future.get().bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, useCase)
                analysis = useCase
                DevLog.i(TAG, "front camera bound")
            } catch (e: Exception) {
                DevLog.e(TAG, "front camera bind failed", e)
                _status.value = GazeStatus.UNAVAILABLE
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun analyze(image: ImageProxy) {
        if (closed.get()) { image.close(); return }
        val lm = landmarker ?: create().also { landmarker = it }
        if (lm == null) { image.close(); _status.value = GazeStatus.UNAVAILABLE; return }
        val arrived = SystemClock.uptimeMillis()
        stats.frameArrived(arrived)
        if (!busy.compareAndSet(false, true)) { image.close(); return }
        val upright: Bitmap
        try {
            upright = uprightFrame(image)
        } catch (e: Exception) {
            busy.set(false)
            DevLog.e(TAG, "gaze frame copy failed", e)
            return
        } finally {
            image.close()
        }
        var ts = SystemClock.uptimeMillis()
        if (ts <= lastTs) ts = lastTs + 1
        lastTs = ts
        arrivedMs = arrived
        try {
            lm.detectAsync(BitmapImageBuilder(upright).build(), ts)
        } catch (e: Exception) {
            busy.set(false)
            DevLog.e(TAG, "face detectAsync failed", e)
        }
    }

    /**
     * The frame, upright. Copies the RGBA pixels into a reused bitmap when the rows have no
     * padding (otherwise falls back to [ImageProxy.toBitmap]), then rotates into another reused
     * bitmap. Same pixels as before, without two new bitmaps every frame.
     */
    private fun uprightFrame(image: ImageProxy): Bitmap {
        val rotation = image.imageInfo.rotationDegrees
        val plane = image.planes.firstOrNull()
        val w = image.width
        val h = image.height
        val crop = image.cropRect
        val src = if (plane != null && plane.pixelStride == 4 && plane.rowStride == w * 4 &&
            crop.left == 0 && crop.top == 0 && crop.width() == w && crop.height() == h
        ) {
            val b = reuse(srcBuf, w, h).also { srcBuf = it }
            val buf = plane.buffer
            buf.rewind()
            b.copyPixelsFromBuffer(buf)
            b
        } else {
            image.toBitmap()
        }
        if (rotation == 0) return src
        rotate.reset()
        rotate.postRotate(rotation.toFloat())
        rect.set(0f, 0f, src.width.toFloat(), src.height.toFloat())
        rotate.mapRect(rect)
        rotate.postTranslate(-rect.left, -rect.top)
        val out = reuse(uprightBuf, Math.round(rect.width()), Math.round(rect.height())).also { uprightBuf = it }
        Canvas(out).drawBitmap(src, rotate, paint)
        return out
    }

    private fun reuse(b: Bitmap?, w: Int, h: Int): Bitmap =
        if (b != null && !b.isRecycled && b.width == w && b.height == h) b else createBitmap(w, h)

    private fun onResult(result: FaceLandmarkerResult, frameTs: Long) {
        val now = SystemClock.uptimeMillis()
        stats.result(inferMs = now - frameTs, lagMs = now - arrivedMs)
        busy.set(false)
        if (closed.get()) return
        stats.reportIfDue(now)?.let { r ->
            DevLog.metric("gaze.fps", r.fps.toString())
            DevLog.metric("gaze.inferMs", r.inferMs.toString())
            DevLog.metric("gaze.lagMs", r.lagMs.toString())
            if (debuggable) Log.d("AksharGaze", "camera=${r.cameraFps}fps samples=${r.fps}/s infer=${r.inferMs}ms lag=${r.lagMs}ms")
        }
        val face = result.faceLandmarks().firstOrNull()
        val sample = face?.let { GazeGeometry.sample(it.map { p -> p.x() to p.y() }, frameTs) }
        if (sample == null) {
            noFaceStreak++
            if (noFaceStreak >= 5) _status.value = GazeStatus.NO_FACE
            _samples.tryEmit(GazeSample(frameTs, Float.NaN, faceFound = false, eyesOpen = false))
        } else {
            noFaceStreak = 0
            _status.value = GazeStatus.TRACKING
            _samples.tryEmit(sample)
        }
    }

    private fun create(): FaceLandmarker? = create(Delegate.GPU) ?: create(Delegate.CPU)

    private fun create(delegate: Delegate): FaceLandmarker? = try {
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).setDelegate(delegate).build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(0.4f)
            .setMinFacePresenceConfidence(0.4f)
            .setMinTrackingConfidence(0.4f)
            .setResultListener { r, _ -> onResult(r, r.timestampMs()) }
            .setErrorListener { e -> busy.set(false); DevLog.e(TAG, "face tracker error", e) }
            .build()
        FaceLandmarker.createFromOptions(context, options).also {
            DevLog.i(TAG, "face tracker ready on $delegate")
            DevLog.metric("gaze.delegate", delegate.name)
        }
    } catch (e: Throwable) {
        DevLog.w(TAG, "face tracker unavailable on $delegate: ${e.message}")
        null
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        val useCase = analysis
        useCase?.clearAnalyzer()
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ runCatching { if (useCase != null) future.get().unbind(useCase) } }, ContextCompat.getMainExecutor(context))
        executor.execute { runCatching { landmarker?.close() } }
        executor.shutdown()
        DevLog.i(TAG, "gaze tracker closed")
    }

    private companion object {
        const val TAG = "lens"
        const val MODEL = "models/face_landmarker.task"
    }
}

