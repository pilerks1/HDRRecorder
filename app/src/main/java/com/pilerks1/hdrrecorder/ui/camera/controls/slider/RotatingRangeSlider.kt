package com.pilerks1.hdrrecorder.ui.camera.controls.slider

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.formatFpsRange
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.style.SliderDimensions
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RotatingRangeSlider(
    value: ClosedFloatingPointRange<Float>,
    onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    axis: AxisSpec,
    modifier: Modifier = Modifier,
    onValueChangeFinished: ((
        releasedRange: ClosedFloatingPointRange<Float>,
        startingRange: ClosedFloatingPointRange<Float>,
        draggedBound: FpsRangeBound,
        dragDirection: Float
    ) -> Unit),
    enabled: Boolean = true,
    isActive: Boolean = true,
    singleThumb: Boolean = false,
    ticks: List<SliderTick> = emptyList(),
    axisReservation: SliderAxisReservation = SliderAxisReservation()
) {
    val textRotation = axis.contentCounterRotationDegrees

    // With no background to carry the state, the slider steps through opaque grays: On, Off (outline), Unavailable (outlineVariant).
    val colors = MaterialTheme.colorScheme
    val mainColor = when {
        isActive -> colors.onSurface
        enabled -> colors.outline
        else -> colors.outlineVariant
    }
    val secondaryColor = if (isActive || enabled) colors.outline else colors.outlineVariant

    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val density = LocalDensity.current
    val resolvedAxisReservation = SliderAxisReservation(
        start = maxOf(axisReservation.start, SliderDimensions.actionEdgePadding),
        end = maxOf(axisReservation.end, SliderDimensions.actionEdgePadding)
    )
    val reservedStartPx = with(density) { resolvedAxisReservation.start.toPx() }
    val reservedEndPx = with(density) { resolvedAxisReservation.end.toPx() }
    val thumbHalfWidthPx = with(density) { SliderDimensions.rangeThumbHalfWidth.toPx() }
    val sliderColors = SliderDefaults.colors(
        thumbColor = mainColor,
        activeTrackColor = mainColor,
        inactiveTrackColor = secondaryColor,
        disabledThumbColor = mainColor,
        disabledActiveTrackColor = mainColor,
        disabledInactiveTrackColor = secondaryColor
    )

    val interaction = RangeSliderInteraction(
        valueRange, reservedStartPx, reservedEndPx, thumbHalfWidthPx, singleThumb
    )

    val gestureKeys = arrayOf(enabled, singleThumb, resolvedAxisReservation, valueRange, thumbHalfWidthPx)
    val finish: RangeSliderFinished = { released, starting, bound, direction ->
        currentOnFinished(released, starting, bound, direction)
    }

    val thumb: @Composable (Float) -> Unit = { thumbValue ->
        FpsSliderThumb(thumbValue, mainColor, textRotation)
    }

    val frameRateLabel = stringResource(R.string.ui_frame_rate)
    val sliderContent = @Composable {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics {
                    contentDescription = frameRateLabel
                    stateDescription = "${formatFpsRange(value.start.roundToInt(), value.endInclusive.roundToInt())} FPS"
                    progressBarRangeInfo = ProgressBarRangeInfo(value.endInclusive, valueRange)
                    if (enabled) {
                        // Accessibility adjusts the upper bound, matching the single-thumb slider.
                        setProgress { target ->
                            val startingRange = currentValue
                            val released = interaction.rangeWithValue(startingRange, FpsRangeBound.UPPER, target.coerceIn(valueRange))
                            currentOnValueChange(released)
                            currentOnFinished.invoke(released, startingRange, FpsRangeBound.UPPER,
                                released.endInclusive - startingRange.endInclusive)
                            true
                        }
                    } else disabled()
                }
                .pointerInput(*gestureKeys) {
                    if (!enabled) return@pointerInput
                    detectRangeSliderTaps(
                        interaction = interaction,
                        currentValue = { currentValue },
                        onValueChange = { currentOnValueChange(it) },
                        onFinished = finish
                    )
                }
                .pointerInput(*gestureKeys) {
                    if (!enabled) return@pointerInput
                    detectRangeSliderDrags(
                        interaction = interaction,
                        currentValue = { currentValue },
                        onValueChange = { currentOnValueChange(it) },
                        onFinished = finish
                    )
            },
            contentAlignment = Alignment.Center
        ) {
            RangeSliderTickAxis(
                ticks = ticks,
                color = secondaryColor,
                axis = axis,
                reservedStartPx = reservedStartPx,
                reservedEndPx = reservedEndPx,
                thumbHalfWidthPx = thumbHalfWidthPx
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = resolvedAxisReservation.start,
                        end = resolvedAxisReservation.end
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (singleThumb) {
                    val sliderState = remember(value, valueRange) {
                        SliderState(value.endInclusive, 0, valueRange)
                    }
                    Slider(
                        state = sliderState,
                        onValueChange = {},
                        enabled = false,
                        colors = sliderColors,
                        thumb = {
                            thumb(value.endInclusive)
                        },
                        track = { trackState ->
                            SliderDefaults.Track(
                                sliderState = trackState,
                                modifier = Modifier.height(SliderDimensions.rangeTrackThickness),
                                colors = sliderColors,
                                enabled = false
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    val rangeSliderState = remember(value, valueRange) {
                        RangeSliderState(value.start, value.endInclusive, 0, valueRange)
                    }
                    RangeSlider(
                        state = rangeSliderState,
                        onValueChange = {},
                        enabled = false,
                        colors = sliderColors,
                        startThumb = {
                            thumb(value.start)
                        },
                        endThumb = {
                            thumb(value.endInclusive)
                        },
                        track = { trackState ->
                            SliderDefaults.Track(
                                rangeSliderState = trackState,
                                modifier = Modifier.height(SliderDimensions.rangeTrackThickness),
                                colors = sliderColors,
                                enabled = false
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.rotateForAxis(axis)) {
            sliderContent()
        }
    }
}
