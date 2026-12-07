package com.pilerks1.hdrrecorder.camera.camera2

import android.hardware.camera2.params.TonemapCurve
import com.pilerks1.hdrrecorder.camera.model.GammaCurve
import com.pilerks1.hdrrecorder.camera.model.GammaSettings
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Scene-referred BT.709 / HLG / PQ / Apple Log contrast curves. The tonemap input is linear with 1.0 at sensor clip;
 * [GammaSettings.aeGreyPoint] says where AE put 18% grey, which anchors grey and diffuse white
 * to their BT.2408 signal levels. PQ adds a peak limit (BT.2390 EETF or hard clip).
 */
object TonemapCurves {

    private const val SCENE_GREY = 0.18
    /** BT.2408 18% grey in the HLG scene domain (diffuse white E = 0.26496 -> signal 0.75). */
    private const val HLG_GREY = 0.04769326
    /** BT.2408 PQ diffuse white. */
    private const val DIFFUSE_WHITE_NITS = 203.0
    /** BT.2100 reference OOTF gamma. */
    private const val OOTF_GAMMA = 1.2
    private const val PQ_PEAK_NITS = 10_000.0

    private const val BT709_LINEAR_LIMIT = 0.018
    private const val BT709_LINEAR_SLOPE = 4.5
    private const val BT709_ALPHA = 1.099
    private const val BT709_EXPONENT = 0.45

    // Apple Log Profile white paper (Sept 2023).
    private const val APPLE_LOG_R0 = -0.05641088
    private const val APPLE_LOG_RT = 0.01
    private const val APPLE_LOG_C = 47.28711236
    private const val APPLE_LOG_BETA = 0.00964052
    private const val APPLE_LOG_GAMMA = 0.08550479
    private const val APPLE_LOG_DELTA = 0.69336945

    private const val HLG_A = 0.17883277
    private const val HLG_B = 0.28466892
    private const val HLG_C = 0.55991073
    private const val PQ_M1 = 0.1593017578125
    private const val PQ_M2 = 78.84375
    private const val PQ_C1 = 0.8359375
    private const val PQ_C2 = 18.8515625
    private const val PQ_C3 = 18.6875

    /** Camera2 minimum for TONEMAP_MAX_CURVE_POINTS; used only if the key is unreported. */
    private const val FALLBACK_POINTS = 64
    /** Keeps a misreporting HAL from producing an oversized repeating request. */
    private const val MAX_POINTS = 1024
    /** Small input tilt keeps output-spaced points distinct where the curve is flat (clipped). */
    private const val SKEW_TILT = 0.01
    private const val BISECTION_STEPS = 40

    // One curve is live at a time; reusing the instance keeps request diffing cheap.
    @Volatile
    private var cached: Pair<Pair<GammaSettings, Int>, TonemapCurve>? = null

    fun curve(settings: GammaSettings, maxPoints: Int?): TonemapCurve {
        val key = settings to (maxPoints?.coerceIn(2, MAX_POINTS) ?: FALLBACK_POINTS)
        cached?.let { (cachedKey, curve) -> if (cachedKey == key) return curve }
        val points = sample(key.second, settings.isSkewTonemapPointsEnabled, transfer(settings))
        return TonemapCurve(points, points, points).also { cached = key to it }
    }

    private fun transfer(settings: GammaSettings): (Double) -> Double {
        val grey = settings.aeGreyPoint.toDouble()
        val sceneScale = SCENE_GREY / grey
        return when (settings.curve) {
            GammaCurve.BT709 -> ({ input -> bt709Oetf(sceneScale * input) })
            GammaCurve.HLG -> ({ input -> hlgOetf(input * HLG_GREY / grey) })
            GammaCurve.APPLE_LOG -> ({ input -> appleLog(sceneScale * input) })
            GammaCurve.PQ -> {
                val peak = pqEncode(settings.maxBrightnessNits.toDouble())
                // PQ is monotonic, so clipping the signal equals clipping nits.
                val limit: (Double) -> Double = if (settings.isBt2390Enabled) {
                    bt2390Eetf(pqEncode(ootf(sceneScale)), peak)
                } else {
                    { signal -> min(signal, peak) }
                }
                ({ input -> limit(pqEncode(ootf(sceneScale * input))) })
            }
        }
    }

    /** Scene light relative to diffuse white -> display nits. */
    private fun ootf(scene: Double): Double = DIFFUSE_WHITE_NITS * scene.pow(OOTF_GAMMA)

    /** BT.709 OETF; SDR clips at diffuse white. */
    private fun bt709Oetf(scene: Double): Double {
        val l = scene.coerceIn(0.0, 1.0)
        return if (l < BT709_LINEAR_LIMIT) BT709_LINEAR_SLOPE * l
        else BT709_ALPHA * l.pow(BT709_EXPONENT) - (BT709_ALPHA - 1.0)
    }

    /** Apple Log; black is 0.1505, not 0, and must stay that way for the inverse transform. */
    private fun appleLog(scene: Double): Double = if (scene < APPLE_LOG_RT) {
        val offset = scene - APPLE_LOG_R0
        APPLE_LOG_C * offset * offset
    } else APPLE_LOG_GAMMA * log2(scene + APPLE_LOG_BETA) + APPLE_LOG_DELTA

    private fun hlgOetf(scene: Double): Double {
        val e = scene.coerceIn(0.0, 1.0)
        return if (e <= 1.0 / 12.0) sqrt(3.0 * e) else HLG_A * ln(12.0 * e - HLG_B) + HLG_C
    }

    /** ST 2084 inverse EOTF; zero is pinned because the formula gives c1^m2 there. */
    private fun pqEncode(nits: Double): Double {
        if (nits <= 0.0) return 0.0
        val y = (nits / PQ_PEAK_NITS).coerceAtMost(1.0).pow(PQ_M1)
        return ((PQ_C1 + PQ_C2 * y) / (1.0 + PQ_C3 * y)).pow(PQ_M2)
    }

    /** BT.2390 EETF in the PQ domain, black = 0 (the black-lift step is a no-op). */
    private fun bt2390Eetf(sourcePeak: Double, targetPeak: Double): (Double) -> Double {
        val maxLum = targetPeak / sourcePeak
        val kneeStart = 1.5 * maxLum - 0.5
        return { signal ->
            val e1 = signal / sourcePeak
            val e2 = if (kneeStart >= 1.0 || e1 < kneeStart) e1 else {
                val t = (e1 - kneeStart) / (1.0 - kneeStart)
                val t2 = t * t
                val t3 = t2 * t
                (2 * t3 - 3 * t2 + 1) * kneeStart + (t3 - 2 * t2 + t) * (1 - kneeStart) + (-2 * t3 + 3 * t2) * maxLum
            }
            e2 * sourcePeak
        }
    }

    /** Interleaved (Pin, Pout) pairs; Pin always starts at 0 and ends at 1. */
    private fun sample(count: Int, outputSpaced: Boolean, transfer: (Double) -> Double): FloatArray {
        val inputs = if (outputSpaced) outputSpacedInputs(count, transfer)
        else DoubleArray(count) { it.toDouble() / (count - 1) }
        inputs[0] = 0.0
        inputs[count - 1] = 1.0
        val points = FloatArray(count * 2)
        inputs.forEachIndexed { i, input ->
            points[i * 2] = input.toFloat()
            points[i * 2 + 1] = transfer(input).coerceIn(0.0, 1.0).toFloat()
        }
        return points
    }

    /**
     * Inverts f(p) + tilt·p at evenly spaced outputs between f(0) and the top, so each segment spans
     * an equal output step. Spanning from f(0) keeps curves with a raised black (Apple Log) distinct.
     */
    private fun outputSpacedInputs(count: Int, transfer: (Double) -> Double): DoubleArray {
        val bottom = transfer(0.0)
        val tilt = SKEW_TILT * (transfer(1.0) - bottom)
        val tilted = { input: Double -> transfer(input) + tilt * input }
        val span = tilted(1.0) - bottom
        var searchStart = 0.0
        return DoubleArray(count) { i ->
            val target = bottom + span * i / (count - 1)
            var low = searchStart
            var high = 1.0
            repeat(BISECTION_STEPS) {
                val mid = (low + high) / 2
                if (tilted(mid) < target) low = mid else high = mid
            }
            searchStart = low
            high
        }
    }
}
