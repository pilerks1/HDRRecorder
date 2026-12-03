package com.pilerks1.hdrrecorder.ui.camera.controls.panels

import com.pilerks1.hdrrecorder.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.pilerks1.hdrrecorder.camera.model.CameraCapabilities
import com.pilerks1.hdrrecorder.data.telemetry.CameraSample
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.AutoManualSlider
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.CameraSliderScales
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.autoManualBinding
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.camera.state.ManualControlsState

@Composable
internal fun FocusControlPanel(
    state: ManualControlsState,
    caps: CameraCapabilities?,
    telemetry: StateFlow<CameraSample>,
    axis: AxisSpec,
    onSetFocus: (Boolean, Float?) -> Unit,
    onManualControlInteractionFinished: () -> Unit
) {
    val sample by telemetry.collectAsStateWithLifecycle()
    val minimumDistance = caps?.focusMinDistanceDiopters ?: return
    val scale = remember(minimumDistance) { CameraSliderScales.focus(minimumDistance) }
    AutoManualSlider(
        scale = scale,
        binding = autoManualBinding(
            isManual = state.isManualFocus,
            effectiveValue = if (state.isManualFocus) {
                state.focusDistanceDiopters
            } else {
                sample.focusDistanceDiopters
            },
            onSet = onSetFocus
        ),
        contentDescription = stringResource(R.string.ui_focus_distance),
        axis = axis,
        onInteractionFinished = onManualControlInteractionFinished
    )
}
