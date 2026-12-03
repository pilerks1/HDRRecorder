package com.pilerks1.hdrrecorder.camera.model

import android.hardware.camera2.CaptureRequest

enum class GammaMode(val camera2Value: Int, val displayName: String) {
    AUTO(-1, "Auto"),
    CONTRAST_CURVE(CaptureRequest.TONEMAP_MODE_CONTRAST_CURVE, "Contrast Curve"),
    FAST(CaptureRequest.TONEMAP_MODE_FAST, "Fast"),
    HIGH_QUALITY(CaptureRequest.TONEMAP_MODE_HIGH_QUALITY, "High Quality"),
    GAMMA_VALUE(CaptureRequest.TONEMAP_MODE_GAMMA_VALUE, "Gamma Value"),
    PRESET_CURVE(CaptureRequest.TONEMAP_MODE_PRESET_CURVE, "Preset Curve")
}

enum class GammaPreset(val camera2Value: Int, val displayName: String) {
    SRGB(CaptureRequest.TONEMAP_PRESET_CURVE_SRGB, "sRGB"),
    REC709(CaptureRequest.TONEMAP_PRESET_CURVE_REC709, "Rec.709")
}

data class GammaSettings(
    val mode: GammaMode = GammaMode.AUTO,
    val value: Float = 2.2f,
    val curve: GammaCurve = GammaCurve.HLG,
    val preset: GammaPreset = GammaPreset.SRGB
) {
    init {
        require(value.isFinite() && value > 0f) { "Gamma must be a finite positive number" }
    }

    /** The mode to apply; Auto (null) when unset or not supported by the bound camera. */
    fun supportedMode(modes: List<GammaMode>): GammaMode? = mode.takeIf { it != GammaMode.AUTO && it in modes }
}

/** Stable gamma-curve identifiers for UI state and persisted presets. */
enum class GammaCurve(override val storageId: String, val displayName: String) : StorageIdentified {
    HLG("hlg", "HLG"),
    PQ("pq", "PQ"),
    CUSTOM("custom", "Custom")
}
