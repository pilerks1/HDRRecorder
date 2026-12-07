package com.pilerks1.hdrrecorder.data.diagnostics

import androidx.annotation.StringRes
import com.pilerks1.hdrrecorder.R

enum class IssueSeverity { INFO, WARNING, ERROR }

enum class IssueCode(
    @StringRes val message: Int,
    val severity: IssueSeverity = IssueSeverity.ERROR,
    val includeSettings: Boolean = false
) {
    CAMERA_START(R.string.issue_camera_start),
    CAMERA_RUNTIME(R.string.issue_camera_runtime),
    CAMERA_CONFIGURATION(R.string.issue_camera_configuration, includeSettings = true),
    CAMERA_SETUP(R.string.issue_camera_setup),
    CAMERA_CONTROL(R.string.issue_camera_control, IssueSeverity.WARNING),
    RECORDING_START(R.string.issue_recording_start),
    RECORDING_BUSY(R.string.issue_recording_busy, IssueSeverity.INFO),
    RECORDING_FAILED(R.string.issue_recording_failed),
    RECORDING_CONTROL(R.string.issue_recording_control),
    STORAGE_ACCESS(R.string.issue_storage_access),
    STORAGE_FALLBACK(R.string.issue_storage_fallback, IssueSeverity.WARNING),
    STORAGE_CLEANUP(R.string.issue_storage_cleanup, IssueSeverity.WARNING),
    PRESET_OPERATION(R.string.issue_preset_operation),
    PRESET_UNREADABLE(R.string.issue_preset_unreadable, IssueSeverity.WARNING),
    PRESET_UPGRADED(R.string.issue_preset_upgraded, IssueSeverity.INFO),
    PRESET_FOLDER(R.string.issue_preset_folder, IssueSeverity.WARNING),
    COMPATIBILITY_SCAN(R.string.issue_compatibility_scan),
    COMPATIBILITY_CACHE(R.string.issue_compatibility_cache, IssueSeverity.WARNING),
    CAPABILITY_QUERY(R.string.issue_capability_query, IssueSeverity.WARNING),
    TELEMETRY(R.string.issue_telemetry, IssueSeverity.WARNING),
    CRASH(R.string.issue_crash, IssueSeverity.INFO)
}

data class IssueRecord(
    val id: String,
    val code: IssueCode,
    val timestamp: Long,
    val operation: String,
    val details: String,
    val occurrences: Int = 1,
    val settings: Map<String, String> = emptyMap()
)

data class ErrorReportState(
    val history: List<IssueRecord> = emptyList(),
    val pending: List<String> = emptyList(),
    val persistenceAvailable: Boolean = true
)

/** The only settings an issue record may store and export. */
internal val ISSUE_SETTINGS_KEYS = setOf("resolution", "fps", "bitDepth", "encoding", "videoCodec", "stabilization")
