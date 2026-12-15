package com.aksharlens.lens.camera

import android.hardware.camera2.CaptureRequest
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import com.aksharlens.core.debug.DevLog

/** Applies [ExposurePolicy] actions to a bound CameraX camera. Every call is best effort. */
class ExposureControl(private val camera: Camera) {
    private val range: IntRange = camera.cameraInfo.exposureState.let {
        if (it.isExposureCompensationSupported) it.exposureCompensationRange.lower..it.exposureCompensationRange.upper else 0..0
    }
    val policy = ExposurePolicy(range)

    fun onFrame(meanLuma: Float, pageKnown: Boolean, nowMs: Long) {
        policy.onFrame(meanLuma, pageKnown, nowMs)?.let(::apply)
    }

    fun reset(nowMs: Long) {
        policy.reset(nowMs).forEach(::apply)
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    private fun apply(action: ExposurePolicy.Action) {
        runCatching {
            when (action) {
                is ExposurePolicy.Action.Compensate -> {
                    camera.cameraControl.setExposureCompensationIndex(action.index)
                    DevLog.i(TAG, "exposure compensation ${action.index} of ${range.last}")
                }
                ExposurePolicy.Action.Lock, ExposurePolicy.Action.Unlock -> {
                    val lock = action == ExposurePolicy.Action.Lock
                    Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(
                        CaptureRequestOptions.Builder()
                            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, lock)
                            .build(),
                    )
                    DevLog.i(TAG, if (lock) "exposure locked on the page" else "exposure unlocked")
                }
            }
        }.onFailure { DevLog.w(TAG, "exposure change skipped: ${it.message}") }
    }

    private companion object {
        const val TAG = "lens"
    }
}
