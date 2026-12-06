package com.pilerks1.hdrrecorder.ui.camera.settings

import android.os.Build
import android.util.Range
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.PreviewDynamicRange
import com.pilerks1.hdrrecorder.camera.model.PreviewOptions
import com.pilerks1.hdrrecorder.camera.model.PreviewSettings
import com.pilerks1.hdrrecorder.camera.model.formatFpsRange
import com.pilerks1.hdrrecorder.ui.ChoiceRow
import com.pilerks1.hdrrecorder.ui.style.SettingsDimensions

@Composable
fun PreviewSettingsSection(
    settings: PreviewSettings,
    options: PreviewOptions,
    onFrameRateChange: (Range<Int>?) -> Unit,
    onDynamicRangeChange: (PreviewDynamicRange?) -> Unit,
    isRespectDisplayCutoutsEnabled: Boolean,
    onRespectDisplayCutoutsChange: (Boolean) -> Unit,
    isForceDisplaySdrEnabled: Boolean,
    onForceDisplaySdrChange: (Boolean) -> Unit,
    useDynamicColor: Boolean,
    onUseDynamicColorChange: (Boolean) -> Unit
) {
    SectionTitle(stringResource(R.string.ui_preview))

    fun frameRateLabel(range: Range<Int>): String = "${formatFpsRange(range.lower, range.upper)} FPS"

    ChoiceRow(
        label = stringResource(R.string.ui_frame_rate),
        value = settings.frameRate?.let(::frameRateLabel) ?: "Auto",
        choices = listOf(null to "Auto") + options.frameRates.map { it to frameRateLabel(it) },
        onSelect = onFrameRateChange
    )
    Spacer(Modifier.height(SettingsDimensions.controlSpacing))
    ChoiceRow(
        label = stringResource(R.string.ui_dynamic_range),
        value = settings.dynamicRange?.displayName ?: "Auto",
        choices = listOf(null to "Auto") + options.dynamicRanges.map { it to it.displayName },
        onSelect = onDynamicRangeChange
    )

    Spacer(Modifier.height(SettingsDimensions.sectionSpacing))
    HdrSettingsSwitchRow(
        label = stringResource(R.string.ui_respect_display_cutouts),
        description = stringResource(R.string.ui_keeps_the_preview_and_camera_controls_clear_of_notches_and_camera_hole),
        checked = isRespectDisplayCutoutsEnabled,
        onCheckedChange = onRespectDisplayCutoutsChange
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        Spacer(Modifier.height(SettingsDimensions.sectionSpacing))
        HdrSettingsSwitchRow(
            label = stringResource(R.string.ui_force_display_sdr),
            description = stringResource(R.string.ui_limits_hdr_headroom_android_15),
            checked = isForceDisplaySdrEnabled,
            onCheckedChange = onForceDisplaySdrChange
        )
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Spacer(Modifier.height(SettingsDimensions.sectionSpacing))
        HdrSettingsSwitchRow(
            label = stringResource(R.string.ui_dynamic_color),
            description = stringResource(R.string.ui_use_colors_from_your_wallpaper),
            checked = useDynamicColor,
            onCheckedChange = onUseDynamicColorChange
        )
    }
}
