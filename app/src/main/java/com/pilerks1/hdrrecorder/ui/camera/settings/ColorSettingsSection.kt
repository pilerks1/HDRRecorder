package com.pilerks1.hdrrecorder.ui.camera.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.VideoColorOption
import com.pilerks1.hdrrecorder.camera.model.VideoEncoding
import com.pilerks1.hdrrecorder.ui.ChoiceRow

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
