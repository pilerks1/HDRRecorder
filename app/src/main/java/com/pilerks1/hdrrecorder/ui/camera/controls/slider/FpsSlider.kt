package com.pilerks1.hdrrecorder.ui.camera.controls.slider

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.pilerks1.hdrrecorder.camera.camera2.FixedFrameRates
import com.pilerks1.hdrrecorder.camera.model.CameraCapabilities
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import kotlin.math.roundToInt

@Composable
fun FpsSlider(
    isManualFps: Boolean,
    currentRange: ClosedFloatingPointRange<Float>,
    isRecording: Boolean,
    isExposureFullyManual: Boolean,
    caps: CameraCapabilities?,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    axis: AxisSpec,
    modifier: Modifier = Modifier,
    axisReservation: SliderAxisReservation = SliderAxisReservation(),
    enabled: Boolean = true
) {
    val validRanges = caps?.fpsRanges.orEmpty()
    // Without reported ranges the slider is shown for layout only and cannot be edited.
    val minFps = validRanges.minOfOrNull { it.lower }?.toFloat() ?: 15f
    val maxFps = validRanges.maxOfOrNull { it.upper }?.toFloat() ?: 60f
    val canEdit = enabled && validRanges.isNotEmpty() && (!isRecording || isManualFps)
    val ticks = remember(caps?.fpsRanges) {
        validRanges
            .flatMap { listOf(it.lower.toFloat(), it.upper.toFloat()) }
            .distinct()
            .sorted()
            .map { fps -> SliderTick(valueFraction(fps, minFps..maxFps), fps.roundToInt().toString()) }
    }
    val legalFrameRates = remember(validRanges) { FixedFrameRates.fixedFrameRates(validRanges) }
    val initialFps = FixedFrameRates.nearestFixedFrameRate(currentRange.endInclusive.roundToInt(), validRanges)
        ?: currentRange.endInclusive.roundToInt()
    val initialRange = if (isExposureFullyManual) initialFps.toFloat().let { it..it } else currentRange
    var localRange by remember(initialRange, isExposureFullyManual) { mutableStateOf(initialRange) }
    val displayTicks = remember(isExposureFullyManual, legalFrameRates, ticks, minFps, maxFps) {
        if (isExposureFullyManual) legalFrameRates.map { fps ->
            SliderTick(valueFraction(fps.toFloat(), minFps..maxFps), fps.toString())
        } else ticks
    }
    fun snapped(range: ClosedFloatingPointRange<Float>): ClosedFloatingPointRange<Float>? =
        FixedFrameRates.nearestFixedFrameRate(range.endInclusive.roundToInt(), validRanges)
            ?.toFloat()?.let { it..it }

    RotatingRangeSlider(
        value = localRange,
        onValueChange = { range ->
            localRange = if (isExposureFullyManual) snapped(range) ?: localRange else range
        },
        onValueChangeFinished = { released, starting, bound, direction ->
            val committed = if (isExposureFullyManual) snapped(released) else FpsRangeMath.clampToSupportedRange(
                released, starting, bound, direction, validRanges
            )
            committed?.let { localRange = it; onValueChange(it) }
        },
        valueRange = minFps..maxFps,
        axis = axis,
        ticks = displayTicks,
        isActive = isManualFps,
        singleThumb = isExposureFullyManual,
        enabled = canEdit && (!isExposureFullyManual || legalFrameRates.isNotEmpty()),
        axisReservation = axisReservation,
        modifier = modifier.fillMaxSize()
    )
}
