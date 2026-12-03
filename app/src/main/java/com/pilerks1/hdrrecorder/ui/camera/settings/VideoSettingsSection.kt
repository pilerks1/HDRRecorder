package com.pilerks1.hdrrecorder.ui.camera.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.ui.style.SettingsDimensions

@Composable
fun VideoSettingsSection(
    videoCodec: String?,
    videoCodecs: List<String>,
    onVideoCodecChange: (String?) -> Unit,
    compatibleVideoCodecs: Set<String?>,
    bitrate: String,
    onBitrateChange: (String) -> Unit,
    isStabilizationEnabled: Boolean,
    onStabilizationChange: (Boolean) -> Unit
) {
    SectionTitle(stringResource(R.string.ui_video))

    CodecRow(stringResource(R.string.ui_video_codec), videoCodec, videoCodecs, onVideoCodecChange,
        isCompatible = { it in compatibleVideoCodecs })
    RecordingBitrateRow(stringResource(R.string.ui_bitrate_mbps), bitrate, onBitrateChange)
    Spacer(modifier = Modifier.height(SettingsDimensions.smallGap))

    HdrSettingsSwitchRow(
        label = stringResource(R.string.ui_stabilization),
        checked = isStabilizationEnabled,
        onCheckedChange = onStabilizationChange
    )
}
