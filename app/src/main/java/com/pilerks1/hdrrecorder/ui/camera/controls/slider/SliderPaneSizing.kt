package com.pilerks1.hdrrecorder.ui.camera.controls.slider

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.pilerks1.hdrrecorder.camera.model.CameraCapabilities
import com.pilerks1.hdrrecorder.camera.model.CameraZoomState
import com.pilerks1.hdrrecorder.ui.camera.controls.CameraControlPanel
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.camera.layout.CameraOrientation
import com.pilerks1.hdrrecorder.ui.style.SliderDimensions
import com.pilerks1.hdrrecorder.ui.style.UiTextStyles
import kotlin.math.max

internal data class SliderPaneSizing(
    private val thicknesses: Map<CameraOrientation, Map<CameraControlPanel, Float>>
) {
    fun thicknessFor(axis: AxisSpec, panel: CameraControlPanel?): Float =
        panel?.let { thicknesses[axis.orientation]?.get(it) } ?: 0f

    fun maximumThicknessFor(axis: AxisSpec): Float =
        thicknesses[axis.orientation]?.values?.maxOrNull() ?: 0f
}

@Composable
internal fun rememberSliderPaneSizing(
    panels: List<CameraControlPanel>,
    caps: CameraCapabilities?,
    zoomState: CameraZoomState
): SliderPaneSizing {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    return remember(panels, caps, zoomState.minRatio, zoomState.maxRatio, zoomState.inventory, density, textMeasurer) {
        val fpsLabels = fpsLayoutLabels(caps)
        val isoHasBoost = caps?.supportsPostRawSensitivityBoost == true
        SliderPaneSizing(
            thicknesses = CameraOrientation.entries.map(::AxisSpec).associate { axis ->
                axis.orientation to panels.associateWith { panel ->
                    with(density) {
                        if (panel == CameraControlPanel.RESOLUTION) {
                            rangePaneThicknessPx(
                                axis = axis,
                                thumbLabel = fpsLabels.maxMeasuredSize(textMeasurer, UiTextStyles.Slider.rangeThumb),
                                tickLabel = fpsLabels.maxMeasuredSize(textMeasurer, UiTextStyles.Slider.rangeTick)
                            )
                        } else {
                            val boostRange = caps?.postRawSensitivityBoostRange
                                ?.takeIf { panel == CameraControlPanel.ISO && isoHasBoost }
                            val stacksBoost = boostRange != null
                            val panelScales = listOfNotNull(
                                panelScale(panel, caps, zoomState),
                                boostRange?.let(CameraSliderScales::postRawSensitivity)
                            )
                            val liveLabels = panelScales.flatMap { it.layoutLabels }
                            val tickLabels = panelScales.flatMap { it.ruler.ticks + it.ruler.markers }
                                .map(SliderTick::label)
                                .filter(String::isNotEmpty)
                                .ifEmpty { liveLabels }
                            val thickness = standardPaneThicknessPx(
                                axis = axis,
                                liveLabel = liveLabels.maxMeasuredSize(textMeasurer, UiTextStyles.Slider.liveReadout),
                                tickLabel = tickLabels.maxMeasuredSize(textMeasurer, UiTextStyles.Slider.tick)
                            )
                            if (stacksBoost) thickness * 2f else thickness
                        }
                    }
                }
            }
        )
    }
}

/** The label extent across the slider track for the given axis. */
internal fun IntSize.crossExtent(axis: AxisSpec): Float =
    (if (axis.usesVerticalTrack) width else height).toFloat()

private fun Density.standardPaneThicknessPx(axis: AxisSpec, liveLabel: IntSize, tickLabel: IntSize): Float {
    val contentExtent = standardSliderTopExtentPx(axis, liveLabel) + standardSliderBottomExtentPx(axis, tickLabel)
    return max(SliderDimensions.actionButtonSize.toPx(), contentExtent + 2f * SliderDimensions.standardPaneEdgePadding.toPx())
}

internal fun Density.standardSliderTopExtentPx(axis: AxisSpec, liveLabel: IntSize): Float =
    SliderDimensions.centerIndicatorHalfHeight.toPx() +
        SliderDimensions.standardElementGap.toPx() +
        liveLabel.crossExtent(axis)

private fun Density.standardSliderBottomExtentPx(axis: AxisSpec, tickLabel: IntSize): Float =
    SliderDimensions.centerIndicatorHalfHeight.toPx() +
        SliderDimensions.standardElementGap.toPx() +
        SliderDimensions.sliderTickHeight.toPx() +
        SliderDimensions.standardElementGap.toPx() +
        tickLabel.crossExtent(axis)

private fun Density.rangePaneThicknessPx(axis: AxisSpec, thumbLabel: IntSize, tickLabel: IntSize): Float {
    val tickCenterOffset = SliderDimensions.rangeTickOffset.toPx() +
        SliderDimensions.sliderTickHeight.toPx() +
        SliderDimensions.rangeTickTextPadding.toPx() +
        tickLabel.height / 2f
    val thumbHalfHeight = SliderDimensions.rangeThumbHalfHeight.toPx()
    val upperExtent = max(thumbHalfHeight, SliderDimensions.rangeThumbLabelOffset.toPx() + thumbLabel.crossExtent(axis) / 2f)
    val lowerExtent = max(thumbHalfHeight, tickCenterOffset + tickLabel.crossExtent(axis) / 2f)
    val contentThickness = 2f * max(upperExtent, lowerExtent)
    return max(SliderDimensions.actionButtonSize.toPx(), contentThickness) +
        2f * SliderDimensions.resolutionContentPadding.toPx()
}

private fun panelScale(
    panel: CameraControlPanel,
    caps: CameraCapabilities?,
    zoomState: CameraZoomState
): SliderScale<*>? = when (panel) {
    CameraControlPanel.RESOLUTION -> null
    CameraControlPanel.ZOOM -> CameraSliderScales.zoom(zoomState)
    CameraControlPanel.ISO -> caps?.isoRange?.let(CameraSliderScales::iso)
    CameraControlPanel.SHUTTER -> caps?.ssRangeNanos?.let(CameraSliderScales::shutter)
    CameraControlPanel.EXPOSURE_COMPENSATION -> caps?.evRange?.let { range ->
        caps.evStep?.let { CameraSliderScales.exposureCompensation(range, it) }
    }
    CameraControlPanel.FOCUS -> caps?.focusMinDistanceDiopters?.let(CameraSliderScales::focus)
    CameraControlPanel.WHITE_BALANCE -> caps?.cctTemperatureRange?.let(CameraSliderScales::whiteBalance)
    CameraControlPanel.TINT -> CameraSliderScales.tint()
}

private fun fpsLayoutLabels(caps: CameraCapabilities?): List<String> {
    val values = caps?.fpsRanges
        ?.flatMap { listOf(it.lower, it.upper) }
        ?.distinct()
        .orEmpty()
    return (values.ifEmpty { listOf(15, 60) }).map(Int::toString)
}

internal fun List<String>.maxMeasuredSize(
    textMeasurer: TextMeasurer,
    style: TextStyle
): IntSize {
    var maxWidth = 0
    var maxHeight = 0
    forEach { label ->
        val size = textMeasurer.measure(AnnotatedString(label), style = style).size
        maxWidth = max(maxWidth, size.width)
        maxHeight = max(maxHeight, size.height)
    }
    return IntSize(maxWidth, maxHeight)
}
