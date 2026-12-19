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
    // The full-resolution frame and its map to the small upright copy, kept for the eye close-ups
    // until the landmarker's answer for that frame arrives.
    private var lastSrc: Bitmap? = null
    private val lastMap = Matrix()
    private val inverse = Matrix()
    private var lastW = 1f
    private var lastH = 1f
    private var refinedOk = 0
    private var refinedTotal = 0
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
                            // Full resolution for the eye close-ups; the face landmarker gets a small copy.
                            .setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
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
        lastSrc = src
        // Upright, and no bigger than SMALL on its long side: the landmarker's input.
        val scale = minOf(1f, SMALL / maxOf(src.width, src.height).toFloat())
        rotate.reset()
        rotate.postRotate(rotation.toFloat())
        rect.set(0f, 0f, src.width.toFloat(), src.height.toFloat())
        rotate.mapRect(rect)
        rotate.postTranslate(-rect.left, -rect.top)
        rotate.postScale(scale, scale)
        lastMap.set(rotate)
        if (rotation == 0 && scale == 1f) { lastW = src.width.toFloat(); lastH = src.height.toFloat(); return src }
        rect.set(0f, 0f, src.width.toFloat(), src.height.toFloat())
        rotate.mapRect(rect)
        val out = reuse(uprightBuf, Math.round(rect.width()), Math.round(rect.height())).also { uprightBuf = it }
        lastW = out.width.toFloat(); lastH = out.height.toFloat()
        Canvas(out).drawBitmap(src, rotate, paint)
        return out
    }

    private fun reuse(b: Bitmap?, w: Int, h: Int): Bitmap =
        if (b != null && !b.isRecycled && b.width == w && b.height == h) b else createBitmap(w, h)

    private fun onResult(result: FaceLandmarkerResult, frameTs: Long) {
        val now = SystemClock.uptimeMillis()
        stats.result(inferMs = now - frameTs, lagMs = now - arrivedMs)
        if (closed.get()) { busy.set(false); return }
        stats.reportIfDue(now)?.let { r ->
            DevLog.metric("gaze.fps", r.fps.toString())
            DevLog.metric("gaze.inferMs", r.inferMs.toString())
            DevLog.metric("gaze.lagMs", r.lagMs.toString())
            if (debuggable) Log.d("AksharGaze", "camera=${r.cameraFps}fps samples=${r.fps}/s infer=${r.inferMs}ms lag=${r.lagMs}ms")
        }
        val face = result.faceLandmarks().firstOrNull()
        val pts = face?.map { p -> p.x() to p.y() }
        val base = pts?.let { GazeGeometry.sample(it, frameTs) }
        // The same frame's eyes again at full resolution, before the next frame can reuse its buffer.
        val sample = if (base != null && base.eyesOpen) base.copy(hr = refined(pts)) else base
        busy.set(false)
        if (sample != null) {
            refinedTotal++
            if (!sample.hr.isNaN()) refinedOk++
            if (refinedTotal >= 60) {
                DevLog.metric("gaze.refined", "${refinedOk * 100 / refinedTotal}%")
                refinedOk = 0; refinedTotal = 0
            }
        }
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

    /**
     * Iris position between the eye corners, measured on the full-resolution frame with
     * [IrisRefiner], averaged over both eyes; NaN if neither eye could be measured.
     */
    private fun refined(pts: List<Pair<Float, Float>>): Float {
        val src = lastSrc ?: return Float.NaN
        // Size of the picture the landmarks are normalised to (the small upright copy).
        val w = lastW
        val h = lastH
        if (!lastMap.invert(inverse)) return Float.NaN
        val scale = lastMap.mapRadius(1f).coerceAtLeast(1e-3f)
        val got = ArrayList<Float>(2)
        for (eye in listOf(GazeGeometry.RIGHT_EYE, GazeGeometry.LEFT_EYE)) {
            runCatching { eyeRatio(src, pts, eye, w, h, scale) }.getOrNull()?.let { got += it }
        }
        return if (got.isEmpty()) Float.NaN else got.average().toFloat()
    }

    private fun eyeRatio(src: Bitmap, pts: List<Pair<Float, Float>>, eye: GazeGeometry.EyeIdx, w: Float, h: Float, scale: Float): Float? {
        if (pts.size <= eye.ring.max()) return null
        // Upright corners: the further-left one is the origin, as in GazeGeometry.
        val (ax, ay) = pts[eye.a]; val (bx, by) = pts[eye.b]
        val left = if (ax <= bx) pts[eye.a] else pts[eye.b]
        val right = if (ax <= bx) pts[eye.b] else pts[eye.a]
        val (ix, iy) = pts[eye.iris]
        val r = eye.ring.map { k -> kotlin.math.hypot((pts[k].first - ix) * w, (pts[k].second - iy) * h) }.average().toFloat()
        val p = floatArrayOf(left.first * w, left.second * h, right.first * w, right.second * h, ix * w, iy * h)
        inverse.mapPoints(p)
        val rs = r / scale
        if (rs < 3f) return null
        val half = (2.4f * rs).toInt()
        val x0 = (p[4] - half).toInt().coerceIn(0, src.width - 1)
        val y0 = (p[5] - half).toInt().coerceIn(0, src.height - 1)
        val x1 = (p[4] + half).toInt().coerceIn(0, src.width - 1)
        val y1 = (p[5] + half).toInt().coerceIn(0, src.height - 1)
        val pw = x1 - x0 + 1; val ph = y1 - y0 + 1
        if (pw < 8 || ph < 8) return null
        val px = IntArray(pw * ph)
        src.getPixels(px, 0, pw, x0, y0, pw, ph)
        val gray = FloatArray(px.size) { k ->
            val c = px[k]
            0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)
        }
        val (cx, cy) = IrisRefiner.refine(gray, pw, ph, p[4] - x0, p[5] - y0, rs) ?: return null
        return GazeGeometry.ratioAlong(p[0], p[1], p[2], p[3], cx + x0, cy + y0)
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
        /** Long side of the picture the face landmarker sees (the old camera size). */
        const val SMALL = 640
    }
}

