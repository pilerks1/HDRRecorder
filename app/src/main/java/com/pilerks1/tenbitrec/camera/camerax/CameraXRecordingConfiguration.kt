package com.pilerks1.tenbitrec.camera.camerax

import android.media.MediaFormat
import androidx.annotation.OptIn
import androidx.camera.core.CameraInfo
import androidx.camera.core.DynamicRange
import androidx.camera.video.ExperimentalMimeTypeApi
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapabilities
import com.pilerks1.tenbitrec.camera.model.Bitrate
import com.pilerks1.tenbitrec.camera.model.CaptureConfiguration
import com.pilerks1.tenbitrec.camera.model.RecordingOptions
import com.pilerks1.tenbitrec.camera.model.Resolution
import com.pilerks1.tenbitrec.camera.model.VideoColorOption
import com.pilerks1.tenbitrec.camera.model.VideoEncoding
import com.pilerks1.tenbitrec.camera.model.formatFpsRange

/**
 * CameraX capability discovery and recording configuration share the same encoding mapping.
 * The object-level opt-in keeps CameraX's experimental MIME-type queries in this one place.
 */
@OptIn(ExperimentalMimeTypeApi::class)
object CameraXRecordingConfiguration {
    fun supportedVideoMimeTypes(): List<String> = Recorder.getSupportedVideoMimeTypes().distinct()

    fun supportedAudioMimeTypes(): List<String> = Recorder.getSupportedAudioMimeTypes().distinct()

    fun queryOptions(cameraInfo: CameraInfo): RecordingOptions {
        val video = supportedVideoMimeTypes()
        val audio = supportedAudioMimeTypes()
        val colors = (listOf<String?>(null) + video).associateWith { mime ->
            colors(videoCapabilities(cameraInfo, mime))
        }
        // Every device codec is listed; codecs without colors on this camera are grayed, not hidden.
        return RecordingOptions(
            video,
            audio,
            colors.filterValues { it.isNotEmpty() }
        )
    }

    /** Null [mimeType] selects CameraX's automatic codec. */
    fun videoCapabilities(cameraInfo: CameraInfo, mimeType: String?): VideoCapabilities? =
        if (mimeType == null) Recorder.getVideoCapabilities(cameraInfo)
        else Recorder.getVideoCapabilities(cameraInfo, mimeType)

    fun colors(capabilities: VideoCapabilities?): List<VideoColorOption> {
        val reported = capabilities?.supportedDynamicRanges.orEmpty().mapNotNull { range ->
            VideoEncoding.entries.firstOrNull { encodingValue(it) == range.encoding }
                ?.let { VideoColorOption(range.bitDepth, it) }
        }.filter { it.bitDepth == 8 || it.bitDepth == 10 }.distinct()
        return reported + reported.map { VideoColorOption(it.bitDepth, VideoEncoding.UNSPECIFIED) }.distinct()
    }

    fun dynamicRange(config: CaptureConfiguration): DynamicRange = when (config.bitDepth) {
        8 -> DynamicRange(encodingValue(config.encoding), DynamicRange.BIT_DEPTH_8_BIT)
        10 -> DynamicRange(encodingValue(config.encoding), DynamicRange.BIT_DEPTH_10_BIT)
        else -> error("Unsupported bit depth: ${config.bitDepth}")
    }

    fun isResolutionSupported(caps: VideoCapabilities, config: CaptureConfiguration): Boolean {
        val range = dynamicRange(config)
        val quality = config.resolution.toCameraXQuality()
        return if (config.resolution == Resolution.HIGHEST || config.encoding == VideoEncoding.UNSPECIFIED)
            caps.isQualitySupported(quality, range) else quality in caps.getSupportedQualities(range)
    }

    fun diagnosticContext(config: CaptureConfiguration): Map<String, String> = mapOf(
        "resolution" to config.resolution.name,
        "fps" to (config.manualFpsRange?.let { formatFpsRange(it.lower, it.upper) } ?: config.fps.toString()),
        "encoding" to config.encoding.displayName,
        "bitDepth" to config.bitDepth.toString(),
        "videoCodec" to (config.videoCodec ?: "Auto"),
        "stabilization" to config.isStabilizationEnabled.toString()
    )

    /**
     * Mirrors CameraX's container choice (DynamicRangeFormatComboRegistry, CameraX 1.7): WebM only
     * when a WebM combination matches the requested codecs, which exists for SDR (VP8/VP9) and
     * HDR10 (VP9) with Vorbis/Opus or Auto audio. Everything else, including Auto video with Auto
     * audio, is MP4. Fallback: Unspecified 8-bit is treated as SDR, and Unspecified 10-bit as an
     * HDR range without WebM, because CameraX resolves that range only when binding.
     */
    fun usesWebm(config: CaptureConfiguration): Boolean {
        if (config.videoCodec == null && config.audioCodec == null) return false
        val webmVideo = when {
            config.encoding == VideoEncoding.SDR ||
                (config.encoding == VideoEncoding.UNSPECIFIED && config.bitDepth == 8) ->
                setOf(MediaFormat.MIMETYPE_VIDEO_VP8, MediaFormat.MIMETYPE_VIDEO_VP9)
            config.encoding == VideoEncoding.HDR10 -> setOf(MediaFormat.MIMETYPE_VIDEO_VP9)
            else -> return false
        }
        return (config.videoCodec == null || config.videoCodec in webmVideo) &&
            (config.audioCodec == null ||
                config.audioCodec in setOf(MediaFormat.MIMETYPE_AUDIO_VORBIS, MediaFormat.MIMETYPE_AUDIO_OPUS))
    }

    fun configure(builder: Recorder.Builder, config: CaptureConfiguration): Recorder.Builder = builder.apply {
        config.videoCodec?.let(::setVideoMimeType)
        config.audioCodec?.let(::setAudioMimeType)
        Bitrate.parse(config.bitrate)?.let { setTargetVideoEncodingBitRate(it * 1_000_000) }
        Bitrate.parseAudio(config.audioBitrate)?.let { setTargetAudioEncodingBitRate(it * 1_000) }
    }

    private fun encodingValue(encoding: VideoEncoding): Int = when (encoding) {
        VideoEncoding.SDR -> DynamicRange.ENCODING_SDR
        VideoEncoding.HLG -> DynamicRange.ENCODING_HLG
        VideoEncoding.HDR10 -> DynamicRange.ENCODING_HDR10
        VideoEncoding.HDR10_PLUS -> DynamicRange.ENCODING_HDR10_PLUS
        VideoEncoding.DOLBY_VISION -> DynamicRange.ENCODING_DOLBY_VISION
        VideoEncoding.UNSPECIFIED -> DynamicRange.ENCODING_UNSPECIFIED
    }
}
