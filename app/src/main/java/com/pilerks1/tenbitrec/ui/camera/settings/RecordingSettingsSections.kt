package com.pilerks1.tenbitrec.ui.camera.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.pilerks1.tenbitrec.R
import com.pilerks1.tenbitrec.camera.model.Bitrate
import com.pilerks1.tenbitrec.camera.model.VideoColorOption
import com.pilerks1.tenbitrec.camera.model.VideoEncoding
import com.pilerks1.tenbitrec.ui.ChoiceRow
import com.pilerks1.tenbitrec.ui.style.SettingsDimensions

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

@Composable
fun ColorSettingsSection(
    encoding: VideoEncoding,
    onEncodingChange: (VideoEncoding) -> Unit,
    bitDepth: Int,
    colors: List<VideoColorOption>,
    compatibleColors: List<VideoColorOption>,
    onBitDepthChange: (Int) -> Unit
) {
    SectionTitle(stringResource(R.string.ui_color))

    ChoiceRow(stringResource(R.string.ui_bit_depth), "$bitDepth-bit",
        colors.map { it.bitDepth }.distinct().sorted().map { it to "$it-bit" }, onBitDepthChange,
        isCompatible = { VideoColorOption(it, encoding) in compatibleColors })
    ChoiceRow(stringResource(R.string.ui_encoding), encoding.displayName,
        colors.map { it.encoding }.distinct().map { it to it.displayName }, onEncodingChange,
        isCompatible = { VideoColorOption(bitDepth, it) in compatibleColors })
}

@Composable
fun AudioSettingsSection(codec: String?, codecs: List<String>, onCodecChange: (String?) -> Unit,
    bitrate: String, onBitrateChange: (String) -> Unit) {
    SectionTitle(stringResource(R.string.ui_audio))
    CodecRow(stringResource(R.string.ui_audio_codec), codec, codecs, onCodecChange)
    RecordingBitrateRow(stringResource(R.string.ui_bitrate_kbps), bitrate, onBitrateChange, audio = true)
}

@Composable
fun CodecRow(label: String, selected: String?, codecs: List<String>, onSelect: (String?) -> Unit,
    isCompatible: (String?) -> Boolean = { true }) {
    ChoiceRow(label,
        selected ?: "Auto",
        listOf(null to "Auto") + codecs.map { it to it }, onSelect, isCompatible)
}

@Composable
fun RecordingBitrateRow(label: String, value: String, onChange: (String) -> Unit, audio: Boolean = false) {
    val focusManager = LocalFocusManager.current
    val max = if (audio) Bitrate.MAX_AUDIO_KBPS else Bitrate.MAX_MBPS
    // Holds an over-maximum entry until editing ends; every valid entry is applied immediately.
    var text by remember(value) { mutableStateOf(value) }
    Row(Modifier.fillMaxWidth().padding(vertical = SettingsDimensions.bitrateVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        OutlinedTextField(
            value = text,
            onValueChange = { input ->
                if (input.all { it.isDigit() } &&
                    (if (audio) Bitrate.isValidAudio(input) else Bitrate.isValid(input))) {
                    text = input
                    onChange(input)
                } else if (Bitrate.exceeds(input, max)) {
                    text = input
                }
            },
            placeholder = { Text(stringResource(R.string.ui_auto), color = MaterialTheme.colorScheme.onSurfaceVariant) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End),
            singleLine = true,
            // Done clears focus, so this also covers leaving the field any other way.
            modifier = Modifier.width(SettingsDimensions.inputWidth).onFocusChanged { focus ->
                if (!focus.isFocused && Bitrate.exceeds(text, max)) {
                    text = max.toString()
                    onChange(text)
                }
            }
        )
    }
}
