package com.pilerks1.tenbitrec.camera.camerax

import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.camera2.interop.cameraId
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraState
import androidx.camera.core.LowLightBoostState
import androidx.camera.core.Preview
import androidx.camera.core.SessionConfig
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.ZoomState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import com.pilerks1.tenbitrec.camera.camera2.CameraCapabilitiesReader
import com.pilerks1.tenbitrec.camera.camera2.CameraCatalog
import com.pilerks1.tenbitrec.camera.camera2.CameraFrameMetadata
import com.pilerks1.tenbitrec.camera.camera2.CameraMetadata
import com.pilerks1.tenbitrec.camera.camera2.CameraRequestSupersededException
import com.pilerks1.tenbitrec.camera.model.CameraCapabilities
import com.pilerks1.tenbitrec.camera.model.CameraZoomState
import com.pilerks1.tenbitrec.camera.model.CaptureConfiguration
import com.pilerks1.tenbitrec.camera.model.LowLightBoostObservation
import com.pilerks1.tenbitrec.camera.model.LowLightBoostPolicy
import com.pilerks1.tenbitrec.camera.model.LowLightBoostRuntimeState
import com.pilerks1.tenbitrec.camera.model.PreviewOptions
import com.pilerks1.tenbitrec.camera.model.PreviewSettings
import com.pilerks1.tenbitrec.camera.model.RecordingOptions
import com.pilerks1.tenbitrec.camera.model.ZoomInventory
import com.pilerks1.tenbitrec.data.diagnostics.ErrorReporter
import com.pilerks1.tenbitrec.data.diagnostics.IssueCode
import com.pilerks1.tenbitrec.data.telemetry.TelemetryCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** The result of one bind request, delivered on the main thread. */
sealed interface BindOutcome {
    data class Bound(
        val capabilities: CameraCapabilities,
        val previewOptions: PreviewOptions,
        val previewSettings: PreviewSettings
    ) : BindOutcome

    /** The request was rejected before teardown; the previous session (and its configuration) remains. */
    data class Retained(val configuration: CaptureConfiguration) : BindOutcome

    /** No session is bound. */
    data object Failed : BindOutcome
}

class CameraXSessionManager(
    private val context: Context,
    private val telemetryCoordinator: TelemetryCoordinator,
    private val controls: CameraControlCoordinator,
    private val reporter: ErrorReporter
) {

    /** One LiveData registration; removing it is the only cleanup each observation needs. */
    private class Observation<T>(private val source: LiveData<T>, private val observer: Observer<T>) {
        init { source.observeForever(observer) }
        fun remove() = source.removeObserver(observer)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var bindJob: Job? = null
    private val discoveredPreviewOptions = mutableMapOf<String, PreviewOptions>()
    private var recordingOptionsJob: Job? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCameraGeneration: Long? = null
    private var currentBind: BindRequest? = null
    private val defaultBackCamera = DefaultBackCameraRepository(context)
    private val _zoomState = MutableStateFlow(CameraZoomState())
    val zoomState = _zoomState.asStateFlow()
    private val _recordingOptions = MutableStateFlow(RecordingOptions())
    val recordingOptions = _recordingOptions.asStateFlow()
    private var zoomObservation: Observation<ZoomState>? = null
    private var cameraStateObservation: Observation<CameraState>? = null
    private var lowLightBoostObservation: Observation<Int>? = null
    private var zoomRevision = 0L
    private var confirmedZoomRatio = 1f
    private var observedLifecycle: Lifecycle? = null
    private val lifecycleObserver: LifecycleEventObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> {
                bindJob?.cancel()
                invalidateAttachment()
            }
            Lifecycle.Event.ON_START -> {
                if (activeCameraGeneration == null) currentBind?.let(::bindUseCases)
            }
            // Bind requests hold the Activity as lifecycle owner; never retain it past destruction.
            Lifecycle.Event.ON_DESTROY -> {
                clearBindOwner()
            }
            else -> Unit
        }
    }

    private var preview: Preview? = null
    var videoCapture: VideoCapture<Recorder>? = null
        private set
    private val _lowLightBoostState = MutableStateFlow(LowLightBoostObservation())
    val lowLightBoostState = _lowLightBoostState.asStateFlow()
    // Read when use cases are created, so a rotation during an in-flight bind is not lost.
    private var displayRotation = 0

    /**
     * Binds the newest configuration once CameraX's process provider is ready. A newer request
     * cancels one still waiting, so no stale intermediate configuration can reach the camera.
     */
    fun requestBindWhenReady(
        lifecycleOwner: LifecycleOwner,
        onSurfaceRequest: (SurfaceRequest) -> Unit,
        configuration: CaptureConfiguration,
        displayRotation: Int,
        onResult: (BindOutcome) -> Unit
    ) {
        this.displayRotation = displayRotation
        bindUseCases(BindRequest(lifecycleOwner, onSurfaceRequest, configuration, onResult))
    }

    /**
     * Starts CameraX provider initialization and the default camera's metadata and preview-option
     * reads before the first bind needs them. The bind awaits the same provider and reuses
     * CameraCatalog's cache and the discovered preview options; it repeats any step that failed
     * here and reports that failure itself.
     */
    fun warmUp() {
        scope.launch {
            try {
                val provider = cameraProvider ?: ProcessCameraProvider.awaitInstance(context).also { cameraProvider = it }
                val cameraInfo = defaultBackCamera.cameraInfo(provider)
                val previewOptions = withContext(Dispatchers.Default) {
                    CameraCatalog.get(context).camera(cameraInfo.cameraId)
                    defaultBackCamera.zoomInventory(cameraInfo)
                    CameraXPreviewConfiguration.queryOptions(cameraInfo)
                }
                discoveredPreviewOptions.putIfAbsent(cameraInfo.cameraId, previewOptions)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
            }
        }
    }

    /** A request rejected before teardown leaves the previous session (if any) in place. */
    private fun rejectBeforeTeardown(request: BindRequest) {
        request.onResult(currentBind?.let { BindOutcome.Retained(it.configuration) } ?: BindOutcome.Failed)
    }

    private fun bindUseCases(request: BindRequest) {
        bindJob?.cancel()
        bindJob = scope.launch {
            // CameraX owns the provider singleton; a failed initialization is not cached here, so a
            // later request retries it.
            val provider = cameraProvider ?: try {
                ProcessCameraProvider.awaitInstance(context).also { cameraProvider = it }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                reporter.report(IssueCode.CAMERA_START, "cameraProvider", e)
                request.onResult(BindOutcome.Failed)
                return@launch
            }
            bindUseCasesNow(provider, request)
        }
    }

    private suspend fun bindUseCasesNow(cameraProvider: ProcessCameraProvider, request: BindRequest) {
        val cameraInfo = try {
            defaultBackCamera.cameraInfo(cameraProvider)
        } catch (error: Exception) {
            reporter.report(IssueCode.CAMERA_START, "resolveCamera", error)
            rejectBeforeTeardown(request)
            return
        }
        val cameraSelector = cameraInfo.cameraSelector
        val config = request.configuration
        val cameraId = cameraInfo.cameraId
        val cachedPreviewOptions = discoveredPreviewOptions[cameraId]
        val outputs = try {
            // System-service metadata reads stay off the main thread; recording options follow the bind.
            val camera = withContext(Dispatchers.Default) {
                PreparedCamera(
                    previewOptions = cachedPreviewOptions ?: CameraXPreviewConfiguration.queryOptions(cameraInfo),
                    metadata = CameraCatalog.get(context).camera(cameraId).metadata.getOrThrow(),
                    zoomInventory = defaultBackCamera.zoomInventory(cameraInfo)
                )
            }
            discoveredPreviewOptions[cameraId] = camera.previewOptions
            Triple(camera, CameraXSessionFactory.preview(config, displayRotation, camera.previewOptions.isStabilizationSupported),
                CameraXSessionFactory.video(config, displayRotation))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            reporter.report(IssueCode.CAMERA_CONFIGURATION, "prepareCamera", error,
                CameraXRecordingConfiguration.diagnosticContext(config))
            rejectBeforeTeardown(request)
            return
        }
        val (camera, newPreview, newVideoCapture) = outputs
        invalidateAttachment()
        val cameraGeneration = telemetryCoordinator.beginCameraGeneration()
        activeCameraGeneration = cameraGeneration

        var bindingCompleted = false
        try {
            cameraProvider.unbindAll()
            newPreview.setSurfaceProvider { surfaceRequest ->
                request.onSurfaceRequest(surfaceRequest)
            }

            val boundCamera = cameraProvider.bindToLifecycle(
                request.lifecycleOwner,
                cameraSelector,
                SessionConfig.Builder(listOf(newPreview, newVideoCapture))
                    .camera2Interop {
                        setRepeatingCaptureCallback(captureExecutor, object : CameraCaptureSession.CaptureCallback() {
                            override fun onCaptureCompleted(
                                session: CameraCaptureSession,
                                request: CaptureRequest,
                                result: TotalCaptureResult
                            ) {
                                telemetryCoordinator.acceptFrame(CameraFrameMetadata(cameraGeneration, result))
                            }
                        })
                    }
                    .build()
            )
            bindingCompleted = true
            preview = newPreview
            videoCapture = newVideoCapture
            observeCameraErrors(boundCamera.cameraInfo)
            // CameraX derives support from the advertised AE modes alone; the API gate is applied
            // once here, and every consumer reads CameraCapabilities.supportsLowLightBoost.
            val supportsLowLightBoost = LowLightBoostPolicy.isSupported(boundCamera.cameraInfo.isLowLightBoostSupported)
            if (supportsLowLightBoost) observeLowLightBoostState(boundCamera.cameraInfo, cameraGeneration)

            // Extract characteristics and pass back to ViewModel
            val caps = CameraCapabilitiesReader.extractCapabilities(
                camera.metadata,
                supportsLowLightBoost,
                extendManualRanges = config.isExtendManualRangesEnabled
            ).copy(
                camera2Modes = CameraCapabilitiesReader.extractCamera2Modes(camera.metadata)
            )
            controls.attach(CameraXRequestBackend(cameraGeneration, boundCamera.cameraControl, controls::isCurrent))
            observeZoom(boundCamera.cameraInfo, camera.zoomInventory)
            val savedZoom = config.zoomRatio.coerceIn(_zoomState.value.minRatio, _zoomState.value.maxRatio)
            confirmedZoomRatio = _zoomState.value.ratio
            currentBind = request.copy(configuration = config.copy(zoomRatio = savedZoom))
            if (observedLifecycle !== request.lifecycleOwner.lifecycle) {
                observedLifecycle?.removeObserver(lifecycleObserver)
                observedLifecycle = request.lifecycleOwner.lifecycle
                observedLifecycle?.addObserver(lifecycleObserver)
            }
            // A bind that completes after ON_STOP is not reported; the next ON_START rebinds
            // currentBind and delivers its result then.
            if (!request.lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                invalidateAttachment()
                return
            }
            request.onResult(BindOutcome.Bound(caps, camera.previewOptions, config.previewSettings))
            setZoomRatio(savedZoom)
            discoverRecordingOptions(cameraInfo)
        } catch (exc: Exception) {
            try {
                cameraProvider.unbindAll()
            } catch (cleanupError: Exception) {
                exc.addSuppressed(cleanupError)
            } finally {
                preview = null
                videoCapture = null
                // Nothing is bound, so a later ON_START must not resurrect an older configuration.
                currentBind = null
                invalidateAttachment()
            }
            reporter.report(if (bindingCompleted) IssueCode.CAMERA_SETUP else IssueCode.CAMERA_CONFIGURATION,
                "bindCamera", exc, CameraXRecordingConfiguration.diagnosticContext(config))
            request.onResult(BindOutcome.Failed)
        }
    }

    private fun observeZoom(info: CameraInfo, inventory: ZoomInventory) {
        zoomObservation = Observation(info.zoomState) { state ->
            _zoomState.value = CameraZoomState(
                inventory = inventory,
                ratio = state.zoomRatio,
                minRatio = state.minZoomRatio,
                maxRatio = state.maxZoomRatio,
                isReady = true
            )
        }
    }

    fun setZoomRatio(value: Float) {
        val state = _zoomState.value
        if (!state.isReady || !value.isFinite()) return
        val ratio = value.coerceIn(state.minRatio, state.maxRatio)
        val revision = ++zoomRevision
        val generation = activeCameraGeneration
        val future = controls.setZoomRatio(ratio) ?: return
        fun rememberRatio(ratio: Float) {
            currentBind = currentBind?.let { it.copy(configuration = it.configuration.copy(zoomRatio = ratio)) }
        }
        rememberRatio(ratio)
        future.addListener({
            if (revision == zoomRevision && generation == activeCameraGeneration) {
                try {
                    future.get()
                    confirmedZoomRatio = ratio
                } catch (error: Exception) {
                    val cause = error.cause ?: error
                    if (cause !is CameraControl.OperationCanceledException && cause !is CameraRequestSupersededException) {
                        val restored = confirmedZoomRatio.coerceIn(state.minRatio, state.maxRatio)
                        _zoomState.value = _zoomState.value.copy(ratio = restored)
                        rememberRatio(restored)
                        reporter.report(IssueCode.CAMERA_CONTROL, "zoom", cause, mapOf("recovery" to "previous zoom restored"))
                    }
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun updateRotation(rotation: Int) {
        displayRotation = rotation
        preview?.targetRotation = rotation
        videoCapture?.targetRotation = rotation
    }

    private fun invalidateAttachment() {
        clearLowLightBoostObserver()
        cameraStateObservation?.remove()
        cameraStateObservation = null
        zoomRevision++
        zoomObservation?.remove()
        zoomObservation = null
        _zoomState.value = _zoomState.value.copy(isReady = false)
        controls.detach()
        activeCameraGeneration?.let(telemetryCoordinator::endCameraGeneration)
        activeCameraGeneration = null
    }

    private fun observeCameraErrors(info: CameraInfo) {
        var previousCode: Int? = null
        cameraStateObservation = Observation(info.cameraState) { state ->
            val error = state.error
            if (error != null && error.code != previousCode) {
                reporter.report(IssueCode.CAMERA_RUNTIME, "cameraState", error.cause,
                    mapOf("platformCode" to error.code.toString(), "cameraId" to info.cameraId))
            }
            previousCode = error?.code
        }
    }

    private fun clearBindOwner() {
        observedLifecycle?.removeObserver(lifecycleObserver)
        observedLifecycle = null
        bindJob?.cancel()
        currentBind = null
    }

    fun release() {
        scope.cancel()
        invalidateAttachment()
        clearBindOwner()
        try {
            cameraProvider?.unbindAll()
        } catch (error: Exception) {
            reporter.report(IssueCode.CAMERA_CONTROL, "releaseCamera", error, notify = false)
        }
        preview = null
        videoCapture = null
        // Late callbacks are harmless after invalidation; the process-wide executor stays available.
    }

    private fun observeLowLightBoostState(cameraInfo: CameraInfo, generation: Long) {
        lowLightBoostObservation = Observation(cameraInfo.lowLightBoostState) { state ->
            if (activeCameraGeneration == generation) {
                _lowLightBoostState.value = LowLightBoostObservation(generation, when (state) {
                    LowLightBoostState.ACTIVE -> LowLightBoostRuntimeState.ACTIVE
                    LowLightBoostState.INACTIVE -> LowLightBoostRuntimeState.INACTIVE
                    else -> LowLightBoostRuntimeState.OFF
                })
            }
        }
    }

    private fun clearLowLightBoostObserver() {
        lowLightBoostObservation?.remove()
        lowLightBoostObservation = null
        _lowLightBoostState.value = LowLightBoostObservation()
    }

    private companion object {
        // Only capture-result processing runs here; the Recorder uses CameraX's own executor.
        val captureExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    }

    /**
     * Codec queries are slow and never shape the session, so they run once after the first bind.
     * A failure leaves the options empty until the next bind retries.
     */
    private fun discoverRecordingOptions(cameraInfo: CameraInfo) {
        if (recordingOptionsJob != null) return
        recordingOptionsJob = scope.launch {
            try {
                _recordingOptions.value = withContext(Dispatchers.Default) {
                    CameraXRecordingConfiguration.queryOptions(cameraInfo)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                recordingOptionsJob = null
                reporter.report(IssueCode.CAMERA_CONFIGURATION, "recordingOptions", error)
            }
        }
    }

    private data class PreparedCamera(
        val previewOptions: PreviewOptions,
        val metadata: CameraMetadata,
        val zoomInventory: ZoomInventory
    )

    private data class BindRequest(
        val lifecycleOwner: LifecycleOwner,
        val onSurfaceRequest: (SurfaceRequest) -> Unit,
        val configuration: CaptureConfiguration,
        val onResult: (BindOutcome) -> Unit
    )
}
