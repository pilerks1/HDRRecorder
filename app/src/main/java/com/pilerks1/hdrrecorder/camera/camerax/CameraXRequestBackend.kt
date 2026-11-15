package com.pilerks1.hdrrecorder.camera.camerax

import android.hardware.camera2.CaptureRequest
import androidx.camera.camera2.interop.applyCamera2Interop
import androidx.camera.core.CameraControl
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.MeteringPoint
import com.pilerks1.hdrrecorder.camera.camera2.CameraRequestOverrides
import com.pilerks1.hdrrecorder.camera.camera2.CameraRequestSupersededException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.guava.await

/** Only this adapter writes CameraX interop. Its caller serializes all operations. */
class CameraXRequestBackend(
    val generation: Long,
    private val control: CameraControl,
    private val isCurrent: (CameraXRequestBackend) -> Boolean
) {
    private var successful: CameraRequestOverrides? = null
    private val ownedKeys = mutableSetOf<CaptureRequest.Key<*>>()

    suspend fun apply(overrides: CameraRequestOverrides) {
        ensureActive()
        val changed = overrides.changedKeys(successful)
        val removed = ownedKeys - overrides.keys
        if (successful != null && changed.isEmpty() && removed.isEmpty()) return
        ownedKeys.addAll(overrides.keys)
        try {
            control.applyCamera2Interop {
                // CameraX may reuse CameraControl across binds. Replace the whole app-owned
                // key set, including overrides a new backend has never seen. Callbacks remain.
                clearAllCaptureRequestOptions()
                overrides.forEach { key, value ->
                    setCaptureRequestOption(key, value)
                }
            }
            ensureActive()
            successful = overrides
            ownedKeys.retainAll(overrides.keys)
        } catch (error: Exception) {
            successful = null // Reconcile all possibly submitted keys on the next explicit operation.
            if (error is CameraControl.OperationCanceledException) throw CameraRequestSupersededException(error)
            throw error
        }
    }

    suspend fun setLowLightBoost(enabled: Boolean) = awaitCurrent {
        control.enableLowLightBoostAsync(enabled).await()
    }

    suspend fun applyMetering(point: MeteringPoint, flags: Int) = awaitCurrent {
        control.startFocusAndMetering(FocusMeteringAction.Builder(point, flags)
            .setLockingMode(0).disableAutoCancel().build()).await()
        Unit
    }

    suspend fun cancelMetering() = awaitCurrent { control.cancelFocusAndMetering().await() }

    private suspend fun <T> awaitCurrent(block: suspend () -> T): T {
        ensureActive()
        try {
            return block().also { ensureActive() }
        } catch (error: CameraControl.OperationCanceledException) {
            throw CameraRequestSupersededException(error)
        }
    }

    fun setZoomRatio(ratio: Float): com.google.common.util.concurrent.ListenableFuture<Void> {
        ensureActive()
        return control.setZoomRatio(ratio)
    }

    private fun ensureActive() {
        if (!isCurrent(this)) throw CameraRequestSupersededException()
    }

    fun detach() {
        control.cancelFocusAndMetering()
    }
}
