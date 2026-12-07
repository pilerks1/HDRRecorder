package com.pilerks1.hdrrecorder.ui.camera.state

import android.app.Application
import com.pilerks1.hdrrecorder.camera.camera2.CameraResultReader
import com.pilerks1.hdrrecorder.camera.camerax.CameraControlCoordinator
import com.pilerks1.hdrrecorder.camera.camerax.CameraXRecordingManager
import com.pilerks1.hdrrecorder.camera.camerax.CameraXSessionManager
import com.pilerks1.hdrrecorder.data.presets.PresetManager
import com.pilerks1.hdrrecorder.data.telemetry.StatsManager
import com.pilerks1.hdrrecorder.data.telemetry.TelemetryCoordinator
import com.pilerks1.hdrrecorder.data.telemetry.TelemetryStore
import com.pilerks1.hdrrecorder.errorReporter
import com.pilerks1.hdrrecorder.storageManager
import com.pilerks1.hdrrecorder.ui.camera.CameraRuntime

/**
 * Builds CameraViewModel with its managers injected, without a DI framework. CameraRoute's
 * viewModel { } initializer keeps one instance across configuration changes, so the camera
 * and preview are not rebuilt on rotation.
 */
internal fun createCameraViewModel(application: Application, cameraRuntime: CameraRuntime): CameraViewModel {
    val telemetryStore = TelemetryStore()
    val reporter = application.errorReporter
    val storageManager = application.storageManager
    val statsManager = StatsManager(application, telemetryStore, storageManager.recordings, reporter)
    val resultReader = CameraResultReader()
    val telemetryCoordinator = TelemetryCoordinator(telemetryStore, statsManager, resultReader)
    val controlCoordinator = CameraControlCoordinator(resultReader, reporter)
    return CameraViewModel(
        statsManager = statsManager,
        telemetryCoordinator = telemetryCoordinator,
        preferencesManager = storageManager.preferences,
        presetManager = PresetManager(storageManager.presets, storageManager.preferences, reporter, defaultPreset()),
        cameraManager = CameraXSessionManager(application, telemetryCoordinator, controlCoordinator, reporter),
        recordingManager = CameraXRecordingManager(application, statsManager, storageManager.recordings, reporter),
        recordingStorage = storageManager.recordings,
        controlCoordinator = controlCoordinator,
        cameraRuntime = cameraRuntime,
        reporter = reporter
    )
}
