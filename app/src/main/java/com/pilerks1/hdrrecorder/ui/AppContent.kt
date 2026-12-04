package com.pilerks1.hdrrecorder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilerks1.hdrrecorder.R
import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReporter
import com.pilerks1.hdrrecorder.ui.camera.CameraRoute
import com.pilerks1.hdrrecorder.ui.camera.CameraRuntime
import com.pilerks1.hdrrecorder.ui.compatibility.CompatibilityScreen
import com.pilerks1.hdrrecorder.ui.compatibility.CompatibilityViewModel
import com.pilerks1.hdrrecorder.ui.diagnostics.ErrorReportingHost

/** Navigation destinations; an enum is saveable across configuration changes without Parcelize. */
private enum class AppScreen { Camera, Compatibility }

/** Root navigation and diagnostics presentation; permissions remain activity-owned. */
@Composable
internal fun AppContent(
    cameraRuntime: CameraRuntime,
    hasPermissions: Boolean,
    compatibilityViewModel: CompatibilityViewModel,
    reporter: ErrorReporter
) {
    var currentScreen by rememberSaveable { mutableStateOf(AppScreen.Camera) }
    // Diagnostics history visibility is screen state, shared by every screen that opens it.
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    // In-app back buttons return to settings when settings opened the screen; system back still returns to the camera.
    var diagnosticsFromSettings by rememberSaveable { mutableStateOf(false) }
    var reopenSettings by rememberSaveable { mutableStateOf(false) }
    val openDiagnostics = { showDiagnostics = true }
    val closeDiagnostics = { showDiagnostics = false; diagnosticsFromSettings = false }
    LaunchedEffect(currentScreen, cameraRuntime) {
        if (currentScreen == AppScreen.Compatibility && cameraRuntime.usesCameraHardware) {
            compatibilityViewModel.initialize()
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (hasPermissions) {
            when (currentScreen) {
                AppScreen.Camera -> CameraRoute(
                    cameraRuntime = cameraRuntime,
                    onNavigateToCompatibility = {
                        currentScreen = AppScreen.Compatibility
                    },
                    onShowDiagnostics = { diagnosticsFromSettings = true; openDiagnostics() },
                    openSettings = reopenSettings,
                    onSettingsOpened = { reopenSettings = false }
                )
                AppScreen.Compatibility -> CompatibilityRoute(
                    viewModel = compatibilityViewModel,
                    onNavigateBack = { currentScreen = AppScreen.Camera },
                    onNavigateUp = { reopenSettings = true; currentScreen = AppScreen.Camera },
                    onShowDiagnostics = openDiagnostics,
                    hardwareEnabled = cameraRuntime.usesCameraHardware
                )
            }
        } else {
            PermissionRequiredScreen(onShowDiagnostics = openDiagnostics)
        }
        ErrorReportingHost(
            reporter = reporter,
            showHistory = showDiagnostics,
            onShowHistoryChange = { if (it) openDiagnostics() else closeDiagnostics() },
            onNavigateUp = { reopenSettings = diagnosticsFromSettings; closeDiagnostics() }
        )
    }
}

/** Collects scan progress here so its updates recompose only the compatibility screen. */
@Composable
private fun CompatibilityRoute(
    viewModel: CompatibilityViewModel,
    onNavigateBack: () -> Unit,
    onNavigateUp: () -> Unit,
    onShowDiagnostics: () -> Unit,
    hardwareEnabled: Boolean
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CompatibilityScreen(
        state = state,
        onNavigateBack = onNavigateBack,
        onNavigateUp = onNavigateUp,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        onShowDiagnostics = onShowDiagnostics,
        hardwareEnabled = hardwareEnabled
    )
}

@Composable
private fun PermissionRequiredScreen(onShowDiagnostics: () -> Unit) {
    // Show a message until permissions are granted
    Surface(Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.ui_please_grant_camera_and_audio_permissions_to_use_the_app))
                TextButton(onClick = onShowDiagnostics) {
                    Text(stringResource(R.string.diagnostics_title))
                }
            }
        }
    }
}
