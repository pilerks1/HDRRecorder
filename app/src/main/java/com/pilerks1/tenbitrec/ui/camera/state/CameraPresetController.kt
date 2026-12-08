package com.pilerks1.tenbitrec.ui.camera.state

import com.pilerks1.tenbitrec.camera.camerax.CameraControlCoordinator
import com.pilerks1.tenbitrec.data.diagnostics.ErrorReporter
import com.pilerks1.tenbitrec.data.diagnostics.IssueCode
import com.pilerks1.tenbitrec.data.presets.CameraPreset
import com.pilerks1.tenbitrec.data.presets.PresetManager
import com.pilerks1.tenbitrec.data.presets.presetNameError
import com.pilerks1.tenbitrec.data.storage.AppPreferences
import com.pilerks1.tenbitrec.data.storage.RecordingStorageManager
import com.pilerks1.tenbitrec.data.telemetry.StatsManager
import com.pilerks1.tenbitrec.ui.camera.CameraRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Coordinates persisted presets using the existing screen busy gate. */
internal class CameraPresetController(
    private val uiState: MutableStateFlow<CameraUiState>,
    private val scope: CoroutineScope,
    private val presetManager: PresetManager,
    private val preferencesManager: AppPreferences,
    private val recordingStorage: RecordingStorageManager,
    private val statsManager: StatsManager,
    private val controlCoordinator: CameraControlCoordinator,
    private val cameraRuntime: CameraRuntime,
    private val reporter: ErrorReporter,
    private val isRecordingBusy: () -> Boolean,
    private val bindImmediately: () -> Unit,
    private val requestRebind: () -> Unit,
    private val setZoomRatio: (Float) -> Unit,
    private val cancelExposureTransition: () -> Unit,
    private val normalizeManualControls: () -> Unit
) {
    private var presetDocuments: List<CameraPreset> = emptyList()

    fun onEvent(event: CameraUiEvent.PresetEvent) {
        when (event) {
            // All document operations share a single busy gate, including recording startup.
            CameraUiEvent.RetryPresets -> if (!uiState.value.arePresetsInitialized) initializePresets()
            is CameraUiEvent.AddPreset -> runPresetOperation {
                val name = event.name.trim()
                presetNameError(name, presetDocuments.map { it.name })?.let { throw IllegalArgumentException("Invalid preset name") }
                val preset = uiState.value.toPreset(PresetManager.newId(), name)
                presetManager.save(preset, create = true)
                refreshPresets()
                selectSavedPreset(preset)
            }
            CameraUiEvent.SavePreset -> runPresetOperation {
                val state = uiState.value
                val preset = state.toPreset(requireNotNull(state.currentPresetId), state.currentPresetName)
                presetManager.save(preset)
                refreshPresets()
                selectSavedPreset(preset)
            }
            is CameraUiEvent.LoadPreset -> runPresetOperation {
                val id = presetDocuments.firstOrNull { it.name == event.name }?.id ?: return@runPresetOperation
                activatePreset(presetManager.read(id))
            }
            is CameraUiEvent.DeletePreset -> runPresetOperation {
                val id = presetDocuments.first { it.name == event.name }.id
                presetManager.delete(id)
                refreshPresets()
                selectAfterDeletion()
            }
            CameraUiEvent.DeleteAllPresets -> runPresetOperation {
                for (preset in presetDocuments) if (preset.id != PresetManager.DEFAULT_ID) presetManager.delete(preset.id)
                refreshPresets()
                selectAfterDeletion()
            }
            is CameraUiEvent.SetSaveRecordingOptions -> uiState.update { it.copy(saveRecordingOptions = event.enabled) }
            is CameraUiEvent.SetSaveStorageLocation -> uiState.update { it.copy(saveStorageLocation = event.enabled) }
        }
    }

    private fun runPresetOperation(operation: suspend () -> Unit) {
        if (uiState.value.isPresetBusy || isRecordingBusy()) return
        uiState.update { it.copy(isPresetBusy = true) }
        scope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Refresh after partial operations; retain secondary failures on the original report.
                // A bulk deletion may have removed some files before failing.
                try {
                    refreshPresets()
                    if (uiState.value.arePresetsInitialized) selectAfterDeletion()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (refreshError: Exception) {
                    error.addSuppressed(refreshError)
                }
                reporter.report(IssueCode.PRESET_OPERATION, "presetOperation", error)
            } finally {
                uiState.update { it.copy(isPresetBusy = false) }
            }
        }
    }

    fun initializePresets() {
        runPresetOperation {
            // Only the restored settings gate the first bind; the full list loads afterward.
            // Restores the last session's settings, or Default when they are missing or unreadable.
            val preset = try {
                presetManager.readLastUsed()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } ?: presetManager.default
            activatePreset(preset)
            refreshPresets()
        }
    }

    /** Stores the current settings for the next launch, including unsaved changes to the selected preset. */
    fun saveLastUsedSettings() {
        val state = uiState.value
        val id = state.currentPresetId?.takeIf { state.arePresetsInitialized } ?: return
        try {
            presetManager.saveLastUsed(state.toPreset(id, state.currentPresetName))
        } catch (error: Exception) {
            reporter.report(IssueCode.PRESET_OPERATION, "saveLastUsedSettings", error)
        }
    }

    private suspend fun refreshPresets() {
        presetDocuments = presetManager.list()
        uiState.update { it.copy(presetsList = presetDocuments.map { preset -> preset.name }) }
    }

    private fun selectSavedPreset(preset: CameraPreset) {
        uiState.update { it.copy(currentPresetId = preset.id, currentPresetName = preset.name) }
    }

    private suspend fun selectAfterDeletion() {
        if (presetDocuments.any { it.id == uiState.value.currentPresetId }) return
        activatePreset(presetManager.default)
    }

    /**
     * The first activation completes initialization and starts the first bind at once. Later ones
     * follow the settings rule: rebind after Settings closes, and only if the session changed.
     * Either way this happens before checking the preset's folder, which never affects the camera
     * session; the preset busy gate keeps recording blocked until the check finishes.
     */
    private suspend fun activatePreset(preset: CameraPreset) {
        val isFirstActivation = !uiState.value.arePresetsInitialized
        applyPreset(preset)
        selectSavedPreset(preset)
        uiState.update { it.copy(arePresetsInitialized = true) }
        if (isFirstActivation) bindImmediately() else requestRebind()
        applyPresetDestination(preset)
    }

    private fun applyPreset(preset: CameraPreset) {
        cancelExposureTransition()
        controlCoordinator.invalidateLowLightBoostRequest()
        uiState.update { it.withPreset(preset).copy(isExposureTransitioning = false) }
        normalizeManualControls()
        if (cameraRuntime.usesCameraHardware) {
            // Zoom is live, so a preset that needs no rebind still applies its saved ratio.
            setZoomRatio(uiState.value.zoomState.ratio)
        } else {
            uiState.update { it.copy(zoomState = it.zoomState.let { zoom ->
                zoom.copy(ratio = zoom.ratio.coerceIn(zoom.minRatio, zoom.maxRatio))
            }) }
        }
    }

    private suspend fun applyPresetDestination(preset: CameraPreset) {
        if (preset.saveStorageLocation) {
            val saved = preset.storageUri
            val usable = saved?.let { recordingStorage.checkPresetDestination(it) } ?: Result.success(true)
            if (usable.getOrDefault(false)) {
                uiState.update { it.copy(storageUri = saved) }
                preferencesManager.storageUri = saved
            } else {
                reporter.report(IssueCode.PRESET_FOLDER, "applyPreset", usable.exceptionOrNull(),
                    mapOf("recovery" to "current folder kept"))
            }
        }
        statsManager.updateStorageUri(uiState.value.storageUri)
    }
}
