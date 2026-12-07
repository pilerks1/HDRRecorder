package com.pilerks1.tenbitrec

import android.app.Application
import android.content.Context
import androidx.camera.core.CameraXConfig
import com.pilerks1.tenbitrec.camera.camerax.DefaultBackCameraRepository
import com.pilerks1.tenbitrec.data.diagnostics.ErrorReporter
import com.pilerks1.tenbitrec.data.storage.StorageManager
import kotlin.concurrent.thread

class TenBitRecApplication : Application(), CameraXConfig.Provider {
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
    get() = (applicationContext as TenBitRecApplication).errorReporter

val Context.storageManager: StorageManager
    get() = (applicationContext as TenBitRecApplication).storageManager
