package com.pilerks1.hdrrecorder.ui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pilerks1.hdrrecorder.ui.camera.state.CameraActions
import com.pilerks1.hdrrecorder.ui.camera.state.CameraUiEvent
import com.pilerks1.hdrrecorder.ui.camera.state.CameraViewModel
import com.pilerks1.hdrrecorder.ui.camera.state.createCameraViewModel

/** Main camera surface. UI geometry and CameraX output rotation intentionally stay separate. */
@Composable
internal fun CameraRoute(
    cameraRuntime: CameraRuntime,
    onNavigateToCompatibility: () -> Unit,
    onShowDiagnostics: () -> Unit,
    openSettings: Boolean,
    onSettingsOpened: () -> Unit,
    viewModel: CameraViewModel = viewModel {
        createCameraViewModel(checkNotNull(this[APPLICATION_KEY]), cameraRuntime)
    }
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val surfaceRequest by viewModel.surfaceRequest.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        CameraActions(
            onEvent = viewModel::onEvent,
            onManualControlsChange = viewModel::updateManualControls,
            onManualControlInteractionFinished = viewModel::finishManualControlInteraction,
            stats = viewModel.stats,
            recordingDurationNanos = viewModel.recordingDurationNanos,
            sliderTelemetry = viewModel.sliderTelemetry
        )
    }

    // Reports the initial rotation synchronously when applied, before attachCamera binds.
    DisplayRotationListener(viewModel::onDisplayRotationChanged)
    LaunchedEffect(lifecycleOwner) {
        viewModel.attachCamera(lifecycleOwner)
    }
    // Leaving the app or this screen is the last reliable save point before the process may be killed.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.saveLastUsedSettings() }
    DisposableEffect(viewModel) { onDispose { viewModel.saveLastUsedSettings() } }

    // Settings render from the first frame of a reopen request, so the preview never flashes while the
    // request reaches the collected state. A rejected request releases the flag at once.
    LaunchedEffect(openSettings) {
        if (!openSettings) return@LaunchedEffect
        viewModel.onEvent(CameraUiEvent.OpenSettings)
        if (!viewModel.uiState.value.isSettingsSheetVisible) onSettingsOpened()
    }
    LaunchedEffect(uiState.isSettingsSheetVisible) {
        if (uiState.isSettingsSheetVisible) onSettingsOpened()
    }

    SystemUiManagement()
    ScreenTimeoutManagement(isRecording = uiState.isRecording)
    HdrBrightnessManagement(shouldLimitBrightness = uiState.isForceDisplaySdrEnabled)
    ActivityOrientationManagement(isRecording = uiState.isRecording)

    CameraScreen(
        uiState = if (openSettings) uiState.copy(isSettingsSheetVisible = true) else uiState,
        surfaceRequest = surfaceRequest,
        actions = actions,
        onNavigateToCompatibility = onNavigateToCompatibility,
        onShowDiagnostics = onShowDiagnostics
    )
}
