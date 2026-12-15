package com.aksharlens.lens.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aksharlens.core.debug.DevLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * A camera preview plus a still photo, for "Check my writing" (plan W3). Uses the same 4:3
 * CameraX setup as Live Lens. The photo is returned upright and is never saved.
 */
class StillPhoto {
    val capture: ImageCapture = CameraUseCases.still()

    suspend fun take(maxSide: Int = 2048): Bitmap? = suspendCancellableCoroutine { cont ->
        try {
            capture.takePicture(
                Dispatchers.Default.asExecutor(),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val out = runCatching {
                            val raw = image.toBitmap()
                            val rot = image.imageInfo.rotationDegrees
                            val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
                            if (rot == 0 && scale == 1f) raw else {
                                val m = Matrix().apply { postScale(scale, scale); postRotate(rot.toFloat()) }
                                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
                            }
                        }.getOrNull()
                        image.close()
                        if (cont.isActive) cont.resume(out)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        DevLog.w("lens", "writing photo did not work: ${exception.message}")
                        if (cont.isActive) cont.resume(null)
                    }
                },
            )
        } catch (e: Exception) {
            DevLog.w("lens", "writing photo did not work: ${e.message}")
            if (cont.isActive) cont.resume(null)
        }
    }
}

/** Preview + still capture bound to this screen's lifecycle; unbound when it leaves. */
@Composable
fun StillPhotoPreview(photo: StillPhoto, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember { CameraUseCases.preview() }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FIT_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                preview.setSurfaceProvider(surfaceProvider)
            }
        },
    )
    LaunchedEffect(photo) {
        CameraUseCases.bind(context, owner, preview)
        CameraUseCases.bind(context, owner, photo.capture)
    }
    DisposableEffect(photo) {
        onDispose {
            val future = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(context)
            future.addListener({ runCatching { future.get().unbind(preview, photo.capture) } }, ContextCompat.getMainExecutor(context))
        }
    }
}
