package com.pilerks1.hdrrecorder.camera.camerax

import android.util.Range
import androidx.camera.core.AspectRatio
import androidx.camera.core.Preview
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import com.pilerks1.hdrrecorder.camera.model.CaptureConfiguration
import com.pilerks1.hdrrecorder.camera.model.RecordingAspectRatio
import com.pilerks1.hdrrecorder.camera.model.Resolution

/** Builds unbound use cases shared by recording and capability queries. */
object CameraXSessionFactory {
    /** Preview stabilization is requested only where CameraX reports support (API 33+). */
    fun preview(config: CaptureConfiguration, rotation: Int, isStabilizationSupported: Boolean): Preview =
        CameraXPreviewConfiguration.build(
            config.previewSettings, rotation, config.isStabilizationEnabled && isStabilizationSupported
        )

    /** The Recorder keeps CameraX's default executor, separate from capture-result processing. */
    fun video(config: CaptureConfiguration, rotation: Int): VideoCapture<Recorder> {
        val recorder = CameraXRecordingConfiguration.configure(
            Recorder.Builder()
                .setQualitySelector(QualitySelector.from(config.resolution.toCameraXQuality()))
                .setAspectRatio(config.aspectRatio.cameraXValue),
            config
        ).build()
        return VideoCapture.Builder(recorder)
            .setVideoStabilizationEnabled(config.isStabilizationEnabled)
            .setTargetRotation(rotation)
            .setDynamicRange(CameraXRecordingConfiguration.dynamicRange(config))
            .apply {
                if (!config.isManualFps) setTargetFrameRate(Range(config.fps, config.fps))
            }.build()
    }
}

/** The only translation between the app's resolution enum and CameraX's Quality type. */
fun Resolution.toCameraXQuality(): Quality = when (this) {
    Resolution.FHD -> Quality.FHD
    Resolution.QHD -> Quality.QHD
    Resolution.UHD -> Quality.UHD
    Resolution.HIGHEST -> Quality.HIGHEST
}

internal val RecordingAspectRatio.cameraXValue: Int
    get() = when (this) {
        RecordingAspectRatio.FOUR_THREE -> AspectRatio.RATIO_4_3
        RecordingAspectRatio.SIXTEEN_NINE -> AspectRatio.RATIO_16_9
    }
