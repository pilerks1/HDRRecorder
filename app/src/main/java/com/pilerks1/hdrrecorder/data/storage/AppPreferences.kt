package com.pilerks1.hdrrecorder.data.storage

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small global preferences; preset documents belong to StorageManager. */
class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("hdr_recorder_prefs", Context.MODE_PRIVATE)
    private val dynamicColor = MutableStateFlow(prefs.getBoolean("use_dynamic_color", false))

    var storageUri: String?
        get() = prefs.getString("storage_uri", null)
        set(value) = prefs.edit { putString("storage_uri", value) }

    /** The preset restored on the next launch. */
    var lastPresetId: String?
        get() = prefs.getString("last_preset_id", null)
        set(value) = prefs.edit { putString("last_preset_id", value) }

    /**
     * Opaque last-used settings document, owned by PresetManager. Kept here rather than in a
     * document file because the application preloads this file before the first bind needs it.
     */
    var lastUsedSettings: String?
        get() = prefs.getString("last_used_settings", null)
        set(value) = prefs.edit { putString("last_used_settings", value) }

    /** App-wide theme choice, observed by the activity; never stored in presets. */
    val useDynamicColor: StateFlow<Boolean> = dynamicColor.asStateFlow()

    fun setUseDynamicColor(enabled: Boolean) {
        prefs.edit { putBoolean("use_dynamic_color", enabled) }
        dynamicColor.value = enabled
    }
}
