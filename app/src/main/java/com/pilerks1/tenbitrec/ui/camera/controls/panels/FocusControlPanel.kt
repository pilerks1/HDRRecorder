package com.pilerks1.tenbitrec.ui.camera.controls.panels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilerks1.tenbitrec.R
import com.pilerks1.tenbitrec.camera.model.CameraCapabilities
import com.pilerks1.tenbitrec.data.telemetry.CameraSample
import com.pilerks1.tenbitrec.ui.camera.controls.slider.AutoManualSlider
import com.pilerks1.tenbitrec.ui.camera.controls.slider.CameraSliderScales
import com.pilerks1.tenbitrec.ui.camera.controls.slider.autoManualBinding
import com.pilerks1.tenbitrec.ui.camera.layout.AxisSpec
import com.pilerks1.tenbitrec.ui.camera.state.ManualControlsState
import kotlinx.coroutines.flow.StateFlow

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
