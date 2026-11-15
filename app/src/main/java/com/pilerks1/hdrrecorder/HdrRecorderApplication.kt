package com.pilerks1.hdrrecorder

import com.pilerks1.hdrrecorder.data.storage.StorageManager
import android.app.Application
import android.content.Context
import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReporter

class HdrRecorderApplication : Application() {
    val storageManager by lazy { StorageManager(this) { errorReporter } }

    lateinit var errorReporter: ErrorReporter
        private set

    override fun onCreate() {
        super.onCreate()
        errorReporter = ErrorReporter(this, storageManager.diagnostics)
        errorReporter.installCrashHandler()
    }
}

val Context.errorReporter: ErrorReporter
    get() = (applicationContext as HdrRecorderApplication).errorReporter

val Context.storageManager: StorageManager
    get() = (applicationContext as HdrRecorderApplication).storageManager
