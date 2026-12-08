package com.pilerks1.tenbitrec.camera.model

/** The authoritative bitrate rules: video in Mbps, audio in kbps; empty text means Auto. */
object Bitrate {
    /** Highest whole Mbps whose bps value fits the Int that CameraX and MediaCodec accept. */
    const val MAX_MBPS = Int.MAX_VALUE / 1_000_000

    /** Highest whole kbps whose bps value fits the Int that CameraX and MediaCodec accept. */
    const val MAX_AUDIO_KBPS = Int.MAX_VALUE / 1_000

    fun parse(value: String): Int? = value.toIntOrNull()?.takeIf { it in 1..MAX_MBPS }

    fun parseAudio(value: String): Int? = value.toIntOrNull()?.takeIf { it in 1..MAX_AUDIO_KBPS }

    /** Digits above [max]: the field keeps them while editing and replaces them with [max] when editing ends. */
    fun exceeds(value: String, max: Int): Boolean =
        value.isNotEmpty() && value.all { it.isDigit() } && (value.toIntOrNull() ?: Int.MAX_VALUE) > max

    fun isValid(value: String): Boolean = value.isEmpty() || parse(value) != null

    fun isValidAudio(value: String): Boolean = value.isEmpty() || parseAudio(value) != null
}

data class VideoColorOption(val bitDepth: Int, val encoding: VideoEncoding)

/**
 * All device video codecs; colors are only combinations reported by CameraX, plus Unspecified
 * for each reported depth. A codec without reported colors has no [colorsByVideoCodec] entry.
 */
data class RecordingOptions(
    val videoCodecs: List<String> = emptyList(),
    val audioCodecs: List<String> = emptyList(),
    val colorsByVideoCodec: Map<String?, List<VideoColorOption>> = emptyMap()
) {
    fun colors(videoCodec: String?): List<VideoColorOption> = colorsByVideoCodec[videoCodec].orEmpty()

    fun allColors(): List<VideoColorOption> = colorsByVideoCodec.values.flatten().distinct()
}

/** Stable encoding identifiers for UI state and persisted presets. */
enum class VideoEncoding(override val storageId: String, val displayName: String) : StorageIdentified {
    SDR("sdr", "SDR"),
    HLG("hlg", "HLG"),
    HDR10("hdr10", "HDR10"),
    HDR10_PLUS("hdr10_plus", "HDR10+"),
    DOLBY_VISION("dolby_vision", "DV"),
    UNSPECIFIED("unspecified", "Unspecified")
}
