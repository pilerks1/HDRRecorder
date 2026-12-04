package com.pilerks1.hdrrecorder.data.telemetry

import android.content.Context
import android.os.SystemClock
import com.pilerks1.hdrrecorder.camera.model.NANOS_PER_SECOND
import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReporter
import com.pilerks1.hdrrecorder.data.diagnostics.IssueCode
import com.pilerks1.hdrrecorder.data.storage.RecordingDestination
import com.pilerks1.hdrrecorder.data.storage.RecordingStorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * Acquires slow non-camera telemetry and projects cached values into CameraStatsRail snapshots.
 *
 * The presentation coordinator calls [buildSnapshot] from its 2 Hz cadence. This class never
 * performs storage, thermal-headroom, or battery acquisition on that presentation path.
 */
class StatsManager(
    context: Context,
    private val telemetryStore: TelemetryStore,
    private val recordingStorage: RecordingStorageManager,
    private val reporter: ErrorReporter
) {
    private val thermalManager = ThermalManager(context, reporter)
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val storageMutex = Mutex()
    private var lastStoragePollMs: Long? = null
    private var lastPolledStorageGeneration: Long? = null
    private val storageGeneration = AtomicLong(0L)
    // Thermal and power polling only run while a camera generation is active.
    private var thermalPollingJob: Job? = null
    // Read and written only by the presentation loop that calls buildSnapshot.
    private var snapshotWasRecording = false

    init {
        scope.launch {
            while (isActive) {
                delay(IDLE_STORAGE_INTERVAL_MS)
                if (!telemetryStore.snapshot().recording.isRecording) {
                    refreshStorage(telemetryStore.snapshot().storage.uri)
                }
            }
        }
        refreshStorage(null)
    }

    fun updateStorageUri(uri: String?) = refreshStorage(uri)

    private fun selectStorage(uri: String?) {
        telemetryStore.updateStorage { current ->
            if (current.uri == uri) current
            else StorageSample(storageGeneration = storageGeneration.incrementAndGet(), uri = uri)
        }
    }

    @Synchronized
    fun setTelemetryActive(active: Boolean) {
        thermalPollingJob?.cancel()
        thermalPollingJob = if (active) startThermalPolling() else null

    }

    suspend fun setRecordingState(
        recording: Boolean,
        targetFps: Int?,
        targetBitrate: Int,
        storageUri: String? = null
    ) = storageMutex.withLock {
        val previous = telemetryStore.snapshot()
        if (!recording && previous.recording.isRecording) {
            telemetryStore.updateStorage { current -> current.copy(
                baselineAvailableBytes = current.baselineAvailableBytes?.let {
                    (it - previous.recording.recordedBytes).coerceAtLeast(0L)
                }
            ) }
        }
        selectStorage(storageUri)
        // The baseline for a newly selected destination is read before recording begins;
        // storage is never queried while recording.
        if (recording && !previous.recording.isRecording) pollStorage()
        telemetryStore.updateRecording { current ->
            current.copy(
                isRecording = recording,
                targetFps = targetFps,
                targetBitrateMbps = targetBitrate,
                recordedBytes = if (recording) 0L else current.recordedBytes,
                hardwareDurationNanos = if (recording) 0L else current.hardwareDurationNanos,
                actualBitrateMbps = 0.0,
                effectiveFps = 0,
                droppedFrames = if (recording) 0 else current.droppedFrames
            )
        }
        // Re-read a destination that changed while recording once the mutex is released.
        if (!recording) refreshStorage(storageUri)
    }

    fun setTargetBitrate(targetBitrate: Int) {
        telemetryStore.updateRecording { it.copy(targetBitrateMbps = targetBitrate) }
    }

    /** Called directly from CameraX's recording-status callback. */
    fun updateHardwareStats(bytes: Long, durationNanos: Long, bitrate: Double) {
        telemetryStore.updateRecording {
            it.copy(
                recordedBytes = bytes,
                hardwareDurationNanos = durationNanos,
                actualBitrateMbps = bitrate
            )
        }
    }

    fun buildSnapshot(
        telemetry: TelemetrySnapshot,
        previous: StatsSnapshot,
        statsTick: Long
    ): StatsSnapshot {
        val camera = telemetry.camera
        val recording = telemetry.recording
        val thermalPower = telemetry.thermalPower
        val effectiveIso = camera.sensorSensitivityIso?.let { sensorIso ->
            camera.postRawSensitivityBoost?.let { boost ->
                ((sensorIso.toLong() * boost.toLong() + 50L) / 100L)
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
            } ?: sensorIso
        } ?: 0
        val shutterSpeed = camera.shutterNanos
            ?.takeIf { it > 0L }
            ?.let { NANOS_PER_SECOND.toDouble() / it }
            ?: 0.0

        // Nothing written yet means recording just started: show 0 instead of the previous file size.
        val refreshSlowDisplay = !recording.isRecording || recording.recordedBytes == 0L ||
            statsTick % SLOW_DISPLAY_TICKS == 0L ||
            previous.storageAvailableBytes == null || telemetry.storage.baselineAvailableBytes == null
        val availableBytes = telemetry.storage.baselineAvailableBytes?.let { baseline ->
            if (recording.isRecording) (baseline - recording.recordedBytes).coerceAtLeast(0L) else baseline
        }
        val bitrate = if (recording.isRecording && recording.actualBitrateMbps > 0.0)
            recording.actualBitrateMbps else recording.targetBitrateMbps.toDouble()
        val remainingSeconds = if (bitrate > 0.0) availableBytes?.let { (it * 8.0 / (bitrate * 1_000_000.0)).toLong() } else null
        // SIZE resets to 0 on the first snapshot of each recording, even if bytes already arrived.
        val recordingStarted = recording.isRecording && !snapshotWasRecording
        snapshotWasRecording = recording.isRecording
        val displayedFileSize = when {
            recordingStarted -> 0L
            refreshSlowDisplay -> recording.recordedBytes
            else -> previous.displayedFileSizeWrittenBytes
        }

        return StatsSnapshot(
            iso = effectiveIso,
            shutterSpeed = shutterSpeed,
            effectiveFps = recording.effectiveFps,
            droppedFrames = recording.droppedFrames,
            canMeasureDroppedFrames = recording.targetFps != null,
            thermalStatus = thermalPower.thermalStatus,
            thermalForecast = thermalPower.thermalForecast,
            netPowerWatts = thermalPower.netPowerWatts,
            storageAvailableBytes = if (refreshSlowDisplay) availableBytes else previous.storageAvailableBytes,
            storageRemainingSeconds = if (refreshSlowDisplay) remainingSeconds else previous.storageRemainingSeconds,
            actualBitrateMbps = recording.actualBitrateMbps,
            displayedFileSizeWrittenBytes = displayedFileSize
        )
    }

    private fun startThermalPolling(): Job = scope.launch {
        var sinceHeadroom = HEADROOM_INTERVAL_MS
        while (isActive) {
            if (sinceHeadroom >= HEADROOM_INTERVAL_MS) {
                thermalManager.updateHeadroom()
                sinceHeadroom = 0L
            }
            try {
                telemetryStore.updateThermalPower(thermalManager.getInstantThermalState())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Keep the last measured sample; a transient read must not kill polling.
                reporter.report(IssueCode.TELEMETRY, "powerSample", error, notify = false)
            }
            delay(POWER_INTERVAL_MS)
            sinceHeadroom += POWER_INTERVAL_MS
        }
    }

    /**
     * Provider queries cannot be cancelled, so a late result is rejected by generation alone:
     * only the most recent request may replace the baseline.
     */
    private fun refreshStorage(uri: String?) {
        selectStorage(uri)
        scope.launch {
            storageMutex.withLock {
                if (!telemetryStore.snapshot().recording.isRecording) pollStorage()
            }
        }
    }

    /** Caller holds [storageMutex] while no recording is active. */
    private suspend fun pollStorage() {
        val now = SystemClock.elapsedRealtime()
        val requested = telemetryStore.snapshot().storage
        // A newly selected destination gets one immediate read; repeated requests for
        // that same selection still obey the two-minute interval.
        val destinationChanged = lastPolledStorageGeneration != requested.storageGeneration
        if (!destinationChanged && lastStoragePollMs?.let { now - it < IDLE_STORAGE_INTERVAL_MS } == true) return
        lastStoragePollMs = now
        lastPolledStorageGeneration = requested.storageGeneration
        val availableBytes = withContext(Dispatchers.IO) {
            recordingStorage.availableBytes(RecordingDestination.fromStorageUri(requested.uri))
        }
        telemetryStore.updateStorage { current ->
            if (current.storageGeneration != requested.storageGeneration) current
            else current.copy(baselineAvailableBytes = availableBytes)
        }
    }

    fun cleanup() {
        try {
            thermalManager.cleanup()
        } catch (error: Exception) {
            reporter.report(IssueCode.TELEMETRY, "thermalCleanup", error, notify = false)
        } finally {
            scope.cancel()
        }
    }

    private companion object {
        const val POWER_INTERVAL_MS = 500L
        const val HEADROOM_INTERVAL_MS = 10_000L
        const val IDLE_STORAGE_INTERVAL_MS = 120_000L
        const val SLOW_DISPLAY_TICKS = 40L
    }
}
