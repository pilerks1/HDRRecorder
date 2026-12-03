package com.pilerks1.hdrrecorder.ui.camera.controls

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.pilerks1.hdrrecorder.ui.style.disabledContainer
import com.pilerks1.hdrrecorder.ui.style.disabledContent

/** The three looks shared by camera control buttons and indicators; tappability is decided separately. */
enum class ControlStage {
    ON, OFF, UNAVAILABLE;

    val containerColor: Color
        @Composable get() = when (this) {
            ON -> MaterialTheme.colorScheme.surfaceVariant
            OFF -> MaterialTheme.colorScheme.surfaceContainerHigh
            UNAVAILABLE -> MaterialTheme.colorScheme.disabledContainer
        }

    val contentColor: Color
        @Composable get() = when (this) {
            ON -> MaterialTheme.colorScheme.onSurface
            OFF -> MaterialTheme.colorScheme.onSurfaceVariant
            UNAVAILABLE -> MaterialTheme.colorScheme.disabledContent
        }
}
