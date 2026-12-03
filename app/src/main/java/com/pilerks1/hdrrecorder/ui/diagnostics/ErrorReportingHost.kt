package com.pilerks1.hdrrecorder.ui.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReportState
import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReporter
import com.pilerks1.hdrrecorder.data.diagnostics.IssueRecord
import com.pilerks1.hdrrecorder.data.diagnostics.IssueSeverity
import com.pilerks1.hdrrecorder.ui.style.DiagnosticsDimensions
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The only owner of error dialogs and warning/info Toasts across all app screens. */
@Composable
fun ErrorReportingHost(reporter: ErrorReporter, showHistory: Boolean, onShowHistoryChange: (Boolean) -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(background = Color.Black, primary = Color.White,
        onBackground = Color.White, onSurface = Color.White, onSurfaceVariant = Color.White)) {
        ErrorReportingContent(reporter, showHistory, onShowHistoryChange)
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ErrorReportingContent(
    reporter: ErrorReporter,
    showHistory: Boolean,
    onShowHistoryChange: (Boolean) -> Unit
) {
    // Collection is STARTED-scoped, so issues raised while stopped surface on return.
    val state by reporter.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    var selectedId by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    val toasts = state.pendingIssues().filter { it.code.severity != IssueSeverity.ERROR }
    LaunchedEffect(toasts, reporter, context, resources) {
        toasts.forEach { issue ->
            reporter.acknowledge(issue.id)
            Toast.makeText(context, resources.getString(issue.code.message), Toast.LENGTH_LONG).show()
        }
    }

    if (showHistory) {
        BackHandler { onShowHistoryChange(false) }
        Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(stringResource(R.string.diagnostics_title)) },
                        navigationIcon = {
                            IconButton(onClick = { onShowHistoryChange(false) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.diagnostics_back))
                            }
                        },
                        actions = {
                            TextButton(onClick = reporter::clearHistory) { Text(stringResource(R.string.diagnostics_clear)) }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black,
                            titleContentColor = Color.White, navigationIconContentColor = Color.White,
                            actionIconContentColor = Color.White)
                    )
                }, containerColor = Color.Black, contentColor = Color.White
            ) { padding ->
                Column(Modifier.padding(padding).fillMaxSize().padding(DiagnosticsDimensions.screenPadding)) {
                    if (!state.persistenceAvailable) Text(stringResource(R.string.diagnostics_memory_only))
                    if (state.history.isEmpty()) Text(stringResource(R.string.diagnostics_empty), Modifier.padding(top = DiagnosticsDimensions.emptyTopPadding))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(DiagnosticsDimensions.historyGap), modifier = Modifier.weight(1f)) {
                        items(state.history, key = { it.id }) { issue ->
                            OutlinedCard(onClick = { selectedId = issue.id; expanded = false }, modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.outlinedCardColors(containerColor = Color.Black, contentColor = Color.White)) {
                                Column(Modifier.padding(DiagnosticsDimensions.recordPadding)) {
                                    Text(stringResource(issue.code.message))
                                    reporter.settingsSummary(issue)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    Text(timestampFormatter.format(Instant.ofEpochMilli(issue.timestamp)), style = MaterialTheme.typography.bodySmall)
                                    Text(stringResource(R.string.diagnostics_occurrences, issue.occurrences), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val selected = state.history.firstOrNull { it.id == selectedId }
    val pending = if (showHistory || selected != null) null else state.pendingIssues()
        .firstOrNull { it.code.severity == IssueSeverity.ERROR }
    val issue = selected ?: pending
    if (issue != null) {
        val dismiss = {
            reporter.acknowledge(issue.id)
            selectedId = null
            expanded = false
        }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.diagnostics_issue)) },
            text = {
                Column(Modifier.heightIn(max = DiagnosticsDimensions.detailsMaxHeight).verticalScroll(rememberScrollState())) {
                    Text(stringResource(issue.code.message))
                    reporter.settingsSummary(issue)?.let { Text(it, Modifier.padding(top = DiagnosticsDimensions.settingsTopPadding)) }
                    TextButton(onClick = { expanded = !expanded }) { Text(stringResource(R.string.diagnostics_details)) }
                    if (expanded) SelectionContainer { Text(reporter.export(issue), style = MaterialTheme.typography.bodySmall) }
                    if (!showHistory) TextButton(onClick = { dismiss(); onShowHistoryChange(true) }) {
                        Text(stringResource(R.string.diagnostics_title))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                        ClipData.newPlainText(resources.getString(R.string.diagnostics_title), reporter.export(issue))
                    )
                }) {
                    Text(stringResource(R.string.diagnostics_copy))
                }
            },
            confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.diagnostics_dismiss)) } }
        )
    }
}

private fun ErrorReportState.pendingIssues(): List<IssueRecord> =
    pending.mapNotNull { id -> history.firstOrNull { it.id == id } }

// Matches the previous java.text default (medium) date-time style.
private val timestampFormatter: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
