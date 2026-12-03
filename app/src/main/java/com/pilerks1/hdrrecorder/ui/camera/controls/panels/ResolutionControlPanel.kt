package com.pilerks1.hdrrecorder.ui.camera.controls.panels

import android.util.Range
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pilerks1.hdrrecorder.camera.model.CameraCapabilities
import com.pilerks1.hdrrecorder.camera.model.ExposureMode
import com.pilerks1.hdrrecorder.camera.model.RecordingAspectRatio
import com.pilerks1.hdrrecorder.camera.model.Resolution
import com.pilerks1.hdrrecorder.ui.camera.controls.ControlStage
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.FpsSlider
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.SliderActionButton
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.SliderPanelLayout
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.camera.state.ManualControlsState
import com.pilerks1.hdrrecorder.ui.style.SliderDimensions
import kotlin.math.roundToInt

@Composable
internal fun ResolutionControlPanel(
    selectedResolution: Resolution,
    selectedAspectRatio: RecordingAspectRatio,
    state: ManualControlsState,
    caps: CameraCapabilities?,
    autoFps: Int,
    isRecording: Boolean,
    axis: AxisSpec,
    onCycleResolution: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onCycleFps: () -> Unit,
    onSetFps: (Boolean, Range<Int>?) -> Unit,
    controlsEnabled: Boolean
) {
    val currentRange = state.fpsRange ?: Range(autoFps, autoFps)
    val cycleStage = if (isRecording) ControlStage.UNAVAILABLE else ControlStage.ON
    val fpsStage = if (!isRecording && state.isManualFps) ControlStage.OFF else cycleStage
    SliderPanelLayout(
        axis = axis,
        actionCount = 3,
        modifier = Modifier.fillMaxSize(),
        contentGap = SliderDimensions.actionEdgePadding,
        actions = {
            SliderActionButton(
                text = selectedResolution.qualityName,
                stage = cycleStage,
                enabled = !isRecording,
                onClick = onCycleResolution
            )
            SliderActionButton(
                text = selectedAspectRatio.displayLabel,
                stage = cycleStage,
                enabled = !isRecording,
                onClick = onCycleAspectRatio
            )
            SliderActionButton(
                text = if (state.isManualFps) "MAN" else "$autoFps",
                stage = fpsStage,
                enabled = !isRecording,
                onClick = onCycleFps
            )
        },
        content = { axisReservation ->
            FpsSlider(
                isManualFps = state.isManualFps,
                currentRange = currentRange.lower.toFloat()..currentRange.upper.toFloat(),
                isRecording = isRecording,
                isExposureFullyManual = ExposureMode.resolve(state, caps) == ExposureMode.FULL_MANUAL,
                caps = caps,
                onValueChange = { newRange ->
                    onSetFps(true, Range(newRange.start.roundToInt(), newRange.endInclusive.roundToInt()))
                },
                axis = axis,
                axisReservation = axisReservation,
                enabled = controlsEnabled
            )
        }
    )
}
