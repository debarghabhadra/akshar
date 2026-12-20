package com.aksharlens.lens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.lifecycle.LifecycleOwner
import com.aksharlens.core.contracts.DwellDetector
import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.FingerTip
import com.aksharlens.core.contracts.LensEngine
import com.aksharlens.core.contracts.LensState
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.contracts.NPoint
import com.aksharlens.core.contracts.PageText
import com.aksharlens.core.contracts.WordLocator
import com.aksharlens.core.debug.DevLog
import com.aksharlens.lens.camera.CameraUseCases
import com.aksharlens.lens.camera.ExposureControl
import com.aksharlens.lens.demo.DemoFiles
import com.aksharlens.lens.hand.HandTracker
import com.aksharlens.lens.ocr.MlKitPageReader
import com.aksharlens.lens.pipeline.LensPipeline
import com.aksharlens.lens.tracking.LumaFrame
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The live lens (TASKS A8): camera -> OCR once per page -> page tracking -> hand -> line/word -> dwell.
 *
 * Threads: CameraX calls [analyze] on one background executor; MediaPipe answers on its own
 * thread; ML Kit runs off the analysis thread. All decisions happen in [LensPipeline] under
 * [lock], so nothing heavy ever runs on the main thread and the preview stays smooth.
 */
class CameraLensEngine(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val scope: CoroutineScope,
    locator: WordLocator,
    dwell: DwellDetector,
) : LensEngine, DemoRecordable, TorchControl, TrackingQuality {

    private val lock = Any()
    private val pipeline = LensPipeline(locator, dwell)
    private val _state = MutableStateFlow(LensState())
    override val state: StateFlow<LensState> = _state.asStateFlow()
    private val _dwell = MutableSharedFlow<DwellEvent>(extraBufferCapacity = 8)
    override val dwellEvents: Flow<DwellEvent> = _dwell.asSharedFlow()

    private val closed = AtomicBoolean(false)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "lens-analysis") }
    private val ocr = MlKitPageReader()
    // OCR runs on Dispatchers.Default; the reader is freed only after the read in flight ends (CT-04).
    private val ocrGuard = com.aksharlens.core.InUseCloser { ocr.close() }
    // Created on the analysis thread with the first frame: loading the model must not block the UI.
    private var hand: HandTracker? = null
    private var analysis: ImageAnalysis? = null
    private var still: ImageCapture? = null
    private var camera: androidx.camera.core.Camera? = null
    // Dim-light boost and exposure lock once a page is read (RISKS R1). Set on the main thread.
    @Volatile private var exposure: ExposureControl? = null
    private val _torchAvailable = MutableStateFlow(false)
    override val torchAvailable: StateFlow<Boolean> = _torchAvailable.asStateFlow()
    private val _torchOn = MutableStateFlow(false)
    override val torchOn: StateFlow<Boolean> = _torchOn.asStateFlow()

    // Reused frame buffer (analysis thread only).
    private var frame: Bitmap? = null
    private var lastStatus: LensStatus? = null
    // Last OCR'd frame (for the demo recorder) and an active recording, both guarded by [lock].
    private var ocrFrame: Bitmap? = null
    private var recordStart: Long? = null
    private var recordUntil = 0L
    private var recordPage: PageText? = null
    private var recordPhoto: Bitmap? = null
    private val recordPath = ArrayList<Pair<Long, FingerTip?>>()
    private val _recording = MutableStateFlow(false)
    override val recordingDemo: StateFlow<Boolean> = _recording.asStateFlow()

    // Backup finger finder for when MediaPipe sees no hand (only a finger in the picture).
    private val skinFinder = com.aksharlens.lens.hand.SkinFingerFinder()
    private val skinGate = com.aksharlens.lens.hand.MotionGate()
    @Volatile private var lastHandTipMs = 0L
    // The latest colour-based tip (analysis thread writes, MediaPipe thread reads).
    @Volatile private var skinTip: Pair<Long, NPoint>? = null
    private val skinFps = RateCounter("lens.skinTips")

    private val fps = RateCounter("lens.fps")
    private val _recovering = MutableStateFlow(false)
    override val recovering: StateFlow<Boolean> = _recovering.asStateFlow()
    private var lastMetricsMs = 0L
    // First read: from the preview frame at once, then refined from a sharp still photo.
    private var refineAsked = false
    private val handFps = RateCounter("lens.handFps")

    init {
        scope.launch(Dispatchers.Main) {
            val useCase = CameraUseCases.analysis(executor, ::analyze)
            analysis = useCase
            if (!closed.get()) {
                camera = CameraUseCases.bind(context, owner, useCase)
                _torchAvailable.value = camera?.cameraInfo?.hasFlashUnit() == true
                exposure = camera?.let { cam -> runCatching { ExposureControl(cam) }.getOrNull() }
                // Optional high-resolution still for OCR. If this phone can't add it, OCR uses
                // the analysis frame instead.
                if (camera != null && !closed.get()) {
                    val capture = CameraUseCases.still()
                    if (CameraUseCases.bind(context, owner, capture) != null) {
                        still = capture
                        // close() may have run while this bind was in flight and missed it.
                        if (closed.get()) CameraUseCases.unbind(context, capture)
                    }
                }
            }
        }
    }

    private fun analyze(image: ImageProxy) {
        if (closed.get()) {
            image.close()
            return
        }
        val rotation: Int
        val src: Bitmap
        try {
            rotation = image.imageInfo.rotationDegrees
            src = copyFrame(image)
        } catch (e: Exception) {
            DevLog.e(TAG, "frame copy failed", e)
            return
        } finally {
            image.close() // release the camera buffer as early as possible
        }

        try {
            val now = SystemClock.uptimeMillis()
            fps.tick(now)
            // Upright half-size copy for the hand model; tiny grey copy for light/stillness/tracking.
            val small = transform(src, rotation, 0.5f)
            val tracker = hand ?: HandTracker(context) { tip, _ ->
                // A missed hand is not sent here: the backup finder below decides then.
                if (tip != null) {
                    val t = SystemClock.uptimeMillis()
                    lastHandTipMs = t
                    onFinger(refine(tip, t))
                }
            }.also {
                hand = it
                if (!it.available) DevLog.w(TAG, "no hand tracking: tap a word instead")
            }
            tracker.submit(small)
            val tiny = small.scale(small.width / 4, small.height / 4)
            val px = IntArray(tiny.width * tiny.height)
            tiny.getPixels(px, 0, tiny.width, 0, 0, tiny.width, tiny.height)
            val luma = LumaFrame.fromArgb(tiny.width, tiny.height, px)
            val tw = tiny.width
            val th = tiny.height
            tiny.recycle()
            // The finger's far end by colour, every frame: MediaPipe's own tip is often a line or
            // two too low when the camera looks straight down on the hand, so it is refined with
            // this; and when MediaPipe sees no hand (palm out of view) this is used alone.
            val found = skinFinder.find(tw, th, px)
            skinTip = found?.let { now to it }
            if (now - lastHandTipMs > HAND_GRACE_MS) {
                val tip = skinGate.accept(found, now)
                if (tip != null) skinFps.tick(now)
                onFinger(tip?.let { FingerTip(it, confidence = 0.5f, timestampMs = now) })
            }

            val (wantOcr, pageKnown) = synchronized(lock) {
                val want = pipeline.onFrame(luma, now)
                if (want) pipeline.onOcrStarted(now)
                publish()
                want to (pipeline.state.status == LensStatus.TRACKING || pipeline.state.status == LensStatus.NO_HAND)
            }
            exposure?.onFrame(luma.mean(), pageKnown, now)
            if (wantOcr) {
                val quick = synchronized(lock) { pipeline.referencePage == null }
                runOcr(transform(src, rotation, 1f), luma, quick)
            }
        } catch (e: Exception) {
            DevLog.e(TAG, "frame analysis failed", e)
        }
    }

    private fun runOcr(fallback: Bitmap, keyframe: LumaFrame, quick: Boolean = false) {
        DevLog.i(TAG, "OCR pass started")
        scope.launch(Dispatchers.Default) {
            if (!ocrGuard.acquire()) { fallback.recycle(); return@launch }
            try { ocrPass(fallback, keyframe, quick) } finally { ocrGuard.release() }
        }
    }

    private suspend fun ocrPass(fallback: Bitmap, keyframe: LumaFrame, quick: Boolean) {
        run {
            val shot = if (quick) null else still?.let { withTimeoutOrNull(STILL_TIMEOUT_MS) { takeStill(it) } }
            val photo = shot?.takeIf { sameView(it, fallback) }
            if (shot != null && photo == null) shot.recycle()
            val upright: Bitmap
            val key: LumaFrame
            if (photo != null) {
                fallback.recycle()
                upright = photo
                // The photo comes a moment after the analysis frame. Track against the photo
                // itself (same 4:3 view, same tiny size) so the word boxes and the keyframe
                // always show the page at the same instant.
                key = runCatching { lumaOf(photo, keyframe.width, keyframe.height).toneMatchedTo(keyframe) }
                    .getOrDefault(keyframe)
            } else {
                upright = fallback
                key = keyframe
            }
            try {
                val page = ocr.read(upright, SystemClock.uptimeMillis())
                val keep = synchronized(lock) {
                    val accepted = pipeline.onOcrResult(page, key, SystemClock.uptimeMillis())
                    if (quick && accepted && still != null && !refineAsked) {
                        refineAsked = true
                        DevLog.i(TAG, "quick first read done; refining from a still photo")
                        pipeline.requestRefine(SystemClock.uptimeMillis())
                    }
                    publish()
                    if (accepted && recordStart == null) {
                        // Keep this photo for the demo recorder; drop the previous one.
                        ocrFrame?.takeIf { it !== recordPhoto }?.recycle()
                        ocrFrame = upright
                        true
                    } else {
                        false
                    }
                }
                if (!keep) upright.recycle()
                if (page.isEmpty) DevLog.i(TAG, "OCR found no text; will retry")
            } catch (e: Exception) {
                DevLog.e(TAG, "OCR failed", e)
                upright.recycle()
                synchronized(lock) {
                    pipeline.onOcrFailed(SystemClock.uptimeMillis())
                    publish()
                }
            }
        }
    }

    /** True if the photo has the analysis frame's shape; normalised boxes only match then. */
    private fun sameView(photo: Bitmap, frame: Bitmap): Boolean {
        val a = photo.width.toFloat() / photo.height
        val b = frame.width.toFloat() / frame.height
        return if (kotlin.math.abs(a - b) <= 0.02f * b) {
            true
        } else {
            DevLog.w(TAG, "still photo ${photo.width}x${photo.height} has another shape; using the preview frame")
            false
        }
    }

    private fun lumaOf(bitmap: Bitmap, width: Int, height: Int): LumaFrame {
        val tiny = bitmap.scale(width, height)
        val px = IntArray(width * height)
        tiny.getPixels(px, 0, width, 0, 0, width, height)
        if (tiny !== bitmap) tiny.recycle()
        return LumaFrame.fromArgb(width, height, px)
    }

    /** One upright still photo (long side <= 2048 px), or null if the capture failed. */
    private suspend fun takeStill(capture: ImageCapture): Bitmap? = suspendCancellableCoroutine { cont ->
        try {
            capture.takePicture(
                Dispatchers.Default.asExecutor(),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val result = try {
                            val raw = image.toBitmap()
                            val rotation = image.imageInfo.rotationDegrees
                            val scale = minOf(1f, 2048f / maxOf(raw.width, raw.height))
                            transform(raw, rotation, scale).also { if (it !== raw) raw.recycle() }
                        } catch (e: Exception) {
                            DevLog.w(TAG, "still photo unusable: ${e.message}")
                            null
                        } finally {
                            image.close()
                        }
                        if (cont.isActive) cont.resume(result) else result?.recycle()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        DevLog.w(TAG, "still photo failed (${exception.imageCaptureError}); using the preview frame")
                        if (cont.isActive) cont.resume(null)
                    }
                },
            )
        } catch (e: Exception) {
            DevLog.w(TAG, "still photo not possible: ${e.message}")
            if (cont.isActive) cont.resume(null)
        }
    }

    /**
     * MediaPipe's tip, moved to the far end of the finger found by colour when both agree on
     * the same finger (the colour tip is the nail's edge, which is what touches the word).
     */
    private fun refine(tip: FingerTip, now: Long): FingerTip {
        val (at, p) = skinTip ?: return tip
        if (now - at > SKIN_FRESH_MS) return tip
        val d = kotlin.math.hypot(p.x - tip.position.x, p.y - tip.position.y)
        return if (d <= SKIN_AGREE) tip.copy(position = p) else tip
    }

    private fun onFinger(tip: FingerTip?) {
        if (closed.get()) return
        val now = SystemClock.uptimeMillis()
        handFps.tick(now)
        val event = synchronized(lock) {
            recordSample(tip, now)
            pipeline.onFinger(tip, now).also { publish() }
        }
        if (event != null) {
            if (event is DwellEvent.Completed) DevLog.d(TAG, "dwell completed: ${event.word.text}")
            _dwell.tryEmit(event)
        }
    }

    /** Call under [lock]. */
    private fun publish() {
        val s = pipeline.state
        _state.value = s
        val now = SystemClock.uptimeMillis()
        _recovering.value = pipeline.recovering(now)
        if (now - lastMetricsMs >= 1_000L) {
            lastMetricsMs = now
            pipeline.metrics.snapshot(now).forEach { (k, v) -> DevLog.metric(k, v) }
        }
        if (s.status != lastStatus) {
            lastStatus = s.status
            DevLog.i(TAG, "status ${s.status}")
            DevLog.metric("lens.status", s.status.name)
        }
    }

    override fun recordDemo(durationMs: Long): Boolean = synchronized(lock) {
        val page = pipeline.referencePage
        if (page == null || recordStart != null) return false
        recordStart = SystemClock.uptimeMillis()
        recordUntil = recordStart!! + durationMs
        recordPage = page
        recordPhoto = ocrFrame
        recordPath.clear()
        _recording.value = true
        DevLog.i(TAG, "demo recording started (${durationMs / 1000} s)")
        true
    }

    /** Call under [lock]. Fingertips are stored in the OCR photo's coordinates. */
    private fun recordSample(tip: FingerTip?, now: Long) {
        val start = recordStart ?: return
        val t = pipeline.pageTransform
        val local = tip?.let { it.copy(position = t.unmap(it.position), timestampMs = now - start) }
        recordPath += (now - start) to local
        if (now < recordUntil) return
        val page = recordPage!!
        val photo = recordPhoto
        val path = ArrayList(recordPath)
        recordStart = null
        recordPage = null
        recordPath.clear()
        scope.launch(Dispatchers.IO) {
            try {
                DemoFiles.save(context, photo, page, path)
            } catch (e: Exception) {
                DevLog.e(TAG, "demo recording could not be saved", e)
            } finally {
                synchronized(lock) { recordPhoto = null }
                _recording.value = false
            }
        }
    }

    override fun setTorch(on: Boolean) {
        val cam = camera ?: return
        if (!_torchAvailable.value) return
        cam.cameraControl.enableTorch(on)
        _torchOn.value = on
        exposure?.reset(SystemClock.uptimeMillis())
        DevLog.i(TAG, "torch ${if (on) "on" else "off"}")
    }

    override fun setPageLocked(locked: Boolean) {
        DevLog.i(TAG, if (locked) "page locked" else "page unlocked (rescan)")
        synchronized(lock) {
            pipeline.setLocked(locked, SystemClock.uptimeMillis())
            publish()
        }
    }

    /** "New page": drop the page that was read and read the next one from scratch. */
    override fun rescan() {
        DevLog.i(TAG, "new page: old page dropped, reading again")
        exposure?.reset(SystemClock.uptimeMillis())
        synchronized(lock) {
            pipeline.newPage(SystemClock.uptimeMillis())
            refineAsked = false // the new page gets its own sharper second read
            publish()
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        DevLog.i(TAG, "lens closed")
        val useCase = analysis
        val capture = still
        // Stop new frames first, then release the camera. The composition scope may already be
        // cancelled here, so unbind through the provider future on the main executor instead.
        useCase?.clearAnalyzer()
        val future = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                runCatching {
                    val provider = future.get()
                    if (useCase != null) provider.unbind(useCase)
                    if (capture != null) provider.unbind(capture)
                }
            },
            androidx.core.content.ContextCompat.getMainExecutor(context),
        )
        executor.execute {
            hand?.close()
            ocrGuard.close()
        }
        executor.shutdown()
    }

    /** Copies the RGBA frame into a reused bitmap (fast path), or lets CameraX convert it. */
    private fun copyFrame(image: ImageProxy): Bitmap {
        val plane = image.planes[0]
        val w = image.width
        val h = image.height
        if (plane.pixelStride == 4 && plane.rowStride == w * 4) {
            val bmp = frame?.takeIf { it.width == w && it.height == h }
                ?: createBitmap(w, h).also { frame = it }
            plane.buffer.rewind()
            bmp.copyPixelsFromBuffer(plane.buffer)
            return bmp
        }
        return image.toBitmap()
    }

    /** Rotates to upright and scales in one step. Always returns a new bitmap. */
    private fun transform(src: Bitmap, rotation: Int, scale: Float): Bitmap {
        // createBitmap may hand back src itself for an identity matrix; src is the reused camera
        // frame, and callers recycle what this returns. Always give them their own copy.
        if (rotation % 360 == 0 && scale == 1f) return src.copy(src.config ?: Bitmap.Config.ARGB_8888, false)
        val m = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation.toFloat())
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private class RateCounter(private val key: String) {
        private var windowStart = 0L
        private var count = 0
        fun tick(now: Long) {
            if (windowStart == 0L) windowStart = now
            count++
            if (now - windowStart >= 1_000) {
                DevLog.metric(key, (count * 1000 / (now - windowStart)).toString())
                windowStart = now
                count = 0
            }
        }
    }

    private companion object {
        const val TAG = "lens"
        const val STILL_TIMEOUT_MS = 2_500L
        /** After MediaPipe's last fingertip, wait this long before the colour-based backup takes over. */
        const val HAND_GRACE_MS = 250L
        /** A colour tip this recent and this close to MediaPipe's tip is the same finger. */
        const val SKIN_FRESH_MS = 200L
        const val SKIN_AGREE = 0.2f
    }
}
