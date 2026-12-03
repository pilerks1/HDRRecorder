package com.pilerks1.hdrrecorder.ui.camera.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.data.presets.presetNameError
import com.pilerks1.hdrrecorder.ui.ChoiceDropdown
import com.pilerks1.hdrrecorder.ui.style.SettingsDimensions
import com.pilerks1.hdrrecorder.ui.style.UiTextStyles
import com.pilerks1.hdrrecorder.ui.surfaceButtonColors

@Composable
fun PresetSettingsSection(
    currentPreset: String,
    presetsList: List<String>,
    onAddPreset: (String) -> Unit,
    onSavePreset: () -> Unit,
    saveRecordingOptions: Boolean,
    onSaveRecordingOptionsChange: (Boolean) -> Unit,
    saveStorageLocation: Boolean,
    onSaveStorageLocationChange: (Boolean) -> Unit,
    presetsEnabled: Boolean,
    presetBusy: Boolean,
    onRetryPresets: () -> Unit,
    onLoadPreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onDeleteAllPresets: () -> Unit
) {
    val focusManager = LocalFocusManager.current

    // Dialog States
    var showAddDialog by remember { mutableStateOf(false) }
    var showDeleteCurrentDialog by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }

    SectionTitle(stringResource(R.string.ui_preset))

    val enabled = presetsEnabled && !presetBusy
    if (presetBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    if (!presetsEnabled && !presetBusy) {
        TextButton(onClick = onRetryPresets) { Text(stringResource(R.string.ui_retry_loading_presets)) }
    }

    // Current Preset Dropdown
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = stringResource(R.string.ui_current_preset), fontSize = UiTextStyles.Settings.rowTitleSize, color = Color.White)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.rowGap)
        ) {
            Button(
                onClick = { showAddDialog = true },
                enabled = enabled,
                colors = surfaceButtonColors(),
                contentPadding = PaddingValues(horizontal = SettingsDimensions.presetButtonHorizontalPadding, vertical = SettingsDimensions.presetButtonVerticalPadding)
            ) {
                Text(stringResource(R.string.ui_add))
            }
            ChoiceDropdown(
                value = if (presetsList.isEmpty()) stringResource(R.string.ui_no_presets) else currentPreset,
                choices = presetsList.map { it to it },
                enabled = enabled,
                onSelect = onLoadPreset
            )
        }
    }

    Spacer(modifier = Modifier.height(SettingsDimensions.controlSpacing))

    // Preset Action Buttons
    val actionsEnabled = enabled && presetsList.isNotEmpty()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.rowGap)
    ) {
        PresetActionButton(stringResource(R.string.ui_save), actionsEnabled, onSavePreset)
        PresetActionButton(stringResource(R.string.ui_delete_current), actionsEnabled) { showDeleteCurrentDialog = true }
        PresetActionButton(stringResource(R.string.ui_delete_all), actionsEnabled) { showDeleteAllDialog = true }
    }

    Spacer(modifier = Modifier.height(SettingsDimensions.sectionSpacing))

    HdrSettingsSwitchRow(
        label = stringResource(R.string.ui_save_recording_options),
        description = stringResource(R.string.ui_include_main_camera_controls_manual_values_and_zoom_when_saving_this_p),
        checked = saveRecordingOptions,
        enabled = enabled,
        onCheckedChange = onSaveRecordingOptionsChange
    )

    Spacer(modifier = Modifier.height(SettingsDimensions.sectionSpacing))

    HdrSettingsSwitchRow(
        label = stringResource(R.string.ui_save_storage_location),
        description = stringResource(R.string.ui_include_the_currently_selected_storage_folder_when_saving_this_preset),
        checked = saveStorageLocation,
        enabled = enabled,
        onCheckedChange = onSaveStorageLocationChange
    )

    // --- Dialogs ---

    if (showAddDialog) {
        val nameError = presetNameError(newPresetName, presetsList)
        val dismissAdd = {
            showAddDialog = false
            newPresetName = ""
            focusManager.clearFocus()
        }
        AlertDialog(
            onDismissRequest = dismissAdd,
            title = { Text(stringResource(R.string.ui_add_preset), color = Color.White) },
            text = {
                OutlinedTextField(
                    value = newPresetName,
                    onValueChange = { newPresetName = it },
                    label = { Text(stringResource(R.string.ui_preset_name), color = Color.LightGray) },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = { nameError?.let { Text(stringResource(it)) } },
                    colors = settingsTextFieldColors(unfocusedBorderColor = Color.Gray)
                )
            },
            confirmButton = {
                TextButton(enabled = enabled && nameError == null, onClick = {
                    onAddPreset(newPresetName.trim())
                    dismissAdd()
                }) {
                    DialogConfirmText()
                }
            },
            dismissButton = {
                TextButton(onClick = dismissAdd) { DialogCancelText() }
            },
            containerColor = Color.DarkGray
        )
    }

    if (showDeleteCurrentDialog) {
        ConfirmationDialog(
            title = stringResource(R.string.ui_delete_preset),
            message = stringResource(R.string.ui_delete_preset_confirmation, currentPreset),
            onConfirm = { onDeletePreset(currentPreset) },
            onDismiss = { showDeleteCurrentDialog = false }
        )
    }

    if (showDeleteAllDialog) {
        ConfirmationDialog(
            title = stringResource(R.string.ui_delete_all_presets),
            message = stringResource(R.string.ui_are_you_sure_you_want_to_delete_all_presets_this_cannot_be_undone),
            onConfirm = onDeleteAllPresets,
            onDismiss = { showDeleteAllDialog = false }
        )
    }
}

@Composable
private fun RowScope.PresetActionButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.weight(1f),
        colors = surfaceButtonColors(),
        contentPadding = PaddingValues(horizontal = SettingsDimensions.presetActionHorizontalPadding)
    ) {
        Text(text, fontSize = UiTextStyles.Settings.actionLabelSize, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun DialogConfirmText() {
    Text(stringResource(R.string.ui_ok), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
}

@Composable
private fun DialogCancelText() {
    Text(stringResource(R.string.ui_cancel), color = Color.LightGray)
}

/** OK confirms and dismisses; Cancel or outside taps only dismiss. */
@Composable
private fun ConfirmationDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = Color.White) },
        text = { Text(message, color = Color.White) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) {
                DialogConfirmText()
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { DialogCancelText() }
        },
        containerColor = Color.DarkGray
    )
}
