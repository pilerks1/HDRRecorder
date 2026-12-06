package com.pilerks1.hdrrecorder.ui.style

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** The app's single dark Material 3 theme; dynamic color swaps in the wallpaper palette. Press ripples are off app-wide. */
@Composable
fun AppTheme(dynamicColor: Boolean, content: @Composable () -> Unit) {
    val baseScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(LocalContext.current)
    } else darkColorScheme()
    MaterialTheme(colorScheme = baseScheme.copy(background = Color.Black, surface = Color.Black)) {
        CompositionLocalProvider(LocalRippleConfiguration provides null, content = content)
    }
}

/** Material's standard color for disabled text and icons. */
val ColorScheme.disabledContent: Color get() = onSurface.copy(alpha = 0.38f)

/** Material's standard container color for disabled buttons. */
val ColorScheme.disabledContainer: Color get() = onSurface.copy(alpha = 0.12f)

/** Fixed status colors that intentionally ignore the theme and dynamic color. */
internal object AppColors {
    /** Alpha that dims a disabled slider one step below its normal look. */
    const val DISABLED_SLIDER_ALPHA = 0.6f

    /** Status meanings shared by recording, thermal, and compatibility. */
    object Status {
        val good = Color.Green
        val warning = Color.Yellow
        val elevated = Color(0xFFFFA500)
        val critical = Color.Red
    }
}
