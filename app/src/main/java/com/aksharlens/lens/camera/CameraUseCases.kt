package com.aksharlens.lens.camera

import android.content.Context
import android.util.Size
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.aksharlens.core.debug.DevLog
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * CameraX setup for Live Lens (TASKS A2). Back camera, portrait, 4:3 for BOTH use cases so the
 * analysed frame and the preview show the same field of view (the overlay mapping relies on it).
 *
 * The screen binds [preview]; the live engine binds [analysis]. CameraX allows binding use cases
 * to the same lifecycle in separate calls, so the two stay independent.
 */
object CameraUseCases {
    private const val TAG = "lens"

    val selector: CameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

    private val fourByThree = AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)

    fun preview(): Preview = Preview.Builder()
        .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(fourByThree).build())
        .build()

    /**
     * ~1280x960 RGBA frames, latest only (a slow frame is dropped, never queued).
     * RGBA output feeds MediaPipe and ML Kit without a YUV conversion of our own.
     */
    fun analysis(executor: Executor, analyzer: ImageAnalysis.Analyzer): ImageAnalysis =
        ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(fourByThree)
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                    )
                    .build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
            .also { it.setAnalyzer(executor, analyzer) }

    /**
     * Still photo for the single OCR pass per page (RISKS R2: small Devanagari matras need more
     * pixels than the analysis stream). Same 4:3 field of view, so normalised boxes still match.
     */
    fun still(): ImageCapture = ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
        .setFlashMode(ImageCapture.FLASH_MODE_OFF)
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(fourByThree)
                .setResolutionStrategy(
                    ResolutionStrategy(Size(2560, 1920), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                )
                .build(),
        )
        .build()

    suspend fun provider(context: Context): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    cont.resume(future.get())
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    /** Binds [useCase] to [owner] on the back camera. Returns the camera, or null (and logs) on failure. */
    suspend fun bind(context: Context, owner: LifecycleOwner, useCase: UseCase): Camera? = try {
        val provider = provider(context)
        provider.bindToLifecycle(owner, selector, useCase).also {
            DevLog.i(TAG, "camera bound: ${useCase::class.simpleName}")
        }
    } catch (e: Exception) {
        DevLog.e(TAG, "camera bind failed for ${useCase::class.simpleName}", e)
        null
    }

    suspend fun unbind(context: Context, useCase: UseCase) {
        try {
            provider(context).unbind(useCase)
        } catch (e: Exception) {
            DevLog.w(TAG, "camera unbind failed: ${e.message}")
        }
    }
}
