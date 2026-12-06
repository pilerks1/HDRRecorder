package com.pilerks1.hdrrecorder.ui.camera.stats

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import com.pilerks1.hdrrecorder.camera.model.formatBitrateMbps
import com.pilerks1.hdrrecorder.camera.model.formatDataSize
import com.pilerks1.hdrrecorder.data.telemetry.StatsSnapshot
import com.pilerks1.hdrrecorder.data.telemetry.ThermalForecast
import com.pilerks1.hdrrecorder.data.telemetry.ThermalStatus
import com.pilerks1.hdrrecorder.ui.style.AppColors
import com.pilerks1.hdrrecorder.ui.style.StatsTypography
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

internal data class StatRowModel(
    val label: String,
    val value: String,
    val ceilingValues: List<String>,
    val valueColor: Color = Color.Unspecified // Unspecified renders in the theme's onSurface.
)

internal data class StatBlockModel(
    val title: String,
    val rows: List<StatRowModel>
)

internal data class StatBlockMetrics(
    val naturalWidth: Int,
    val minimumWidth: Int,
    val labelWidth: Int,
    val spaceWidth: Int,
    val actualValueWidths: List<Int>
)

/**
 * Titles, labels, and ceiling values never change, so their widths are measured once per
 * typography. Only the current values are measured on each update. One instance belongs to one
 * [TextMeasurer], which is itself recreated when density or fonts change. [endPaddingPx] is added
 * to each block's natural width so small glyph-width differences never clip or wrap a value.
 */
internal class StatsMetricsCache(private val textMeasurer: TextMeasurer, private val endPaddingPx: Int) {
    private val static = HashMap<StatsTypography, List<StatBlockMetrics>>()
    private val lineHeights = HashMap<StatsTypography, Int>()

    fun metrics(blocks: List<StatBlockModel>, typography: StatsTypography): List<StatBlockMetrics> {
        val fixed = static.getOrPut(typography) { measureStatic(blocks, typography) }
        return blocks.mapIndexed { index, block ->
            fixed[index].copy(actualValueWidths = block.rows.map { width(it.value, typography.valueStyle) })
        }
    }

    /** Every stats line is single-line text at the same fixed line height. */
    fun lineHeight(typography: StatsTypography): Int = lineHeights.getOrPut(typography) {
        textMeasurer.measure("0", style = typography.valueStyle, maxLines = 1).size.height
    }

    fun wrappedValueHeight(value: String, typography: StatsTypography, maxWidth: Int): Int =
        textMeasurer.measure(value, style = typography.valueStyle,
            constraints = Constraints(maxWidth = maxWidth.coerceAtLeast(0))).size.height

    private fun width(text: String, style: TextStyle): Int =
        textMeasurer.measure(text, style = style, maxLines = 1).size.width

    private fun measureStatic(blocks: List<StatBlockModel>, typography: StatsTypography): List<StatBlockMetrics> {
        val spaceWidth = width(" ", typography.labelStyle)
        return blocks.map { block ->
            val labelWidth = block.rows.maxOf { width("${it.label}:", typography.labelStyle) }
            val ceilingWidths = block.rows.map { row -> row.ceilingValues.maxOf { width(it, typography.valueStyle) } }
            val headerWidth = width(block.title, typography.headerStyle)
            StatBlockMetrics(
                naturalWidth = maxOf(headerWidth, ceilingWidths.maxOf { labelWidth + spaceWidth + it }) + endPaddingPx,
                minimumWidth = maxOf(headerWidth, labelWidth),
                labelWidth = labelWidth,
                spaceWidth = spaceWidth,
                actualValueWidths = emptyList()
            )
        }
    }
}

internal fun allocateWrappedWidths(
    metrics: List<StatBlockMetrics>,
    availableWidth: Int
): List<Int> {
    val minimumTotal = metrics.sumOf { it.minimumWidth }
    if (minimumTotal >= availableWidth) {
        return proportionalWidths(metrics.map { it.minimumWidth }, availableWidth)
    }

    val remaining = availableWidth - minimumTotal
    val demands = metrics.map { (it.naturalWidth - it.minimumWidth).coerceAtLeast(0) }
    val demandTotal = demands.sum()
    if (demandTotal == 0) return metrics.map { it.minimumWidth }

    val widths = metrics.indices.map { index ->
        metrics[index].minimumWidth + remaining * demands[index] / demandTotal
    }.toMutableList()
    widths[widths.lastIndex] += availableWidth - widths.sum()
    return widths
}

private fun proportionalWidths(requested: List<Int>, availableWidth: Int): List<Int> {
    val requestedTotal = requested.sum().coerceAtLeast(1)
    val widths = requested.map { availableWidth * it / requestedTotal }.toMutableList()
    widths[widths.lastIndex] += availableWidth - widths.sum()
    return widths
}

internal fun statsBlocks(snapshot: StatsSnapshot, isRecording: Boolean): List<StatBlockModel> = listOf(
    StatBlockModel(
        title = "VIDEO",
        rows = listOf(
            StatRowModel(
                "SS",
                if (snapshot.shutterSpeed > 0) formatShutter(snapshot.shutterSpeed) else "N/A",
                shutterCeilingValues
            ),
            StatRowModel("ISO", "${snapshot.iso.coerceAtMost(MAX_ISO)}", isoCeilingValues),
            StatRowModel(
                "FPS",
                if (isRecording) "${snapshot.effectiveFps.coerceAtMost(MAX_FPS)}" else "N/A",
                fpsCeilingValues
            ),
            StatRowModel(
                "DROP",
                // Retained after recording ends; reset only when the next recording starts.
                if (snapshot.canMeasureDroppedFrames) "${snapshot.droppedFrames.coerceAtMost(MAX_DROPPED_FRAMES)}" else "N/A",
                dropCeilingValues
            )
        )
    ),
    StatBlockModel(
        title = "STORAGE",
        rows = listOf(
            StatRowModel(
                "FREE",
                snapshot.storageAvailableBytes?.let(::formatStatsDataSize) ?: "N/A",
                dataSizeCeilingValues
            ),
            StatRowModel(
                "TIME",
                snapshot.storageRemainingSeconds?.let(::formatRemainingTime) ?: "N/A",
                timeCeilingValues
            ),
            StatRowModel(
                "BIT",
                if (isRecording) formatBitrateMbps(snapshot.actualBitrateMbps.coerceAtMost(MAX_BITRATE_MBPS)) else "N/A",
                bitrateCeilingValues
            ),
            StatRowModel(
                "SIZE",
                formatStatsDataSize(snapshot.displayedFileSizeWrittenBytes),
                dataSizeCeilingValues
            )
        )
    ),
    StatBlockModel(
        title = "THERMAL",
        rows = listOf(
            StatRowModel(
                "STATE",
                snapshot.thermalStatus.toStatsLabel(),
                thermalCeilingValues,
                getThermalColorByStatus(snapshot.thermalStatus)
            ),
            StatRowModel(
                "IN 60s",
                snapshot.thermalForecast.toDisplayText(),
                forecastCeilingValues,
                getThermalForecastColor(snapshot.thermalForecast)
            ),
            StatRowModel(
                "NET",
                formatPowerWatts(snapshot.netPowerWatts),
                powerCeilingValues
            )
        )
    )
)

// Each clamp's own text is reserved, so a clamped value always fits its block.
private val shutterCeilingValues = listOf("N/A", "1/${MAX_SHUTTER_DENOMINATOR}s")
private val isoCeilingValues = listOf("N/A", "$MAX_ISO")
private val fpsCeilingValues = listOf("N/A", "$MAX_FPS")
private val dropCeilingValues = listOf("N/A", "$MAX_DROPPED_FRAMES")
private val timeCeilingValues = listOf("N/A", "0 Min", "999 Min", "1.00 Hr", "$MAX_REMAINING_HOURS Hr")
private val thermalCeilingValues = listOf("N/A") + ThermalStatus.entries.map { it.toStatsLabel() }
private val forecastCeilingValues = thermalCeilingValues + formatHeadroom(MAX_HEADROOM)
private val powerCeilingValues = listOf("0.0 W", "-9.9 W", "-$MAX_POWER_WATTS W")

// Every unit's widest form is reserved because unit letters differ in width.
private val dataSizeCeilingValues = listOf(
    "N/A",
    "0.00 MB",
    "999 MB",
    "1.00 GB",
    "999 GB",
    "1.00 TB",
    formatStatsDataSize(MAX_DATA_SIZE_BYTES)
)

private val bitrateCeilingValues = listOf(
    "N/A",
    "0.00 Mbps",
    "999 Mbps",
    "1.00 Gbps",
    formatBitrateMbps(MAX_BITRATE_MBPS)
)

private fun ThermalStatus.toStatsLabel(): String = when (this) {
    ThermalStatus.CRITICAL -> "CRIT"
    ThermalStatus.EMERGENCY -> "EMER"
    ThermalStatus.SHUTDOWN -> "SHUT"
    ThermalStatus.UNKNOWN -> "UNKN"
    else -> label
}

private fun getThermalColorByStatus(status: ThermalStatus): Color = when (status) {
    ThermalStatus.NONE -> Color.Unspecified
    ThermalStatus.LIGHT -> AppColors.Status.warning
    ThermalStatus.MODERATE -> AppColors.Status.elevated
    else -> AppColors.Status.critical
}

private fun getThermalForecastColor(forecast: ThermalForecast): Color = when (forecast) {
    ThermalForecast.Unavailable -> Color.Unspecified
    is ThermalForecast.Status -> getThermalColorByStatus(forecast.status)
    is ThermalForecast.Headroom -> when {
        forecast.value >= 1.0f -> AppColors.Status.critical
        forecast.value >= 0.85f -> AppColors.Status.elevated
        forecast.value >= 0.75f -> AppColors.Status.warning
        else -> Color.Unspecified
    }
}

private fun ThermalForecast.toDisplayText(): String = when (this) {
    ThermalForecast.Unavailable -> "N/A"
    is ThermalForecast.Status -> status.toStatsLabel()
    is ThermalForecast.Headroom -> formatHeadroom(value)
}

private fun formatHeadroom(value: Float): String = "%.2f".format(Locale.US, value.coerceAtMost(MAX_HEADROOM))

private fun formatShutter(shutterSpeed: Double): String =
    "1/${shutterSpeed.roundToInt().coerceIn(1, MAX_SHUTTER_DENOMINATOR)}s"

/** Clamps before formatting, so values below the cap keep the shared rounding rules. */
private fun formatStatsDataSize(bytes: Long): String = formatDataSize(bytes.coerceAtMost(MAX_DATA_SIZE_BYTES))

private fun formatRemainingTime(seconds: Long): String = when {
    seconds <= 0L -> "0 Min"
    seconds < 3_600L -> "${round(seconds / 60.0).toInt()} Min"
    else -> "${round(seconds / 3_600.0).toInt().coerceAtMost(MAX_REMAINING_HOURS)} Hr"
}

/** Two significant figures (one decimal below 10 W), clamped to ±[MAX_POWER_WATTS]. */
private fun formatPowerWatts(watts: Double): String {
    val clamped = watts.coerceIn(-MAX_POWER_WATTS.toDouble(), MAX_POWER_WATTS.toDouble())
    val tenths = (clamped * 10.0).roundToInt()
    return if (abs(tenths) < 100) "%.1f W".format(Locale.US, tenths / 10.0) else "${clamped.roundToInt()} W"
}

private const val MAX_SHUTTER_DENOMINATOR = 99_999
private const val MAX_ISO = 99_999
private const val MAX_FPS = 999
private const val MAX_DROPPED_FRAMES = 99_999
private const val MAX_DATA_SIZE_BYTES = 99_900_000_000_000L // 99.9 TB
private const val MAX_REMAINING_HOURS = 999
private const val MAX_BITRATE_MBPS = 999_000.0 // 999 Gbps
private const val MAX_HEADROOM = 99.99f
private const val MAX_POWER_WATTS = 99
