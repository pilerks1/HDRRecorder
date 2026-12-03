package com.pilerks1.hdrrecorder.ui.camera.controls.slider

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pilerks1.hdrrecorder.ui.camera.controls.ControlStage
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisOverlay
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisStack
import com.pilerks1.hdrrecorder.ui.style.SliderDimensions
import com.pilerks1.hdrrecorder.ui.style.UiTextStyles

data class SliderAxisReservation(
    val start: Dp = 0.dp,
    val end: Dp = 0.dp
)

internal fun sliderAxisReservation(axis: AxisSpec, actionTouchExtent: Dp): SliderAxisReservation =
    if (axis.usesVerticalTrack) {
        SliderAxisReservation(end = actionTouchExtent)
    } else {
        SliderAxisReservation(start = actionTouchExtent)
    }

/** Action buttons have a fixed size, so this is the exact measured length of the action group. */
internal fun sliderActionGroupLength(actionCount: Int): Dp =
    SliderDimensions.actionButtonSize * actionCount.coerceAtLeast(0) +
        SliderDimensions.actionButtonGap * (actionCount - 1).coerceAtLeast(0)

/**
 * @param modeKey identifies the control's Auto/manual mode; changing it cancels any fling in
 * progress so stale fling updates cannot override the new mode.
 */
@Composable
fun BaseSlider(
    value: Float,
    axis: AxisSpec,
    labelString: String,
    contentDescription: String,
    ruler: SliderRuler,
    layoutLabels: List<String>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    primaryButtonText: String,
    modeKey: Any?,
    modifier: Modifier = Modifier,
    sliderEnabled: Boolean = true,
    primaryButtonStage: ControlStage,
    primaryButtonEnabled: Boolean = primaryButtonStage != ControlStage.UNAVAILABLE,
    onPrimaryButtonClick: () -> Unit,
    secondaryAction: SliderAction? = null
) {
    val buttonActions = listOf(SliderAction(primaryButtonText, primaryButtonStage,
        primaryButtonEnabled, onPrimaryButtonClick)) + listOfNotNull(secondaryAction)
    SliderPanelLayout(
        axis = axis,
        modifier = modifier.fillMaxSize(),
        actionCount = buttonActions.size,
        actions = {
            buttonActions.forEach { action ->
                SliderActionButton(action.text, action.stage, action.enabled, action.onClick)
            }
        },
        content = { axisReservation ->
            RibbonSlider(
                value = value,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                axis = axis,
                labelString = labelString,
                contentDescription = contentDescription,
                ruler = ruler,
                layoutLabels = layoutLabels,
                enabled = sliderEnabled,
                modeKey = modeKey,
                axisReservation = axisReservation,
                modifier = Modifier.fillMaxSize()
            )
        }
    )
}

@Composable
fun SliderPanelLayout(
    axis: AxisSpec,
    actionCount: Int,
    actions: @Composable () -> Unit,
    content: @Composable (SliderAxisReservation) -> Unit,
    modifier: Modifier = Modifier,
    edgePadding: Dp = SliderDimensions.actionEdgePadding,
    contentGap: Dp = 0.dp
) {
    val axisReservation = sliderAxisReservation(
        axis = axis,
        actionTouchExtent = edgePadding + sliderActionGroupLength(actionCount) + contentGap
    )
    AxisOverlay(
        axis = axis,
        modifier = modifier,
        edgePadding = edgePadding,
        overlay = {
            AxisStack(
                axis = axis,
                spacing = SliderDimensions.actionButtonGap,
                content = actions
            )
        },
        content = { content(axisReservation) }
    )
}

@Composable
fun SliderActionButton(
    text: String,
    stage: ControlStage,
    enabled: Boolean = stage != ControlStage.UNAVAILABLE,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = stage.containerColor,
            disabledContainerColor = stage.containerColor
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.size(SliderDimensions.actionButtonSize),
        shape = RoundedCornerShape(SliderDimensions.actionCornerRadius)
    ) {
        Text(
            text = text,
            color = stage.contentColor,
            fontSize = UiTextStyles.Slider.actionLabelSize,
            fontWeight = FontWeight.Bold
        )
    }
}

data class SliderAction(
    val text: String,
    val stage: ControlStage,
    val enabled: Boolean = stage != ControlStage.UNAVAILABLE,
    val onClick: () -> Unit
)
