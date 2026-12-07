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

/**
 * [aeGreyPoint] is where AE places 18% grey in the linear tonemap input (fraction of sensor clip).
 * [maxBrightnessNits] and [isBt2390Enabled] apply to PQ only.
 */
data class GammaSettings(
    val mode: GammaMode = GammaMode.AUTO,
    val value: Float = 2.2f,
    val curve: GammaCurve = GammaCurve.HLG,
    val preset: GammaPreset = GammaPreset.SRGB,
    val aeGreyPoint: Float = curve.defaultAeGreyPoint,
    val maxBrightnessNits: Int = DEFAULT_MAX_BRIGHTNESS_NITS,
    val isSkewTonemapPointsEnabled: Boolean = false,
    val isBt2390Enabled: Boolean = true
) {
    init {
        require(value.isFinite() && value > 0f) { "Gamma must be a finite positive number" }
        require(aeGreyPoint in AE_GREY_RANGE) { "AE grey point out of range" }
        require(maxBrightnessNits in MAX_BRIGHTNESS_RANGE) { "Max brightness out of range" }
    }

    /** The mode to apply; Auto (null) when unset or not supported by the bound camera. */
    fun supportedMode(modes: List<GammaMode>): GammaMode? = mode.takeIf { it != GammaMode.AUTO && it in modes }

    companion object {
        const val DEFAULT_MAX_BRIGHTNESS_NITS = 1000
        /** 0.7% maps sensor clip to the 10,000-nit PQ peak; 36% puts sensor clip 1 stop below diffuse white. */
        val AE_GREY_RANGE = 0.007f..0.36f
        val MAX_BRIGHTNESS_RANGE = 203..10_000
    }
}

/**
 * Stable gamma-curve identifiers for UI state and persisted presets, in display order.
 * [defaultAeGreyPoint] maps sensor clip exactly to the curve's peak (PQ at 1000 nits).
 */
enum class GammaCurve(
    override val storageId: String,
    val displayName: String,
    val defaultAeGreyPoint: Float
) : StorageIdentified {
    BT709("bt709", "BT.709", 0.18f),
    /** BT.2408 18% grey in the HLG scene domain: sensor clip maps to HLG E = 1. */
    HLG("hlg", "HLG", 0.04769326f),
    PQ("pq", "PQ", 0.04769326f),
    /** 0.18 / 12.0, where Apple Log reaches 1.0. */
    APPLE_LOG("apple_log", "Apple Log", 0.015f)
}
