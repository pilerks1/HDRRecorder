package com.pilerks1.hdrrecorder.data.telemetry

import android.hardware.camera2.CaptureResult
import android.os.Build
import com.pilerks1.hdrrecorder.NANOS_PER_SECOND
import com.pilerks1.hdrrecorder.camera.camera2.CameraFrameMetadata
import com.pilerks1.hdrrecorder.camera.camera2.CameraResultReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private fun CameraFrameMetadata.toCameraSample(): CameraSample = CameraSample(
    cameraGeneration = generation,
    sensorSensitivityIso = this[CaptureResult.SENSOR_SENSITIVITY],
    postRawSensitivityBoost = this[CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST],
    shutterNanos = this[CaptureResult.SENSOR_EXPOSURE_TIME]?.takeIf { it > 0L },
    focusDistanceDiopters = this[CaptureResult.LENS_FOCUS_DISTANCE],
    cctTemperatureKelvin = if (Build.VERSION.SDK_INT >= 36) this[CaptureResult.COLOR_CORRECTION_COLOR_TEMPERATURE] else null,
    cctTint = if (Build.VERSION.SDK_INT >= 36) this[CaptureResult.COLOR_CORRECTION_COLOR_TINT] else null
)

/**
 * Consumes shared Camera2 frames and presents the telemetry bank to UI at fixed rates.
 * Acquisition only latches values; presentation updates Compose-facing state separately.
 *
 * This object's monitor guards camera-generation and FPS state. Camera generations are issued
 * by [CameraResultReader]; [TelemetryStore] only records them. Presentation runs only while a
 * camera generation is active.
 */
class TelemetryCoordinator(
    private val store: TelemetryStore,
    private val statsManager: StatsManager,
    private val results: CameraResultReader
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val _statsState = MutableStateFlow(StatsSnapshot())
    val statsState = _statsState.asStateFlow()
    private val _recordingDurationNanos = MutableStateFlow(0L)
    val recordingDurationNanos = _recordingDurationNanos.asStateFlow()
    private val _sliderTelemetry = MutableStateFlow(CameraTelemetry())
    val sliderTelemetry = _sliderTelemetry.asStateFlow()

    private var fpsEnabled = false
    private var videoFrameCount = 0
    private var lastVideoTimestampNanos = 0L
    private var presentationJob: Job? = null

    @Synchronized
    fun beginCameraGeneration(): Long {
        val generation = results.begin()
        store.beginCameraGeneration(generation)
        videoFrameCount = 0
        lastVideoTimestampNanos = 0L
        statsManager.setTelemetryActive(true)
        _sliderTelemetry.value = CameraTelemetry()
        presentationJob?.cancel()
        presentationJob = startPresentation(generation)
        return generation
    }

    @Synchronized
    fun endCameraGeneration(generation: Long) {
        results.end(generation)
        store.clearCamera(generation)
        if (store.snapshot().cameraGeneration == generation) {
            presentationJob?.cancel()
            presentationJob = null
            statsManager.setTelemetryActive(false)
            _sliderTelemetry.value = CameraTelemetry()
            _statsState.value = _statsState.value.copy(iso = 0, shutterSpeed = 0.0)
        }
    }

    fun currentCameraTelemetry(): CameraTelemetry =
        store.snapshot().camera.asCameraTelemetry()

    /** Called once for each accepted repeating capture; publication remains independently throttled. */
    @Synchronized
    fun acceptFrame(frame: CameraFrameMetadata) {
        if (!results.accept(frame)) return
        store.updateCamera(frame.toCameraSample())
        if (!fpsEnabled) return
        val frameTimestamp = frame.sensorTimestampNanos ?: return
        if (lastVideoTimestampNanos == 0L) {
            lastVideoTimestampNanos = frameTimestamp
            return
        }
        if (frameTimestamp <= lastVideoTimestampNanos) return
        videoFrameCount++
        val duration = frameTimestamp - lastVideoTimestampNanos
        if (duration < NANOS_PER_SECOND) return
        val effectiveFps = (videoFrameCount * NANOS_PER_SECOND / duration).toInt()
        val droppedFrames = store.snapshot().recording.targetFps?.let { target ->
            ((target * duration / NANOS_PER_SECOND).toInt() - videoFrameCount).coerceAtLeast(0)
        } ?: 0
        store.updateRecording { recording ->
            recording.copy(
                effectiveFps = effectiveFps,
                droppedFrames = recording.droppedFrames + droppedFrames
            )
        }
        videoFrameCount = 0
        lastVideoTimestampNanos = frameTimestamp
    }

    @Synchronized
    fun startFpsCalculation() {
        fpsEnabled = true
        videoFrameCount = 0
        lastVideoTimestampNanos = 0L
        store.updateRecording {
            it.copy(effectiveFps = 0, droppedFrames = 0)
        }
    }

    @Synchronized
    fun stopFpsCalculation() {
        fpsEnabled = false
        videoFrameCount = 0
        lastVideoTimestampNanos = 0L
        store.updateRecording { it.copy(effectiveFps = 0) }
    }

    private fun startPresentation(generation: Long): Job = scope.launch {
        var tick = 0L
        while (isActive) {
            // Snapshot acquisition is atomic in TelemetryStore; expensive formatting does not
            // hold the capture-callback monitor. Recheck generation before publication.
            val snapshot = store.snapshot()
            if (snapshot.cameraGeneration == generation) {
                val telemetry = snapshot.camera.asCameraTelemetry()
                val stats = if (tick % STATS_DIVISOR == 0L) statsManager.buildSnapshot(
                    telemetry = snapshot,
                    previous = _statsState.value,
                    statsTick = tick / STATS_DIVISOR
                ) else null
                synchronized(this@TelemetryCoordinator) {
                    if (store.snapshot().cameraGeneration == generation && presentationJob?.isActive == true) {
                        _sliderTelemetry.value = telemetry
                        if (stats != null) {
                            _recordingDurationNanos.value = snapshot.recording.hardwareDurationNanos
                            _statsState.value = stats
                        }
                    }
                }
            }

            tick++
            delay(PRESENTATION_INTERVAL_MS)
        }
    }

    fun cleanup() {
        scope.cancel()
    }

    private companion object {
        const val PRESENTATION_INTERVAL_MS = 250L
        const val STATS_DIVISOR = 2L
    }
}
