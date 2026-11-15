package com.pilerks1.hdrrecorder.ui.camera.controls

import android.util.Range
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilerks1.hdrrecorder.camera.model.CameraCapabilities
import com.pilerks1.hdrrecorder.camera.model.CameraZoomState
import com.pilerks1.hdrrecorder.camera.model.RecordingAspectRatio
import com.pilerks1.hdrrecorder.camera.model.Resolution
import com.pilerks1.hdrrecorder.data.telemetry.CameraTelemetry
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.ExposureCompensationControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.FocusControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.IsoPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.ResolutionControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.ShutterControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.TintControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.WhiteBalanceControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.ZoomControlPanel
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.camera.layout.EdgeInsets
import com.pilerks1.hdrrecorder.ui.camera.state.ManualControlsState
import kotlinx.coroutines.flow.StateFlow
import com.pilerks1.hdrrecorder.ui.camera.layout.CameraLayoutSpec
import com.pilerks1.hdrrecorder.ui.camera.state.CameraActions
import com.pilerks1.hdrrecorder.ui.camera.state.CameraUiEvent
import com.pilerks1.hdrrecorder.ui.camera.state.CameraUiState

@Composable
internal fun CameraControlPanelContent(
    activePanel: CameraControlPanel,
    uiState: CameraUiState,
    actions: CameraActions,
    layoutSpec: CameraLayoutSpec,
    contentInsets: EdgeInsets
) {
    val state: ManualControlsState = uiState.manualControlsState
    val zoomState: CameraZoomState = uiState.zoomState
    val onZoomRatioChange: (Float) -> Unit = { actions.onEvent(CameraUiEvent.SetZoomRatio(it)) }
    val onSelectZoomLens: (String) -> Unit = { actions.onEvent(CameraUiEvent.SelectZoomLens(it)) }
    val caps: CameraCapabilities? = uiState.cameraCapabilities
    val cameraTelemetry: StateFlow<CameraTelemetry> = actions.sliderTelemetry
    val isRecording: Boolean = uiState.isRecording
    val selectedResolution: Resolution = uiState.selectedResolution
    val selectedAspectRatio: RecordingAspectRatio = uiState.selectedAspectRatio
    val axis: AxisSpec = layoutSpec.axis
    val onCycleResolution: () -> Unit = { actions.onEvent(CameraUiEvent.CycleResolution) }
    val onCycleAspectRatio: () -> Unit = { actions.onEvent(CameraUiEvent.CycleAspectRatio) }
    val onSetIso: (Boolean, Int?) -> Unit = { isManual, value -> actions.onManualControlsChange { it.copy(isManualIso = isManual, isoValue = value) } }
    val onSetPostRawSensitivity: (Boolean, Int?) -> Unit = { isManual, value ->
            actions.onManualControlsChange {
                it.copy(
                    isManualPostRawSensitivity = isManual,
                    postRawSensitivityBoost = value
                )
            }
        }
    val onSetSs: (Boolean, Long?) -> Unit = { isManual, value -> actions.onManualControlsChange { it.copy(isManualSs = isManual, ssValueNanos = value) } }
    val onSetEv: (Boolean, Int?) -> Unit = { isManual, value -> actions.onManualControlsChange { it.copy(isManualEv = isManual, evValueIndex = value ?: 0) } }
    val onSetLowLightBoost: (Boolean) -> Unit = { enabled -> actions.onEvent(CameraUiEvent.SetLowLightBoost(enabled)) }
    val isLowLightBoostEligible: Boolean = uiState.isCameraReady && uiState.isLowLightBoostEligible
    val onSetFocus: (Boolean, Float?) -> Unit = { isManual, value -> actions.onManualControlsChange { it.copy(isManualFocus = isManual, focusDistanceDiopters = value) } }
    val onSetWb: (Boolean, Int?, Int?) -> Unit = { isManual, temp, tint -> actions.onManualControlsChange { it.copy(isManualWb = isManual, wbTemp = temp, wbTint = tint) } }
    val onSetFps: (Boolean, Range<Int>?) -> Unit = { isManual, range ->
            actions.onManualControlsChange {
                it.copy(isManualFps = isManual, fpsRange = range)
            }
            actions.onManualControlInteractionFinished()
        }
    val autoFps: Int = uiState.selectedFps
    val onCycleFps: () -> Unit = {
            if (uiState.manualControlsState.isManualFps) {
                actions.onManualControlsChange { it.copy(isManualFps = false) }
            } else {
                actions.onEvent(CameraUiEvent.CycleFps)
            }
        }
    val controlsEnabled: Boolean = !uiState.isExposureTransitioning
    val onManualControlInteractionFinished: () -> Unit = actions.onManualControlInteractionFinished
    val modifier: Modifier = Modifier.fillMaxSize()
    val telemetry by cameraTelemetry.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val safeContentPadding = with(density) {
        if (axis.usesVerticalTrack) {
            PaddingValues(
                top = contentInsets.top.toDp(),
                bottom = contentInsets.bottom.toDp()
            )
        } else {
            PaddingValues(
                start = contentInsets.left.toDp(),
                end = contentInsets.right.toDp()
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(safeContentPadding),
            contentAlignment = Alignment.Center
        ) {
            when (activePanel) {
                CameraControlPanel.ZOOM -> ZoomControlPanel(
                    zoomState = zoomState,
                    onZoomRatioChange = onZoomRatioChange,
                    onSelectZoomLens = onSelectZoomLens,
                    axis = axis,
                )
                CameraControlPanel.RESOLUTION -> ResolutionControlPanel(
                    selectedResolution = selectedResolution,
                    selectedAspectRatio = selectedAspectRatio,
                    state = state,
                    caps = caps,
                    autoFps = autoFps,
                    isRecording = isRecording,
                    axis = axis,
                    onCycleResolution = onCycleResolution,
                    onCycleAspectRatio = onCycleAspectRatio,
                    onCycleFps = onCycleFps,
                    onSetFps = onSetFps,
                    controlsEnabled = controlsEnabled
                )
                CameraControlPanel.ISO -> {
                    IsoPanel(
                        state = state,
                        caps = caps,
                        telemetry = telemetry,
                        axis = axis,
                        enabled = controlsEnabled,
                        onSetIso = onSetIso,
                        onSetPostRawSensitivity = onSetPostRawSensitivity,
                        onInteractionFinished = onManualControlInteractionFinished
                    )
                }
                CameraControlPanel.SHUTTER -> ShutterControlPanel(
                    state, caps, telemetry, axis, controlsEnabled, onSetSs, onManualControlInteractionFinished
                )
                CameraControlPanel.EXPOSURE_COMPENSATION -> ExposureCompensationControlPanel(
                    state, caps, axis, controlsEnabled, isLowLightBoostEligible, onSetEv, onSetLowLightBoost, onManualControlInteractionFinished
                )
                CameraControlPanel.FOCUS -> FocusControlPanel(
                    state, caps, telemetry, axis, onSetFocus, onManualControlInteractionFinished
                )
                CameraControlPanel.WHITE_BALANCE -> WhiteBalanceControlPanel(
                    state, caps, telemetry, axis, onSetWb, onManualControlInteractionFinished
                )
                CameraControlPanel.TINT -> TintControlPanel(
                    state, telemetry, axis, onSetWb, onManualControlInteractionFinished
                )
            }
        }
    }
}
