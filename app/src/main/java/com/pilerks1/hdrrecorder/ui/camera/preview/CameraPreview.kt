package com.pilerks1.hdrrecorder.ui.camera.preview

import android.os.SystemClock
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.MeteringPoint
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.SurfaceRequest
import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pilerks1.hdrrecorder.camera.model.CameraZoomState
import com.pilerks1.hdrrecorder.camera.model.MeteringAnchor
import com.pilerks1.hdrrecorder.camera.model.MeteringMode
import com.pilerks1.hdrrecorder.camera.model.NANOS_PER_SECOND
import com.pilerks1.hdrrecorder.camera.model.RegionalMeteringState
import com.pilerks1.hdrrecorder.ui.camera.layout.LayoutRect
import com.pilerks1.hdrrecorder.ui.camera.state.CameraUiEvent
import com.pilerks1.hdrrecorder.ui.style.AppColors
import com.pilerks1.hdrrecorder.ui.style.CameraDimensions
import com.pilerks1.hdrrecorder.ui.style.UiTextStyles
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map

/**
 * Camera preview composable. Layout and capture rotation are owned outside this component.
 */
@Composable
fun CameraPreview(
    surfaceRequest: SurfaceRequest?,
    recordingDurationNanos: StateFlow<Long>,
    isRecording: Boolean,
    expandedPanelBounds: LayoutRect?,
    zoomState: CameraZoomState,
    meteringState: RegionalMeteringState,
    onEvent: (CameraUiEvent) -> Unit,
    placeholderLabel: String?,
    modifier: Modifier = Modifier
) {
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    val coordinateTransformer = remember { MutableCoordinateTransformer() }
    val currentZoom by rememberUpdatedState(zoomState)
    val currentMetering by rememberUpdatedState(meteringState)
    val currentOnEvent by rememberUpdatedState(onEvent)
    val currentSurfaceRequest by rememberUpdatedState(surfaceRequest)
    val currentExcludedBounds by rememberUpdatedState(expandedPanelBounds)

    // Use a lambda: local function references compare equal across recompositions and can
    // retain the initial null SurfaceRequest inside rememberUpdatedState.
    val currentPointAt by rememberUpdatedState<(MeteringAnchor) -> MeteringPoint?> { anchor ->
        val request = surfaceRequest
        if (request == null || previewSize.width == 0 || previewSize.height == 0) {
            null
        } else {
            val surfaceOffset = with(coordinateTransformer) {
                Offset(anchor.x * previewSize.width, anchor.y * previewSize.height).transform()
            }
            if (!surfaceOffset.x.isFinite() || !surfaceOffset.y.isFinite()) {
                null
            } else {
                SurfaceOrientedMeteringPointFactory(
                    request.resolution.width.toFloat(), request.resolution.height.toFloat()
                ).createPoint(surfaceOffset.x, surfaceOffset.y)
            }
        }
    }

    DisposableEffect(surfaceRequest, previewSize, meteringState.generation) {
        val generation = meteringState.generation
        onDispose { currentOnEvent(CameraUiEvent.CancelMetering(generation)) }
    }

    LaunchedEffect(surfaceRequest, meteringState.generation, meteringState.requestId, meteringState.mode) {
        if (meteringState.mode != MeteringMode.PERSISTENT) return@LaunchedEffect
        var lastRemap = SystemClock.elapsedRealtime()
        snapshotFlow { currentZoom.ratio }.drop(1).collectLatest {
            delay((lastRemap + 500L - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            val active = currentMetering
            val point = active.anchor?.let(currentPointAt) ?: return@collectLatest
            currentOnEvent(CameraUiEvent.RemapMetering(point, active.generation, active.requestId))
            lastRemap = SystemClock.elapsedRealtime()
        }
    }

    // Viewfinder container: its selected aspect ratio is assigned by the root slot layout.
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { previewSize = it }
            // Stable key: changing state is read through updated references, so metering and
            // panel updates never restart a gesture in progress.
            .pointerInput(Unit) {
                fun start(offset: Offset, mode: MeteringMode) {
                    if (currentSurfaceRequest == null || size.width == 0 || size.height == 0) return
                    val anchor = MeteringAnchor(
                        (offset.x / size.width).coerceIn(0f, 1f),
                        (offset.y / size.height).coerceIn(0f, 1f)
                    )
                    val point = currentPointAt(anchor) ?: return
                    currentOnEvent(CameraUiEvent.StartMetering(point, anchor, mode, currentMetering.generation))
                }
                detectPreviewGestures(
                    excludedBounds = { currentExcludedBounds },
                    zoomRatio = { currentZoom.ratio },
                    zoomLimits = { currentZoom.minRatio..currentZoom.maxRatio },
                    onZoom = { if (currentZoom.isReady) currentOnEvent(CameraUiEvent.SetZoomRatio(it)) },
                    onTap = { offset ->
                        if (currentMetering.mode == MeteringMode.PERSISTENT) {
                            currentOnEvent(CameraUiEvent.CancelMetering(currentMetering.generation))
                        } else start(offset, MeteringMode.TEMPORARY)
                    },
                    onHold = { start(it, MeteringMode.PERSISTENT) }
                )
            }
    ) {
        if (surfaceRequest != null) {
            CameraXViewfinder(
                surfaceRequest = surfaceRequest,
                coordinateTransformer = coordinateTransformer,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // The labelled testbed placeholder is gray so the preview bounds stand out.
                    .background(if (placeholderLabel != null) AppColors.Control.placeholder else AppColors.Control.scrim),
                contentAlignment = Alignment.Center
            ) {
                placeholderLabel?.let { label ->
                    Text(
                        text = label,
                        color = Color.Yellow,
                        fontSize = UiTextStyles.Camera.zoomReadoutSize,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(AppColors.Control.scrim.copy(alpha = 0.75f))
                            .padding(horizontal = CameraDimensions.zoomHorizontalPadding, vertical = CameraDimensions.zoomVerticalPadding)
                    )
                }
            }
        }

        meteringState.anchor?.let { anchor ->
            val x = anchor.x * previewSize.width
            val y = anchor.y * previewSize.height
            val rings = if (meteringState.mode == MeteringMode.PERSISTENT) listOf(CameraDimensions.meteringOuterRingSize, CameraDimensions.meteringInnerRingSize) else listOf(CameraDimensions.meteringOuterRingSize)
            rings.forEach { diameter ->
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            val radius = (diameter / 2).toPx()
                            IntOffset((x - radius).roundToInt(), (y - radius).roundToInt())
                        }
                        .size(diameter)
                        .border(CameraDimensions.meteringStrokeWidth, AppColors.Control.content, CircleShape)
                )
            }
        }

        RecordingTimer(
            durationNanos = recordingDurationNanos,
            isRecording = isRecording,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

/** Collects the duration here so each tick recomposes only the timer. */
@Composable
private fun RecordingTimer(durationNanos: StateFlow<Long>, isRecording: Boolean, modifier: Modifier) {
    val wholeSeconds = remember(durationNanos) {
        durationNanos.map { it / NANOS_PER_SECOND }.distinctUntilChanged()
    }
    val initialSeconds = remember(durationNanos) { durationNanos.value / NANOS_PER_SECOND }
    val seconds by wholeSeconds.collectAsStateWithLifecycle(initialValue = initialSeconds)
    // Hardware duration is still sampled at the existing cadence; only visible changes recompose.
    if (!isRecording && seconds <= 0L) return
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    val timeString = if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, s) else "%02d:%02d".format(Locale.US, m, s)
    Text(
        text = timeString,
        color = AppColors.Control.content,
        fontSize = UiTextStyles.Camera.recordingTimerSize,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .padding(top = CameraDimensions.timerTopPadding)
            .background(AppColors.Control.scrim.copy(alpha = 0.5f), shape = MaterialTheme.shapes.small)
            .padding(horizontal = CameraDimensions.timerHorizontalPadding, vertical = CameraDimensions.timerVerticalPadding)
    )
}
