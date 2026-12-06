package com.pilerks1.hdrrecorder.ui.camera

import android.content.Intent

/** Release builds never inspect or enable debug camera runtimes. */
internal object CameraRuntimeProvider {
    fun fromIntent(intent: Intent): CameraRuntime = RealCameraRuntime
}
