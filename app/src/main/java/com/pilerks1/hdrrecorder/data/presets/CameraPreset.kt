package com.pilerks1.hdrrecorder.data.presets

import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.Camera2Settings
import com.pilerks1.hdrrecorder.camera.model.CameraControlValues
import com.pilerks1.hdrrecorder.camera.model.GammaSettings
import com.pilerks1.hdrrecorder.camera.model.PreviewSettings
import com.pilerks1.hdrrecorder.camera.model.RecordingAspectRatio
import com.pilerks1.hdrrecorder.camera.model.Resolution
import com.pilerks1.hdrrecorder.camera.model.VideoEncoding

/**
 * Persisted configuration only; excludes runtime and UI visibility. Preset types declare no
 * defaults: the camera state's defaults build the Default preset, which also fills missing values.
 */
data class CameraPreset(
    val id: String,
    val name: String,
    val settings: PresetSettings,
    val saveStorageLocation: Boolean,
    val recording: PresetRecordingControls?,
    val storageUri: String?
) {
    val saveRecordingOptions: Boolean get() = recording != null
}

data class PresetSettings(
    val videoCodec: String?,
    val audioCodec: String?,
    val audioBitrate: String,
    val videoBitDepth: Int,
    val encoding: VideoEncoding,
    val bitrate: String,
    val isStabilizationEnabled: Boolean,
    val isForceDisplaySdrEnabled: Boolean,
    val isRespectDisplayCutoutsEnabled: Boolean,
    val isExtendManualRangesEnabled: Boolean,
    val isWaitToLockAeEnabled: Boolean,
    val gammaSettings: GammaSettings,
    val previewSettings: PreviewSettings,
    val camera2Settings: Camera2Settings
)

data class PresetRecordingControls(
    val selectedFps: Int,
    val selectedResolution: Resolution,
    val selectedAspectRatio: RecordingAspectRatio,
    val zoomRatio: Float,
    val controls: CameraControlValues
)

/** The authoritative preset-name rule; returns a user-facing error, or null when valid. */
fun presetNameError(name: String, existingNames: List<String> = emptyList()): Int? = when {
    name.isBlank() -> R.string.ui_preset_name_required
    existingNames.any { it.equals(name.trim(), ignoreCase = true) } -> R.string.ui_preset_name_duplicate
    else -> null
}
