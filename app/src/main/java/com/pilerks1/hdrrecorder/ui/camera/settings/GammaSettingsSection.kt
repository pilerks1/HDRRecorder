package com.pilerks1.hdrrecorder.ui.camera.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.GammaCurve
import com.pilerks1.hdrrecorder.camera.model.GammaMode
import com.pilerks1.hdrrecorder.camera.model.GammaPreset
import com.pilerks1.hdrrecorder.camera.model.GammaSettings
import com.pilerks1.hdrrecorder.ui.ChoiceRow
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.SliderScale
import com.pilerks1.hdrrecorder.ui.camera.controls.slider.logarithmicScale
import com.pilerks1.hdrrecorder.ui.style.SettingsDimensions
import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun GammaSettingsSection(settings: GammaSettings, modes: List<GammaMode>, onChange: (GammaSettings) -> Unit) {
    SectionTitle(stringResource(R.string.ui_gamma))
    val mode = settings.supportedMode(modes) ?: GammaMode.AUTO
    ChoiceRow(
        label = stringResource(R.string.ui_mode),
        value = mode.displayName,
        choices = modes.map { it to it.displayName },
        onSelect = { onChange(settings.copy(mode = it)) },
        enabled = modes.isNotEmpty()
    )
    val activeSettings = settings.copy(mode = mode)
    when (mode) {
        GammaMode.GAMMA_VALUE -> {
            Spacer(Modifier.height(SettingsDimensions.smallGap))
            GammaValueRow(settings.value) { onChange(activeSettings.copy(value = it)) }
        }
        GammaMode.CONTRAST_CURVE -> {
            Spacer(Modifier.height(SettingsDimensions.smallGap))
            ChoiceRow(
                label = stringResource(R.string.ui_gamma_curve),
                value = settings.curve.displayName,
                choices = GammaCurve.entries.map { it to it.displayName },
                onSelect = { curve ->
                    // A new curve starts at its own grey default.
                    if (curve != settings.curve) {
                        onChange(activeSettings.copy(curve = curve, aeGreyPoint = curve.defaultAeGreyPoint))
                    }
                }
            )
            ContrastCurveControls(activeSettings, onChange)
        }
        GammaMode.PRESET_CURVE -> {
            Spacer(Modifier.height(SettingsDimensions.smallGap))
            ChoiceRow(
                label = stringResource(R.string.ui_preset_curve),
                value = settings.preset.displayName,
                choices = GammaPreset.entries.map { it to it.displayName },
                onSelect = { onChange(activeSettings.copy(preset = it)) }
            )
        }
        GammaMode.AUTO, GammaMode.FAST, GammaMode.HIGH_QUALITY -> Unit
    }
}

/** Log-scale sliders; values are rounded (3 significant figures / whole nits) and kept in range. */
private val aeGreyScale = logarithmicScale(
    lower = GammaSettings.AE_GREY_RANGE.start.toDouble(),
    upper = GammaSettings.AE_GREY_RANGE.endInclusive.toDouble(),
    reference = GammaSettings.AE_GREY_RANGE.start.toDouble(),
    decode = { BigDecimal(it).round(MathContext(3)).toFloat().coerceIn(GammaSettings.AE_GREY_RANGE) },
    encode = Float::toDouble,
    format = ::formatPercent
)

/** Drags within this slider fraction of a detent snap to it (about ±4.4% on both sliders, e.g. 4.57%–4.98%). */
private const val DETENT_PROGRESS = 0.011f

/** BT.2408 reference white, VESA DisplayHDR 400/600, and common mastering peaks up to the PQ ceiling. */
private val MAX_BRIGHTNESS_DETENTS = listOf(203, 400, 600, 1000, 2000, 4000, 10_000)

private val maxBrightnessScale = logarithmicScale(
    lower = GammaSettings.MAX_BRIGHTNESS_RANGE.first.toDouble(),
    upper = GammaSettings.MAX_BRIGHTNESS_RANGE.last.toDouble(),
    reference = GammaSettings.MAX_BRIGHTNESS_RANGE.first.toDouble(),
    decode = { it.roundToInt().coerceIn(GammaSettings.MAX_BRIGHTNESS_RANGE) },
    encode = Int::toDouble,
    format = Int::toString
)

/** Grey point as a percentage with 3 significant figures, e.g. 4.77, 12.3, 1.00. */
private fun formatPercent(fraction: Float): String = String.format(Locale.ROOT, "%.3g", fraction * 100f)

/** The nearest detent within [DETENT_PROGRESS] of [progress], otherwise the slider value. */
private fun <T : Any> SliderScale<T>.snappedValue(progress: Float, detents: List<T>): T =
    detents.minBy { abs(progress - progress(it)) }
        .takeIf { abs(progress - progress(it)) < DETENT_PROGRESS } ?: value(progress)

@Composable
private fun ContrastCurveControls(settings: GammaSettings, onChange: (GammaSettings) -> Unit) {
    val isPq = settings.curve == GammaCurve.PQ
    val defaultGrey = settings.curve.defaultAeGreyPoint
    Spacer(Modifier.height(SettingsDimensions.smallGap))
    HdrSettingsSliderRow(
        label = stringResource(R.string.ui_ae_grey_point),
        valueText = stringResource(R.string.ui_percent_format, formatPercent(settings.aeGreyPoint)),
        progress = aeGreyScale.progress(settings.aeGreyPoint),
        onProgressChange = {
            onChange(settings.copy(aeGreyPoint = aeGreyScale.snappedValue(it, listOf(defaultGrey))))
        }
    )
    if (isPq) {
        Spacer(Modifier.height(SettingsDimensions.smallGap))
        HdrSettingsSliderRow(
            label = stringResource(R.string.ui_max_brightness),
            valueText = stringResource(R.string.ui_nits_format, settings.maxBrightnessNits.toString()),
            progress = maxBrightnessScale.progress(settings.maxBrightnessNits),
            onProgressChange = {
                onChange(settings.copy(maxBrightnessNits = maxBrightnessScale.snappedValue(it, MAX_BRIGHTNESS_DETENTS)))
            }
        )
    }
    Spacer(Modifier.height(SettingsDimensions.smallGap))
    HdrSettingsSwitchRow(
        label = stringResource(R.string.ui_skew_tonemap_points),
        description = stringResource(R.string.ui_skew_tonemap_points_description),
        checked = settings.isSkewTonemapPointsEnabled,
        onCheckedChange = { onChange(settings.copy(isSkewTonemapPointsEnabled = it)) }
    )
    if (isPq) {
        Spacer(Modifier.height(SettingsDimensions.smallGap))
        HdrSettingsSwitchRow(
            label = stringResource(R.string.ui_use_bt2390),
            description = stringResource(R.string.ui_use_bt2390_description),
            checked = settings.isBt2390Enabled,
            onCheckedChange = { onChange(settings.copy(isBt2390Enabled = it)) }
        )
    }
}

private fun validGamma(text: String): Float? = text.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }

/**
 * The text is a local draft so it can be cleared or hold intermediate input such as "0.".
 * Only valid drafts update the setting; an invalid draft reverts to the setting on focus loss.
 */
@Composable
private fun GammaValueRow(value: Float, onChange: (Float) -> Unit) {
    val focusManager = LocalFocusManager.current
    var text by remember { mutableStateOf(value.toString()) }
    LaunchedEffect(value) {
        if (validGamma(text) != value) text = value.toString()
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.ui_gamma_value), modifier = Modifier.weight(1f))
        OutlinedTextField(
            value = text,
            onValueChange = { input ->
                if (input.all { it.isDigit() || it == '.' }) {
                    text = input
                    validGamma(input)?.let(onChange)
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End),
            singleLine = true,
            modifier = Modifier
                .width(SettingsDimensions.inputWidth)
                .onFocusChanged { if (!it.isFocused && validGamma(text) == null) text = value.toString() }
        )
    }
}
