package com.pilerks1.tenbitrec.ui.camera.state

import android.app.Application
import com.pilerks1.tenbitrec.camera.camera2.CameraResultReader
import com.pilerks1.tenbitrec.camera.camerax.CameraControlCoordinator
import com.pilerks1.tenbitrec.camera.camerax.CameraXRecordingManager
import com.pilerks1.tenbitrec.camera.camerax.CameraXSessionManager
import com.pilerks1.tenbitrec.data.presets.PresetManager
import com.pilerks1.tenbitrec.data.telemetry.StatsManager
import com.pilerks1.tenbitrec.data.telemetry.TelemetryCoordinator
import com.pilerks1.tenbitrec.data.telemetry.TelemetryStore
import com.pilerks1.tenbitrec.errorReporter
import com.pilerks1.tenbitrec.storageManager
import com.pilerks1.tenbitrec.ui.camera.CameraRuntime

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
