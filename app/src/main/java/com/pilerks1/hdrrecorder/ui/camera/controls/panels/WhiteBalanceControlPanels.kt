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
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.AutoManualSliderBinding
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.CameraSliderScales
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.camera.state.ManualControlsState

private data class EffectiveWhiteBalance(
    val temperatureKelvin: Int?,
    val tint: Int?
)

@Composable
internal fun WhiteBalanceControlPanel(
    state: ManualControlsState,
    caps: CameraCapabilities?,
    telemetry: StateFlow<CameraSample>,
    axis: AxisSpec,
    onSetWb: (Boolean, Int?, Int?) -> Unit,
    onManualControlInteractionFinished: () -> Unit
) {
    val sample by telemetry.collectAsStateWithLifecycle()
    val range = caps?.cctTemperatureRange ?: return
    val scale = remember(range) { CameraSliderScales.whiteBalance(range) }
    val effective = resolveEffectiveWhiteBalance(state, sample)
    AutoManualSlider(
        scale = scale,
        binding = whiteBalanceBinding(state, effective, editsTemperature = true, onSetWb = onSetWb),
        contentDescription = stringResource(R.string.ui_white_balance_temperature),
        axis = axis,
        onInteractionFinished = onManualControlInteractionFinished
    )
}

@Composable
internal fun TintControlPanel(
    state: ManualControlsState,
    telemetry: StateFlow<CameraSample>,
    axis: AxisSpec,
    onSetWb: (Boolean, Int?, Int?) -> Unit,
    onManualControlInteractionFinished: () -> Unit
) {
    val sample by telemetry.collectAsStateWithLifecycle()
    val scale = remember { CameraSliderScales.tint() }
    val effective = resolveEffectiveWhiteBalance(state, sample)
    AutoManualSlider(
        scale = scale,
        binding = whiteBalanceBinding(state, effective, editsTemperature = false, onSetWb = onSetWb),
        contentDescription = stringResource(R.string.ui_white_balance_tint),
        axis = axis,
        onInteractionFinished = onManualControlInteractionFinished
    )
}

/**
 * Temperature and tint are one CCT pair with a shared Auto/manual mode; editing one keeps the
 * other's current value. Fallback: a value the camera has not reported is sent as null and
 * ManualControlStateUpdater fills it (mid temperature range, tint 0).
 */
private fun whiteBalanceBinding(
    state: ManualControlsState,
    effective: EffectiveWhiteBalance,
    editsTemperature: Boolean,
    onSetWb: (Boolean, Int?, Int?) -> Unit
) = AutoManualSliderBinding(
    isManual = state.isManualWb,
    effectiveValue = if (editsTemperature) effective.temperatureKelvin else effective.tint,
    onToggleAuto = {
        if (state.isManualWb) onSetWb(false, null, null)
        else onSetWb(true, effective.temperatureKelvin, effective.tint)
    },
    onManualValue = { value ->
        if (editsTemperature) onSetWb(true, value, effective.tint)
        else onSetWb(true, effective.temperatureKelvin, value)
    }
)

private fun resolveEffectiveWhiteBalance(
    state: ManualControlsState,
    telemetry: CameraSample
): EffectiveWhiteBalance = EffectiveWhiteBalance(
    temperatureKelvin = if (state.isManualWb) state.wbTemp else telemetry.cctTemperatureKelvin,
    tint = if (state.isManualWb) state.wbTint else telemetry.cctTint
)
