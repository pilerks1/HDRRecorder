package com.pilerks1.hdrrecorder.ui.style

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** The app's single dark Material 3 theme; dynamic color swaps in the wallpaper palette. */
@Composable
fun AppTheme(dynamicColor: Boolean, content: @Composable () -> Unit) {
    val baseScheme = if (dynamicColor) dynamicDarkColorScheme(LocalContext.current) else darkColorScheme()
    MaterialTheme(
        colorScheme = baseScheme.copy(background = Color.Black, surface = Color.Black),
        content = content
    )
}

/** Material's standard color for disabled text and icons. */
val ColorScheme.disabledContent: Color get() = onSurface.copy(alpha = 0.38f)

/** Material's standard container color for disabled buttons. */
val ColorScheme.disabledContainer: Color get() = onSurface.copy(alpha = 0.12f)

/** Fixed colors that intentionally ignore the theme and dynamic color. */
internal object AppColors {
    /** Camera overlay controls drawn over the live preview. */
    object Control {
        val content = Color.White
        val placeholder = Color.DarkGray
        val label = Color.LightGray
        val inactive = Color.Gray
        val scrim = Color.Black

        /** Alpha that dims a disabled slider one step below its normal look. */
        const val DISABLED_SLIDER_ALPHA = 0.6f
    }

    /** Status meanings shared by recording, thermal, and compatibility. */
    object Status {
        val normal = Color.White
        val good = Color.Green
        val warning = Color.Yellow
        val elevated = Color(0xFFFFA500)
        val critical = Color.Red
    }
}
