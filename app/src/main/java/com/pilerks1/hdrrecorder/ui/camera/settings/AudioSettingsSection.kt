package com.pilerks1.hdrrecorder.ui.camera.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pilerks1.hdrrecorder.R

@Composable
fun AudioSettingsSection(codec: String?, codecs: List<String>, onCodecChange: (String?) -> Unit,
    bitrate: String, onBitrateChange: (String) -> Unit) {
    SectionTitle(stringResource(R.string.ui_audio))
    CodecRow(stringResource(R.string.ui_audio_codec), codec, codecs, onCodecChange)
    RecordingBitrateRow(stringResource(R.string.ui_bitrate_kbps), bitrate, onBitrateChange, audio = true)
}
