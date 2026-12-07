package com.pilerks1.hdrrecorder.ui.compatibility

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.camera.model.RecordingAspectRatio
import com.pilerks1.hdrrecorder.camera.model.Resolution
import com.pilerks1.hdrrecorder.data.compatibility.CompatibilityConfiguration
import com.pilerks1.hdrrecorder.data.compatibility.CompatibilityReport
import com.pilerks1.hdrrecorder.data.compatibility.CompatibilityStatus
import com.pilerks1.hdrrecorder.data.compatibility.CompatibilityTable
import com.pilerks1.hdrrecorder.ui.ChoiceRow
import com.pilerks1.hdrrecorder.ui.camera.SystemUiManagement
import com.pilerks1.hdrrecorder.ui.style.AppColors
import com.pilerks1.hdrrecorder.ui.style.CompatibilityDimensions
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun CompatibilityScreen(
    state: CompatibilityUiState,
    onNavigateBack: () -> Unit,
    onNavigateUp: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onShowDiagnostics: () -> Unit,
    hardwareEnabled: Boolean = true
) {
    SystemUiManagement()
    BackHandler { onNavigateBack() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.ui_device_compatibility)) }, navigationIcon = {
                IconButton(onClick = onNavigateUp) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.ui_back))
                }
            }, actions = {
                if (hardwareEnabled && state.ready) TextButton(onClick = onRefresh) { Text(stringResource(R.string.ui_refresh)) }
            })
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                !hardwareEnabled -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.ui_not_reported)) }
                state.failed -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    TextButton(onClick = onShowDiagnostics) { Text(stringResource(R.string.diagnostics_open)) }
                    Button(onClick = onRetry) { Text(stringResource(R.string.ui_retry)) }
                }
                state.loading || state.scanning -> Column(Modifier.fillMaxSize().padding(CompatibilityDimensions.loadingPadding),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    val report = state.report
                    Text(stringResource(if (report == null) R.string.ui_capabilities else R.string.ui_combinations))
                    Spacer(Modifier.height(CompatibilityDimensions.loadingGap))
                    if (report == null) CircularProgressIndicator() else {
                        LinearProgressIndicator(progress = { report.combinations.size.toFloat() / report.total }, modifier = Modifier.fillMaxWidth())
                        Text("${report.combinations.size} / ${report.total}", Modifier.padding(top = CompatibilityDimensions.progressTopPadding))
                    }
                }
                state.report != null -> {
                    val report = state.report
                    Column(Modifier.padding(horizontal = CompatibilityDimensions.screenPadding, vertical = CompatibilityDimensions.summaryVerticalPadding)) {
                        Text(stringResource(R.string.ui_camera_report_status, report.cameraId,
                            stringResource(if (state.stale) R.string.ui_stale else R.string.ui_current)))
                        Text(timestampFormatter.format(Instant.ofEpochMilli(report.completedAt ?: report.startedAt)), style = MaterialTheme.typography.bodySmall)
                    }
                    PrimaryTabRow(selectedTabIndex = tab) {
                        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.ui_camerax)) })
                        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.ui_camera2)) })
                    }
                    if (tab == 0) CameraXReport(report) else LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(CompatibilityDimensions.screenPadding), verticalArrangement = Arrangement.spacedBy(CompatibilityDimensions.sectionGap)
                    ) { items(report.camera2) { ReportTable(it) } }
                }
            }
        }
    }
}

@Composable
private fun CameraXReport(report: CompatibilityReport) {
    var ratio by rememberSaveable { mutableStateOf(RecordingAspectRatio.FOUR_THREE.storageId) }
    var codec by rememberSaveable { mutableStateOf<String?>(null) }
    var stabilization by rememberSaveable { mutableStateOf(true) }
    var boost by rememberSaveable { mutableStateOf(false) }
    val index = remember(report) { report.combinations.associateBy { it.configuration } }
    val scanFps = CompatibilityConfiguration.SCAN_FPS
    val headers = listOf("Color") + scanFps.map { "$it FPS" }
    val widths = columnWidths(headers, report.colors.map { listOf(it.label) + scanFps.map { "✓" } })
    val scroll = rememberScrollState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(CompatibilityDimensions.screenPadding), verticalArrangement = Arrangement.spacedBy(CompatibilityDimensions.reportGap)) {
        item {
            Choice(stringResource(R.string.ui_aspect_ratio), ratio, RecordingAspectRatio.entries.map { it.storageId to it.displayLabel }) { ratio = it }
            Choice(stringResource(R.string.ui_video_codec), codec, listOf(null to "Auto") + report.videoCodecs.map { it to it }) { codec = it }
            Choice(stringResource(R.string.ui_stabilization), stabilization, listOf(false to "Off", true to "On")) { stabilization = it }
            Choice(stringResource(R.string.ui_ae_boost), boost, listOf(false to "Off", true to "On")) { boost = it }
            Text(stringResource(R.string.ui_preview_fps_auto), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.ui_preview_dynamic_range_auto), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(Modifier.horizontalScroll(scroll).background(MaterialTheme.colorScheme.surfaceVariant)) {
                headers.forEachIndexed { column, label -> Cell(label, widths[column]) }
            }
        }
        items(Resolution.entries, key = { it.storageId }) { resolution ->
            TableSection(resolution.qualityName, scroll) {
                report.colors.forEach { color -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Cell(color.label, widths[0])
                    for ((column, fps) in scanFps.withIndex()) {
                        val key = CompatibilityConfiguration(ratio, codec, stabilization, resolution.storageId,
                            color.encoding, color.depth, fps)
                        val combination = index[key]
                        val status = combination?.let { if (boost) it.boostStatus else it.status } ?: CompatibilityStatus.UNKNOWN
                        Box(Modifier.semantics { contentDescription = "$fps FPS · ${status.label}" }.cell(widths[column + 1], MaterialTheme.colorScheme.outlineVariant),
                            contentAlignment = Alignment.Center) {
                            Text(status.symbol, color = statusColor(status), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                } }
            }
        }
        items(report.cameraX) { ReportTable(it) }
    }
}

@Composable
private fun <T> Choice(label: String, value: T, choices: List<Pair<T, String>>, onSelect: (T) -> Unit) =
    ChoiceRow(label, choices.firstOrNull { it.first == value }?.second ?: "Auto", choices, onSelect)

@Composable
private fun ReportTable(table: CompatibilityTable) {
    val widths = columnWidths(table.columns, table.rows)
    TableSection(table.title, rememberScrollState()) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant).height(IntrinsicSize.Min)) {
            table.columns.forEachIndexed { index, column -> Cell(column, widths[index]) }
        }
        table.rows.forEach { row -> Row(Modifier.height(IntrinsicSize.Min)) {
            row.forEachIndexed { index, value -> Cell(value, widths[index]) }
        } }
    }
}

@Composable
private fun TableSection(title: String, scroll: ScrollState, rows: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = CompatibilityDimensions.tableTitleVerticalPadding))
        Column(Modifier.horizontalScroll(scroll), content = rows)
    }
}

@Composable
private fun Cell(value: String, width: Dp) {
    val status = statusByLabel[value]
    Box(Modifier.cell(width, MaterialTheme.colorScheme.outlineVariant)) {
        Text(cellText(value),
            color = status?.let { statusColor(it) } ?: Color.Unspecified, style = MaterialTheme.typography.bodySmall)
    }
}

private fun Modifier.cell(cellWidth: Dp, borderColor: Color): Modifier = width(cellWidth).fillMaxHeight()
    .heightIn(min = CompatibilityDimensions.cellMinHeight).border(CompatibilityDimensions.cellBorderWidth, borderColor)
    .padding(CompatibilityDimensions.cellPadding)

private val statusByLabel = CompatibilityStatus.entries.associateBy { it.label }

private fun cellText(value: String): String = statusByLabel[value]
    ?.let { "${it.symbol} ${it.label}" } ?: value

@Composable
private fun columnWidths(columns: List<String>, rows: List<List<String>>): List<Dp> {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.bodySmall
    return remember(columns, rows, measurer, density, style) {
        columns.indices.map { column ->
            val values = listOf(columns[column]) + rows.map { it[column] }
            val pixels = values.maxOf { value ->
                measurer.measure(AnnotatedString(cellText(value)), style = style, softWrap = false).size.width
            }
            (with(density) { pixels.toDp() } + CompatibilityDimensions.columnTextPadding).coerceAtMost(CompatibilityDimensions.columnMaxWidth)
        }
    }
}

@Composable
private fun statusColor(status: CompatibilityStatus): Color = when (status) {
    CompatibilityStatus.SUPPORTED -> AppColors.Status.good
    CompatibilityStatus.UNSUPPORTED -> AppColors.Status.critical
    CompatibilityStatus.CONDITIONAL -> AppColors.Status.elevated
    CompatibilityStatus.UNKNOWN, CompatibilityStatus.NOT_REPORTED -> MaterialTheme.colorScheme.onSurfaceVariant
}

private val timestampFormatter: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())
