package com.pilerks1.hdrrecorder.ui.camera.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.ExposureCompensationControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.FocusControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.IsoPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.ResolutionControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.ShutterControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.TintControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.WhiteBalanceControlPanel
import com.pilerks1.hdrrecorder.ui.camera.controls.panels.ZoomControlPanel
import com.pilerks1.hdrrecorder.ui.camera.layout.CameraLayoutSpec
import com.pilerks1.hdrrecorder.ui.camera.layout.EdgeInsets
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
    val state = uiState.manualControlsState
    val caps = uiState.cameraCapabilities
    val axis = layoutSpec.axis
    val controlsEnabled = !uiState.isExposureTransitioning
    val onFinished = actions.onManualControlInteractionFinished
    val onSetWb: (Boolean, Int?, Int?) -> Unit = { isManual, temp, tint ->
        actions.onManualControlsChange { it.copy(isManualWb = isManual, wbTemp = temp, wbTint = tint) }
    }
    val safeContentPadding = with(LocalDensity.current) {
        if (axis.usesVerticalTrack) {
            PaddingValues(top = contentInsets.top.toDp(), bottom = contentInsets.bottom.toDp())
        } else {
            PaddingValues(start = contentInsets.left.toDp(), end = contentInsets.right.toDp())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(safeContentPadding),
            contentAlignment = Alignment.Center
        ) {
            when (activePanel) {
                CameraControlPanel.ZOOM -> ZoomControlPanel(
                    zoomState = uiState.zoomState,
                    onZoomRatioChange = { actions.onEvent(CameraUiEvent.SetZoomRatio(it)) },
                    onSelectZoomLens = { actions.onEvent(CameraUiEvent.SelectZoomLens(it)) },
                    axis = axis,
                )
                CameraControlPanel.RESOLUTION -> ResolutionControlPanel(
                    selectedResolution = uiState.selectedResolution,
                    selectedAspectRatio = uiState.selectedAspectRatio,
                    state = state,
                    caps = caps,
                    autoFps = uiState.selectedFps,
                    isRecording = uiState.isRecording,
                    axis = axis,
                    onCycleResolution = { actions.onEvent(CameraUiEvent.CycleResolution) },
                    onCycleAspectRatio = { actions.onEvent(CameraUiEvent.CycleAspectRatio) },
                    onCycleFps = {
                        if (state.isManualFps) {
                            actions.onManualControlsChange { it.copy(isManualFps = false) }
                        } else {
                            actions.onEvent(CameraUiEvent.CycleFps)
                        }
                    },
                    onSetFps = { isManual, range ->
                        actions.onManualControlsChange { it.copy(isManualFps = isManual, fpsRange = range) }
                        onFinished()
                    },
                    controlsEnabled = controlsEnabled
                )
                CameraControlPanel.ISO -> IsoPanel(
                    state = state,
                    caps = caps,
                    telemetry = actions.sliderTelemetry,
                    axis = axis,
                    enabled = controlsEnabled,
                    onSetIso = { isManual, value ->
                        actions.onManualControlsChange { it.copy(isManualIso = isManual, isoValue = value) }
                    },
                    onSetPostRawSensitivity = { isManual, value ->
                        actions.onManualControlsChange {
                            it.copy(isManualPostRawSensitivity = isManual, postRawSensitivityBoost = value)
                        }
                    },
                    onInteractionFinished = onFinished
                )
                CameraControlPanel.SHUTTER -> ShutterControlPanel(
                    state, caps, actions.sliderTelemetry, axis, controlsEnabled,
                    { isManual, value -> actions.onManualControlsChange { it.copy(isManualSs = isManual, ssValueNanos = value) } },
                    onFinished
                )
                CameraControlPanel.EXPOSURE_COMPENSATION -> ExposureCompensationControlPanel(
                    state, caps, axis, controlsEnabled, uiState.isLowLightBoostEligible,
                    { isManual, value -> actions.onManualControlsChange { it.copy(isManualEv = isManual, evValueIndex = value ?: 0) } },
                    { actions.onEvent(CameraUiEvent.SetLowLightBoost(it)) },
                    onFinished
                )
                CameraControlPanel.FOCUS -> FocusControlPanel(
                    state, caps, actions.sliderTelemetry, axis,
                    { isManual, value -> actions.onManualControlsChange { it.copy(isManualFocus = isManual, focusDistanceDiopters = value) } },
                    onFinished
                )
                CameraControlPanel.WHITE_BALANCE -> WhiteBalanceControlPanel(state, caps, actions.sliderTelemetry, axis, onSetWb, onFinished)
                CameraControlPanel.TINT -> TintControlPanel(state, actions.sliderTelemetry, axis, onSetWb, onFinished)
            }
        }
    }
}
