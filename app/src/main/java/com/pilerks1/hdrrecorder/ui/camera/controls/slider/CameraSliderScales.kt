package com.pilerks1.hdrrecorder.ui.camera.controls.slider

import android.util.Range
import android.util.Rational
import com.pilerks1.hdrrecorder.camera.model.CameraZoomState
import com.pilerks1.hdrrecorder.camera.model.NANOS_PER_SECOND
import com.pilerks1.hdrrecorder.camera.model.UNITY_POST_RAW_SENSITIVITY_BOOST
import com.pilerks1.hdrrecorder.camera.model.formatShutterNanos
import com.pilerks1.hdrrecorder.camera.model.trimmedDecimal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object CameraSliderScales {
    private const val MAX_ISO_LIVE_LABEL = "99999"
    /** Live readout shown while a value is unavailable. */
    const val UNAVAILABLE_LABEL = "—"

    fun formatZoomFactor(ratio: Float): String = ratio.toDouble().trimmedDecimal(2) + "x"

    fun zoom(state: CameraZoomState): SliderScale<Float> = logarithmicScale(
        lower = state.minRatio.toDouble(),
        upper = state.maxRatio.toDouble(),
        reference = 1.0,
        decode = Double::toFloat,
        encode = Float::toDouble,
        format = { String.format(Locale.US, "%.2fx", it) },
        tickFormat = ::formatZoomFactor,
        markers = state.shortcuts.map { it.zoomRatio },
        extraLabels = listOf(UNAVAILABLE_LABEL)
    )

    // Each builder takes the camera's reported range; callers build no slider when it is missing.

    fun iso(range: Range<Int>): SliderScale<Int> = logarithmicScale(
        lower = range.lower.coerceAtLeast(1).toDouble(),
        upper = range.upper.coerceAtLeast(range.lower.coerceAtLeast(1)).toDouble(),
        reference = 100.0,
        decode = { it.roundToInt() },
        encode = Int::toDouble,
        format = Int::toString,
        extraLabels = listOf(MAX_ISO_LIVE_LABEL)
    )

    fun shutter(range: Range<Long>): SliderScale<Long> = logarithmicScale(
        lower = range.lower.coerceAtLeast(1L).toDouble(),
        upper = range.upper.coerceAtLeast(range.lower.coerceAtLeast(1L)).toDouble(),
        reference = NANOS_PER_SECOND.toDouble(),
        decode = { it.roundToLong() },
        encode = Long::toDouble,
        format = ::formatShutterNanos
    )

    fun exposureCompensation(range: Range<Int>, step: Rational): SliderScale<Int> = linearScale(
        lower = range.lower.toDouble(),
        upper = range.upper.coerceAtLeast(range.lower).toDouble(),
        interval = 1.0,
        decode = { it.roundToInt() },
        encode = Int::toDouble,
        format = { formatEv(it, step.numerator, step.denominator) }
    )

    fun focus(minimumDistanceDiopters: Float): SliderScale<Float> {
        val upper = minimumDistanceDiopters.coerceAtLeast(0f)
        return linearScale(
            lower = 0.0,
            upper = if (upper > 0f) 1.0 else 0.0,
            interval = 0.05,
            decode = { (it * upper).toFloat() },
            encode = { if (upper > 0f) it.toDouble() / upper else 0.0 },
            format = { value ->
                val normalized = if (upper > 0f) value / upper else 0f
                if (normalized <= 0.01f) "INF" else String.format(Locale.US, "%.2f", normalized)
            }
        )
    }

    fun whiteBalance(range: Range<Int>): SliderScale<Int> = linearScale(
        range.lower.toDouble(), range.upper.coerceAtLeast(range.lower).toDouble(), 250.0,
        decode = { it.roundToInt() }, encode = Int::toDouble, format = Int::toString
    )

    fun tint(): SliderScale<Int> = linearScale(
        -50.0, 50.0, 5.0,
        decode = { it.roundToInt() },
        encode = Int::toDouble,
        format = { if (it > 0) "+$it" else it.toString() }
    )

    fun postRawSensitivity(range: Range<Int>): SliderScale<Int> = logarithmicScale(
        range.lower.toDouble(), range.upper.coerceAtLeast(range.lower).toDouble(),
        reference = UNITY_POST_RAW_SENSITIVITY_BOOST.toDouble(),
        decode = { it.roundToInt() }, encode = Int::toDouble,
        format = { String.format(Locale.US, "%.2fx", it.toDouble() / UNITY_POST_RAW_SENSITIVITY_BOOST) }
    )

    /**
     * Camera2 reports the step as a Rational, whose denominator is never negative; a zero
     * denominator cannot reach here because an unusable step disables the EV slider.
     */
    private fun formatEv(index: Int, stepNumerator: Int, stepDenominator: Int): String {
        val ev = index.toDouble() * stepNumerator / stepDenominator
        val formatted = String.format(Locale.US, "%.${evDecimalPlaces(stepNumerator, stepDenominator)}f", abs(ev))
        return when {
            ev > 0.0 -> "+$formatted"
            ev < 0.0 -> "-$formatted"
            else -> formatted
        }
    }

    private fun evDecimalPlaces(stepNumerator: Int, stepDenominator: Int): Int {
        val numeratorMagnitude = abs(stepNumerator.toLong())
        if (numeratorMagnitude == 0L) return 1
        var decimalPlaces = 1
        var decimalScale = 10L
        while (numeratorMagnitude * decimalScale < stepDenominator) {
            decimalPlaces++
            decimalScale *= 10L
        }
        return decimalPlaces
    }
}
