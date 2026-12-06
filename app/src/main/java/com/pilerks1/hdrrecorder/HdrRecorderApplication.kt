package com.pilerks1.hdrrecorder

import android.app.Application
import android.content.Context
import androidx.camera.core.CameraXConfig
import com.pilerks1.hdrrecorder.camera.camerax.DefaultBackCameraRepository
import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReporter
import com.pilerks1.hdrrecorder.data.storage.StorageManager
import kotlin.concurrent.thread

class HdrRecorderApplication : Application(), CameraXConfig.Provider {
    val storageManager by lazy { StorageManager(this) { errorReporter } }

    lateinit var errorReporter: ErrorReporter
        private set

    override fun onCreate() {
        super.onCreate()
        errorReporter = ErrorReporter(this, storageManager.diagnostics)
        errorReporter.installCrashHandler()
        // Loads the preferences file before the first composition reads it on the main thread.
        thread(name = "PreferencesPreload") { storageManager.preferences }
    }

    override fun getCameraXConfig(): CameraXConfig = DefaultBackCameraRepository.cameraXConfig()
}

val Context.errorReporter: ErrorReporter
    get() = (applicationContext as HdrRecorderApplication).errorReporter

val Context.storageManager: StorageManager
    get() = (applicationContext as HdrRecorderApplication).storageManager
