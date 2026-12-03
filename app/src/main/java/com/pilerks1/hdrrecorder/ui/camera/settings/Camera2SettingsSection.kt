package com.pilerks1.hdrrecorder.ui.camera.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.Camera2Control
import com.pilerks1.hdrrecorder.camera.model.Camera2ModeCapabilities
import com.pilerks1.hdrrecorder.camera.model.Camera2ModeOverride
import com.pilerks1.hdrrecorder.camera.model.Camera2Settings
import com.pilerks1.hdrrecorder.camera.model.modeName
import com.pilerks1.hdrrecorder.ui.ChoiceDropdown
import com.pilerks1.hdrrecorder.ui.style.SettingsDimensions
import com.pilerks1.hdrrecorder.ui.style.UiTextStyles
import com.pilerks1.hdrrecorder.ui.style.disabledContent

@Composable
fun Camera2SettingsSection(
    settings: Camera2Settings,
    capabilities: Camera2ModeCapabilities?,
    isManualFocus: Boolean,
    onOverrideEnabledChange: (Camera2Control, Boolean) -> Unit,
    onModeChange: (Camera2Control, Int) -> Unit,
    isExtendManualRangesEnabled: Boolean,
    onExtendManualRangesChange: (Boolean) -> Unit,
    isWaitToLockAeEnabled: Boolean,
    onWaitToLockAeChange: (Boolean) -> Unit
) {
    SectionTitle(stringResource(R.string.ui_camera2))
    val modes = capabilities?.modes.orEmpty()
    Camera2Control.entries.forEach { control ->
        Spacer(Modifier.height(SettingsDimensions.controlSpacing))
        Camera2ModeRow(
            control = control,
            value = settings[control],
            modes = modes[control].orEmpty(),
            enabled = control != Camera2Control.CONTROL_AF_MODE || !isManualFocus,
            onEnabledChange = { onOverrideEnabledChange(control, it) },
            onModeChange = { onModeChange(control, it) }
        )
    }
    Spacer(Modifier.height(SettingsDimensions.sectionSpacing))
    HdrSettingsSwitchRow(
        label = stringResource(R.string.ui_extend_manual_ranges),
        description = stringResource(R.string.ui_accept_larger_ranges_for_manual_ss_and_iso),
        checked = isExtendManualRangesEnabled,
        onCheckedChange = onExtendManualRangesChange
    )
    Spacer(modifier = Modifier.height(SettingsDimensions.sectionSpacing))
    HdrSettingsSwitchRow(
        label = stringResource(R.string.ui_wait_to_lock_ae),
        description = stringResource(R.string.ui_read_manual_for_further_info),
        checked = isWaitToLockAeEnabled,
        onCheckedChange = onWaitToLockAeChange
    )
}

@Composable
private fun Camera2ModeRow(
    control: Camera2Control,
    value: Camera2ModeOverride,
    modes: List<Int>,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onModeChange: (Int) -> Unit
) {
    val available = enabled && modes.isNotEmpty()
    val dropdownEnabled = available && value.enabled
    val title = control.title
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.rowGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = UiTextStyles.Settings.rowTitleSize, color = if (available) Color.Unspecified else MaterialTheme.colorScheme.disabledContent)
            control.description?.let {
                Text(it, fontSize = UiTextStyles.Settings.descriptionSize, lineHeight = UiTextStyles.Settings.descriptionLineHeight, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = value.enabled,
            onCheckedChange = onEnabledChange,
            enabled = available,
            modifier = Modifier.semantics { contentDescription = "$title override" }
        )
        ChoiceDropdown(
            value = value.mode?.let(control::modeName) ?: "—",
            choices = modes.map { it to control.modeName(it) },
            onSelect = onModeChange,
            modifier = Modifier.semantics { contentDescription = "$title mode" },
            enabled = dropdownEnabled
        )
    }
}

private val Camera2Control.description: String?
    get() = when (this) {
        Camera2Control.COLOR_CORRECTION_ABERRATION_MODE -> "Reduces colored fringes around edges"
        Camera2Control.CONTROL_AF_MODE -> "Autofocus behavior; manual focus takes priority"
        Camera2Control.DISTORTION_CORRECTION_MODE -> "Corrects lens distortion"
        Camera2Control.EDGE_MODE -> "Adjusts sharpening"
        Camera2Control.HOT_PIXEL_MODE -> "Corrects defective sensor pixels"
        Camera2Control.NOISE_REDUCTION_MODE -> null
        Camera2Control.SHADING_MODE -> "Corrects brightness falloff toward image corners"
    }
