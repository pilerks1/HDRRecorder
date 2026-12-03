package com.pilerks1.hdrrecorder.ui.camera.controls.panels

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.CameraCapabilities
import com.pilerks1.hdrrecorder.camera.model.ExposureMode
import com.pilerks1.hdrrecorder.camera.model.UNITY_POST_RAW_SENSITIVITY_BOOST
import com.pilerks1.hdrrecorder.data.telemetry.CameraSample
import com.pilerks1.hdrrecorder.ui.camera.controls.ControlStage
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.AutoManualSlider
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.BaseSlider
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.CameraSliderScales
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.SliderAction
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.autoManualBinding
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisStack
import com.pilerks1.hdrrecorder.ui.camera.state.ManualControlsState
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun IsoPanel(
    state: ManualControlsState,
    caps: CameraCapabilities?,
    telemetry: StateFlow<CameraSample>,
    axis: AxisSpec,
    enabled: Boolean,
    onSetIso: (Boolean, Int?) -> Unit,
    onSetPostRawSensitivity: (Boolean, Int?) -> Unit,
    onInteractionFinished: () -> Unit
) {
    val sample by telemetry.collectAsStateWithLifecycle()
    val isoRange = caps?.isoRange ?: return
    val isoScale = remember(isoRange) { CameraSliderScales.iso(isoRange) }
    val sensorSlider: @Composable (Modifier) -> Unit = { modifier ->
        AutoManualSlider(
            scale = isoScale,
            binding = autoManualBinding(
                isManual = state.isManualIso,
                effectiveValue = if (state.isManualIso) state.isoValue else sample.sensorSensitivityIso,
                onSet = onSetIso
            ),
            contentDescription = stringResource(R.string.ui_iso),
            axis = axis,
            modifier = modifier,
            enabled = enabled,
            onInteractionFinished = onInteractionFinished
        )
    }

    val postRange = caps.postRawSensitivityBoostRange
    if (!caps.supportsPostRawSensitivityBoost || postRange == null) {
        sensorSlider(Modifier.fillMaxSize())
        return
    }

    val postScale = remember(postRange) { CameraSliderScales.postRawSensitivity(postRange) }
    val postSlider: @Composable (Modifier) -> Unit = { modifier ->
        AutoManualSlider(
            scale = postScale,
            binding = autoManualBinding(
                isManual = state.isManualPostRawSensitivity,
                effectiveValue = if (state.isManualPostRawSensitivity) {
                    state.postRawSensitivityBoost
                } else {
                    sample.postRawSensitivityBoost ?: UNITY_POST_RAW_SENSITIVITY_BOOST
                },
                onSet = onSetPostRawSensitivity
            ),
            contentDescription = stringResource(R.string.ui_post_raw_sensitivity_boost),
            axis = axis,
            modifier = modifier,
            enabled = enabled,
            onInteractionFinished = onInteractionFinished
        )
    }

    AxisStack(axis, Modifier.fillMaxSize(), crossAxis = true, equalWeights = true) {
        postSlider(Modifier)
        sensorSlider(Modifier)
    }
}

@Composable
internal fun ShutterControlPanel(
    state: ManualControlsState,
    caps: CameraCapabilities?,
    telemetry: StateFlow<CameraSample>,
    axis: AxisSpec,
    controlsEnabled: Boolean,
    onSetSs: (Boolean, Long?) -> Unit,
    onManualControlInteractionFinished: () -> Unit
) {
    val sample by telemetry.collectAsStateWithLifecycle()
    val range = caps?.ssRangeNanos ?: return
    val scale = remember(range) { CameraSliderScales.shutter(range) }
    AutoManualSlider(
        scale = scale,
        binding = autoManualBinding(
            isManual = state.isManualSs,
            effectiveValue = if (state.isManualSs) state.ssValueNanos else sample.shutterNanos,
            onSet = onSetSs
        ),
        contentDescription = stringResource(R.string.ui_shutter_speed),
        axis = axis,
        enabled = controlsEnabled,
        onInteractionFinished = onManualControlInteractionFinished
    )
}

@Composable
internal fun ExposureCompensationControlPanel(
    state: ManualControlsState,
    caps: CameraCapabilities?,
    axis: AxisSpec,
    controlsEnabled: Boolean,
    isLowLightBoostEligible: Boolean,
    onSetEv: (Boolean, Int?) -> Unit,
    onSetLowLightBoost: (Boolean) -> Unit,
    onManualControlInteractionFinished: () -> Unit
) {
    val range = caps?.evRange ?: return
    val step = caps.evStep ?: return
    val scale = remember(range, step) { CameraSliderScales.exposureCompensation(range, step) }
    val aeIsOff = ExposureMode.resolve(state, caps) == ExposureMode.FULL_MANUAL
    val isManualEv = state.evValueIndex != 0
    BaseSlider(
        value = scale.progress(state.evValueIndex),
        axis = axis,
        labelString = scale.formatValue(state.evValueIndex),
        contentDescription = stringResource(R.string.ui_exposure_compensation),
        ruler = scale.ruler,
        layoutLabels = scale.layoutLabels,
        onValueChange = { onSetEv(true, scale.value(it)) },
        onValueChangeFinished = onManualControlInteractionFinished,
        primaryButtonText = stringResource(R.string.ui_res),
        modeKey = isManualEv,
        sliderEnabled = !aeIsOff,
        primaryButtonStage = when {
            aeIsOff -> ControlStage.UNAVAILABLE
            isManualEv -> ControlStage.ON
            else -> ControlStage.OFF
        },
        onPrimaryButtonClick = {
            onSetEv(false, 0)
            onManualControlInteractionFinished()
        },
        secondaryAction = if (caps.supportsLowLightBoost) SliderAction(
            text = "NHT",
            stage = when {
                !isLowLightBoostEligible -> ControlStage.UNAVAILABLE
                state.isLowLightBoostEnabled -> ControlStage.ON
                else -> ControlStage.OFF
            },
            enabled = controlsEnabled && isLowLightBoostEligible,
            onClick = {
                onSetLowLightBoost(!state.isLowLightBoostEnabled)
                onManualControlInteractionFinished()
            }
        ) else null
    )
}
