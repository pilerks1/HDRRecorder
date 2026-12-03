package com.pilerks1.hdrrecorder.ui.camera

import android.content.Context
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Lets Android drive the camera Activity through all four sensor orientations,
 * even when the system-wide rotation lock is enabled.
 *
 * During recording, locks to whatever orientation was active when recording started.
 */
@Composable
internal fun ActivityOrientationManagement(isRecording: Boolean) {
    val activity = checkNotNull(LocalActivity.current)

    // Restores the manifest's fullSensor value, so other screens keep the same rotation behavior.
    DisposableEffect(activity, isRecording) {
        if (isRecording) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        onDispose {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
    }
}

/**
 * Observes the rotation Android actually applied to this Activity's display.
 * This updates CameraX metadata only; it never changes Activity orientation or
 * requests a camera rebind.
 */
@Composable
internal fun DisplayRotationListener(onDisplayRotationChanged: (Int) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val latestCallback = rememberUpdatedState(onDisplayRotationChanged)

    DisposableEffect(context, view) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit

            override fun onDisplayRemoved(displayId: Int) = Unit

            override fun onDisplayChanged(changedDisplayId: Int) {
                val display = view.display ?: return
                if (changedDisplayId == display.displayId) latestCallback.value(display.rotation)
            }
        }

        view.display?.let { latestCallback.value(it.rotation) }
        displayManager.registerDisplayListener(listener, null)

        onDispose {
            displayManager.unregisterDisplayListener(listener)
        }
    }
}

@Composable
internal fun HdrBrightnessManagement(shouldLimitBrightness: Boolean) {
    val window = LocalActivity.current?.window
    DisposableEffect(window, shouldLimitBrightness) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window?.setDesiredHdrHeadroom(if (shouldLimitBrightness) 1.0f else 0.0f)
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window?.setDesiredHdrHeadroom(0.0f)
            }
        }
    }
}

@Composable
internal fun SystemUiManagement() {
    val view = LocalView.current
    val window = checkNotNull(LocalActivity.current).window
    DisposableEffect(window, view) {
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {
            insetsController.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
internal fun ScreenTimeoutManagement(isRecording: Boolean) {
    val window = checkNotNull(LocalActivity.current).window
    DisposableEffect(window, isRecording) {
        if (isRecording) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
