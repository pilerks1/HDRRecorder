package com.pilerks1.hdrrecorder.ui.camera.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisSpec
import com.pilerks1.hdrrecorder.ui.camera.layout.AxisStack
import com.pilerks1.hdrrecorder.ui.camera.state.CameraUiEvent
import com.pilerks1.hdrrecorder.ui.style.AppColors
import com.pilerks1.hdrrecorder.ui.style.CameraDimensions
import com.pilerks1.hdrrecorder.ui.style.UiTextStyles

/** Camera buttons use their visible bounds for both layout and touch input. */
@Composable
internal fun CameraControlTouchTargets(content: @Composable () -> Unit) {
    val configuration = LocalViewConfiguration.current
    val buttonConfiguration = remember(configuration) {
        object : ViewConfiguration by configuration {
            override val minimumTouchTargetSize = DpSize.Zero
        }
    }
    CompositionLocalProvider(
        LocalViewConfiguration provides buttonConfiguration,
        LocalMinimumInteractiveComponentSize provides 0.dp,
        content = content
    )
}

/** Record plus pause/settings, ordered along the control axis. */
@Composable
fun PrimaryCameraActions(
    isRecording: Boolean,
    isPaused: Boolean,
    recordEnabled: Boolean,
    onEvent: (CameraUiEvent) -> Unit,
    axis: AxisSpec,
    modifier: Modifier = Modifier
) {
    val record = @Composable {
        IconAction(
            icon = ImageVector.vectorResource(
                if (isRecording) R.drawable.ic_stop else R.drawable.ic_radio_button_checked
            ),
            contentDescription = if (isRecording) stringResource(R.string.ui_stop) else stringResource(R.string.ui_record),
            tint = if (isRecording) AppColors.Control.content else AppColors.Status.critical,
            sizeDp = CameraDimensions.RECORD_BUTTON_DP,
            enabled = recordEnabled,
            onClick = { onEvent(CameraUiEvent.ToggleRecording) }
        )
    }
    val secondary = @Composable {
        if (isRecording) {
            IconAction(
                icon = if (isPaused) Icons.Filled.PlayArrow else ImageVector.vectorResource(R.drawable.ic_pause),
                contentDescription = if (isPaused) stringResource(R.string.ui_play) else stringResource(R.string.ui_pause),
                onClick = { onEvent(CameraUiEvent.TogglePause) }
            )
        } else {
            IconAction(
                icon = Icons.Filled.Settings,
                contentDescription = stringResource(R.string.ui_settings),
                onClick = { onEvent(CameraUiEvent.OpenSettings) }
            )
        }
    }
    AxisStack(axis = axis, modifier = modifier) {
        if (axis.usesVerticalTrack) {
            record()
            secondary()
        } else {
            secondary()
            record()
        }
    }
}

@Composable
private fun IconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = AppColors.Control.content,
    sizeDp: Float = CameraDimensions.SECONDARY_ACTION_DP,
    enabled: Boolean = true
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else ControlStage.UNAVAILABLE.contentColor,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun ManualResetButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                color = AppColors.Control.scrim.copy(alpha = 0.5f),
                shape = RoundedCornerShape(CameraDimensions.manualResetCornerRadius)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.ui_res),
            style = UiTextStyles.Slider.tick.copy(
                color = ControlStage.ON.contentColor,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
    }
}
