package com.pilerks1.hdrrecorder.ui.camera.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.GammaMode
import com.pilerks1.hdrrecorder.camera.model.VideoColorOption
import com.pilerks1.hdrrecorder.data.presets.PresetManager
import com.pilerks1.hdrrecorder.ui.camera.state.CameraUiEvent
import com.pilerks1.hdrrecorder.ui.camera.state.CameraUiState
import com.pilerks1.hdrrecorder.ui.style.SettingsDimensions

/**
 * Settings UI overlay.
 * Full screen black background style with modular sections. Settings cannot open while
 * recording, so every section is editable here.
 */
@Composable
internal fun CameraSettingsScreen(
    state: CameraUiState,
    onEvent: (CameraUiEvent) -> Unit,
    onNavigateToCompatibility: () -> Unit,
    onShowDiagnostics: () -> Unit
) {
    val onClose = { onEvent(CameraUiEvent.CloseSettings) }
    BackHandler(onBack = onClose)
    val options = state.recordingOptions
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(SettingsDimensions.screenPadding)
        ) {
            SettingsHeader(onClose = onClose)

            PresetSettingsSection(
                currentPreset = state.currentPresetName,
                isDefaultPreset = state.currentPresetId == PresetManager.DEFAULT_ID,
                presetsList = state.presetsList,
                onAddPreset = { onEvent(CameraUiEvent.AddPreset(it)) },
                onSavePreset = { onEvent(CameraUiEvent.SavePreset) },
                saveRecordingOptions = state.saveRecordingOptions,
                onSaveRecordingOptionsChange = { onEvent(CameraUiEvent.SetSaveRecordingOptions(it)) },
                saveStorageLocation = state.saveStorageLocation,
                onSaveStorageLocationChange = { onEvent(CameraUiEvent.SetSaveStorageLocation(it)) },
                presetsEnabled = state.arePresetsInitialized,
                presetBusy = state.isPresetBusy,
                onRetryPresets = { onEvent(CameraUiEvent.RetryPresets) },
                onLoadPreset = { onEvent(CameraUiEvent.LoadPreset(it)) },
                onDeletePreset = { onEvent(CameraUiEvent.DeletePreset(it)) },
                onDeleteAllPresets = { onEvent(CameraUiEvent.DeleteAllPresets) }
            )

            SectionDivider()

            VideoSettingsSection(
                videoCodec = state.videoCodec,
                videoCodecs = options.videoCodecs,
                onVideoCodecChange = { onEvent(CameraUiEvent.SetVideoCodec(it)) },
                compatibleVideoCodecs = options.colorsByVideoCodec.filterValues {
                    VideoColorOption(state.videoBitDepth, state.encoding) in it
                }.keys,
                bitrate = state.bitrate,
                onBitrateChange = { onEvent(CameraUiEvent.SetBitrate(it)) },
                isStabilizationEnabled = state.isStabilizationEnabled,
                onStabilizationChange = { onEvent(CameraUiEvent.SetStabilization(it)) }
            )

            SectionDivider()

            ColorSettingsSection(
                bitDepth = state.videoBitDepth,
                colors = options.allColors(),
                compatibleColors = options.colors(state.videoCodec),
                onBitDepthChange = { onEvent(CameraUiEvent.SetVideoBitDepth(it)) },
                encoding = state.encoding,
                onEncodingChange = { onEvent(CameraUiEvent.SetEncoding(it)) }
            )

            if (state.encoding.supportsGammaCurveSelection) {
                SectionDivider()
                GammaSettingsSection(state.gammaSettings, listOf(GammaMode.AUTO) + state.cameraCapabilities?.gammaModes.orEmpty()) {
                    onEvent(CameraUiEvent.SetGammaSettings(it))
                }
            }

            SectionDivider()

            AudioSettingsSection(
                codec = state.audioCodec,
                codecs = options.audioCodecs,
                onCodecChange = { onEvent(CameraUiEvent.SetAudioCodec(it)) },
                bitrate = state.audioBitrate,
                onBitrateChange = { onEvent(CameraUiEvent.SetAudioBitrate(it)) }
            )

            SectionDivider()

            PreviewSettingsSection(
                settings = state.previewSettings,
                options = state.previewOptions,
                onFrameRateChange = { onEvent(CameraUiEvent.SetPreviewFrameRate(it)) },
                onDynamicRangeChange = { onEvent(CameraUiEvent.SetPreviewDynamicRange(it)) },
                isRespectDisplayCutoutsEnabled = state.isRespectDisplayCutoutsEnabled,
                onRespectDisplayCutoutsChange = { onEvent(CameraUiEvent.SetRespectDisplayCutouts(it)) },
                isForceDisplaySdrEnabled = state.isForceDisplaySdrEnabled,
                onForceDisplaySdrChange = { onEvent(CameraUiEvent.SetForceDisplaySdr(it)) },
                useDynamicColor = state.useDynamicColor,
                onUseDynamicColorChange = { onEvent(CameraUiEvent.SetUseDynamicColor(it)) }
            )

            SectionDivider()

            Camera2SettingsSection(
                settings = state.camera2Settings,
                capabilities = state.cameraCapabilities?.camera2Modes,
                isManualFocus = state.manualControlsState.isManualFocus,
                onOverrideEnabledChange = { control, enabled ->
                    onEvent(CameraUiEvent.SetCamera2OverrideEnabled(control, enabled))
                },
                onModeChange = { control, mode -> onEvent(CameraUiEvent.SetCamera2Mode(control, mode)) },
                isExtendManualRangesEnabled = state.isExtendManualRangesEnabled,
                onExtendManualRangesChange = { onEvent(CameraUiEvent.SetExtendManualRanges(it)) },
                isWaitToLockAeEnabled = state.isWaitToLockAeEnabled,
                onWaitToLockAeChange = { onEvent(CameraUiEvent.SetWaitToLockAe(it)) }
            )

            SectionDivider()

            StorageSettingsSection(
                storageUri = state.storageUri,
                onStorageUriSelected = { onEvent(CameraUiEvent.SetStorageUri(it)) }
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.navigationGap))

            OutlinedButton(
                onClick = { onClose(); onNavigateToCompatibility() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.ui_check_device_compatibility))
            }
            OutlinedButton(
                onClick = { onClose(); onShowDiagnostics() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.diagnostics_title))
            }
        }
    }
}
