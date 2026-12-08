# TenBitRec Architecture

TenBitRec is one Android module. Kotlin sources start at `app/src/main/java/com/pilerks1/tenbitrec/` (abbreviated below) with three package roots: `ui`, `camera`, and `data`. CameraX owns preview and recording. A Camera2 layer, independent of CameraX, describes the hardware and compiles manual-control requests that CameraX submits through Camera2 interop.

## Source map

| Responsibility | Location |
| --- | --- |
| Activity: permissions, CameraX provider warm-up, Compose host | `MainActivity.kt` |
| Application: crash handler, `StorageManager`/`ErrorReporter` singletons, CameraX config | `TenBitRecApplication.kt` |
| Root navigation (private `AppScreen` enum), permission message | `ui/AppContent.kt` |
| Shared choice row/dropdown used by settings and compatibility | `ui/ChoiceDropdown.kt` |
| Theme, colors, dimensions, explicit typography | `ui/style/` (`AppTheme`, `UiDimensions`, `UiTextStyles`) |
| Camera lifecycle/ViewModel integration and rendering | `ui/camera/CameraRoute.kt`, `CameraScreen.kt` |
| Orientation, rotation, brightness, system UI, screen timeout effects | `ui/camera/CameraWindowEffects.kt` |
| Build-specific runtime contract | `ui/camera/CameraRuntime.kt` |
| ViewModel, factory, `UiState`/actions, `UiEvent`, controllers, preset mapping | `ui/camera/state/` |
| Control rail, primary actions, panel content and availability | `ui/camera/controls/` |
| Individual control panels (exposure, focus, WB/tint, zoom, resolution) | `ui/camera/controls/panels/` |
| Ribbon and range sliders: scales, drawing, gestures, sizing | `ui/camera/controls/slider/` |
| Preview surface and gestures | `ui/camera/preview/` |
| Orientation-aware layout geometry and slot layout | `ui/camera/layout/` |
| Statistics rail and its presentation model | `ui/camera/stats/` |
| Settings screen and sections | `ui/camera/settings/` |
| Compatibility screen/ViewModel; diagnostics host | `ui/compatibility/`, `ui/diagnostics/` |
| Shared capability, capture, recording, control, zoom, metering, gamma, low-light, and Camera2-mode models; bitrate validation; measurement formatting | `camera/model/` |
| Camera2 catalog, capabilities, request compiler/overrides, frame metadata, tonemaps, fixed FPS | `camera/camera2/` |
| CameraX session, control coordination, request backend, use-case configuration, metering, recording | `camera/camerax/` |
| Private documents, recording destinations/output, preferences | `data/storage/` |
| Preset schema and persistence | `data/presets/` |
| Telemetry sampling, aggregation, thermal, models | `data/telemetry/` |
| Compatibility scanning and persisted reports | `data/compatibility/` |
| Issue records, formatting, persistence, crash handling | `data/diagnostics/` |

### Grouping conventions

- Related declarations share a subject file. `CameraUiState.kt` includes `CameraActions` and manual-state helpers. `CameraControlPanel.kt` holds the panel enum and its availability function. `CameraLayoutGeometry.kt` holds the layout specification types. `CaptureSettings.kt` groups the capture, preview, resolution, and aspect-ratio types. `RecordingSettings.kt` groups the recording-option, color, and bitrate types. `GammaSettings.kt` includes the gamma curve. `RecordingSettingsSections.kt` holds the video, color, and audio sections and their shared codec/bitrate rows. `CameraViewModelFactory.kt` holds `createCameraViewModel`. `TelemetryModels.kt` holds all telemetry models. `CameraFrameMetadata.kt` holds `CameraResultReader`.
- Persisted document formats are `<Type>Codec` objects with `encode`/`decode`: `PresetCodec`, `CompatibilityReportCodec`, and `IssueRecordCodec`. Shared JSON extensions live in `data/storage/DocumentJson.kt`.
- The app's setting defaults are those of `CameraUiState`, including the model defaults it composes (such as `GammaSettings()`). `defaultPreset()` in `PresetStateMapping.kt` builds the Default preset from them, with Save Recording Options on, and the factory hands it to `PresetManager`. Preset types declare no defaults.
- `PresetCodec` requires only the schema version, id, and name. A missing or invalid value takes the Default preset's value; linked values (a manual toggle and its value) fall back together; unknown keys are ignored. Loading or restoring a preset reports replaced field names as `PRESET_UPGRADED`; listing does not. Saving rewrites the whole document, so never reuse a key with a new meaning: add a new key. Device support is reconciled after loading, not in the codec.
- Persisted enums that implement `StorageIdentified` are stored by `storageId`. Others, including `GammaMode`, `GammaPreset`, `Camera2Control`, `CompatibilityStatus`, and `IssueCode`, are stored by constant name. Neither form of identifier may change.

## Runtime flow

1. `TenBitRecApplication` creates `StorageManager` and `ErrorReporter`, installs the crash handler, and preloads preferences off the main thread.
2. `MainActivity` selects a `CameraRuntime` from the intent. If permissions are already granted, it starts the CameraX provider before composition. Then it hosts `AppContent`.
3. `AppContent` switches between the camera and compatibility screens. `CameraRoute` builds `CameraViewModel` through `createCameraViewModel`, which wires all managers by hand (no DI framework). The ViewModel survives configuration changes, so rotation does not rebuild the camera.
4. `CameraViewModel` owns `CameraUiState`, event gates, recording actions, collectors, and cleanup ordering. It delegates to four controllers that share its state flow; those that launch coroutines use its `viewModelScope`:
   - `CameraBindingController` handles binding and rebinding. Session-changing edits, including loading a preset, rebind once Settings closes (debounced when Settings is closed). A rebind happens only when the session configuration, excluding live zoom, differs from the last bind request; otherwise controls are reapplied. Only the first preset activation and attaching a new screen bind unconditionally.
   - `ManualControlsController` handles control changes, using `ManualControlsTransitions`.
   - `CameraSettingsController` handles settings.
   - `CameraPresetController` handles presets, using `PresetStateMapping`. When the camera screen stops or leaves composition, it stores the live settings in preset form (`PresetManager.saveLastUsed`; recording controls only when Save Recording Options is on) in the preloaded preferences file. The next launch restores them before the first bind, or Default when they are missing or unreadable. The UI testbed never stores them.
5. `CameraScreen` renders state and sends `CameraUiEvent`s back. It does not call camera or data APIs directly.

`CameraXSessionManager` binds the use cases that `CameraXSessionFactory` builds, with preview and recorder configuration from `CameraXPreviewConfiguration` and `CameraXRecordingConfiguration`. `CameraXRecordingManager` records to destinations that `RecordingStorageManager` resolves. A repeating-capture callback hands each frame to `TelemetryCoordinator`, which passes it to `CameraResultReader` and latches accepted frames for presentation. `CameraControlCoordinator` observes the same reader.

## Build variants and UI testbed

Main defines the `CameraRuntime` contract and `RealCameraRuntime`. Debug and release each provide `ui/camera/CameraRuntimeProvider.kt`:

- The debug provider returns `UiTestbedCameraRuntime` when the `ui_testbed` extra is true. That runtime keeps its simulated data private in the same file.
- The release provider always returns `RealCameraRuntime`.

The runtime is screen-development infrastructure, not a camera-backend interface.

```powershell
adb shell am start -n com.pilerks1.tenbitrec/.MainActivity --ez ui_testbed true
```

Launch a fresh process when changing the flag. The testbed shows layout only. Validate camera behavior on the Samsung S24 / Android 17.

## Camera pipeline

### Layer boundary

`camera/camera2` depends only on Android Camera2 and `camera/model`. It must not import CameraX, Compose, or ViewModels. Only `camera/camerax` submits requests to the camera.

`data/storage` is independent of CameraX. `RecordingStorageManager` picks the save location and returns a `RecordingTarget`: an open document descriptor or a MediaStore entry. `CameraXRecordingManager` turns that target into CameraX output options, so another encoder could reuse the same storage code.

The only `data` code that uses CameraX is `CompatibilityScanner`, by design: its `VideoCapture`/`SessionConfig` support queries are CameraX questions.

### Three sources of truth

- **Hardware description.** `CameraCatalog` reads `CameraCharacteristics` without opening a camera. It caches only successful reads, so a failed read is retried on the next call, and invalidates the cache when the CAMERA permission changes. `CameraCapabilitiesReader` projects these descriptors into `CameraCapabilities`. CameraX separately reports low-light availability. `DefaultBackCameraRepository` resolves the default CameraX back camera and builds the zoom inventory from catalog metadata.
- **Requested values.** `CameraRequestOverrides` holds only the values this app requests. It holds no measurements and no complete request. Removing a key releases the app's override for it.
- **Observed results.** `CameraFrameMetadata` reads a completed capture's request and result from the logical `TotalCaptureResult`. Reported values may differ from requested ones.

A key's presence in the characteristics does not prove that every combination of controls, streams, encoders, and dynamic ranges works.

Sensor timestamps and local receipt timestamps use different clocks unless the device guarantees otherwise. Frame numbers are meaningful only within one capture session generation.

### Request compilation and submission

`CameraRequestCompiler` implements the current control policies: exposure, focus, white balance, FPS, the `Camera2Control` mode overrides (aberration, distortion, sharpening, hot pixel, noise reduction, shading), and tonemapping (`TonemapCurves`). Contrast curves are scene-referred BT.709, HLG, PQ, or Apple Log built from `GammaSettings`: the AE grey point (defaulting per curve to the value that maps sensor clip to the curve's peak) anchors 18% grey, HLG/PQ follow BT.2408 levels, and PQ adds a peak limit (BT.2390 EETF or hard clip). Each curve uses the device's `TONEMAP_MAX_CURVE_POINTS` (64 if unreported, capped at 1024), spaced evenly in input or in output, and a single-entry cache reuses the instance until the settings change. Override storage and submission accept any typed `CaptureRequest.Key<T>`.

The coordinator compiles one complete desired state. There is no owner/contribution registry. Override values are immutable Camera2 parameters: scalars, `Range`, and cached `TonemapCurve` instances. Mutable arrays, `Rect`, or `Location` values would need an explicit copying policy before they could be added.

`CameraControlCoordinator` serializes override writes and CameraX-native metering and low-light operations. Zoom also goes through it, but is sent immediately without waiting for the writer; a newer zoom request supersedes the older one. For override writes:

- It keeps the desired state while a submission is in flight.
- It coalesces drag updates at a 33 ms cadence and always flushes the final value.

`CameraXRequestBackend` replaces the whole app-owned key set in one `applyCamera2Interop` block: it clears all capture request options, then sets every current override, because CameraX may reuse a `CameraControl` across binds. A snapshot equal to the last successful one causes no interop call.

Submitting a request does not mean the camera applied it. A failed or canceled submission invalidates the submission cache. The next explicit operation then reconciles the full desired set. There is no unbounded retry loop. Generation checks keep late completions and results from updating a new attachment.

### Exposure handoffs

`performExposureHandoff` runs inside `CameraControlCoordinator`, under the writer lock with a 2-second timeout. The coordinator owns the writer for the whole handoff. `ExposureHandoff.kt` provides result matching and the exposure and FPS calculations.

Entering manual or priority exposure withdraws low-light boost first. With the Wait To Lock AE setting on (the default):

1. From automatic or priority AE, request an AE lock without changing EV.
2. Wait for a newer result from the same generation that shows the lock request and a locked AE state. Use that result's exposure values, not a previously displayed sample.
3. Copy the held values into the new request. Full manual takes sensitivity, exposure time, frame duration, and any post-RAW boost, disabling AE and releasing the temporary lock in the same submission. Priority handoffs keep AE enabled in the matching priority mode.
4. Wait for a result that shows the new request and mode. Only then apply a different user target and confirm the transition.

Returning to Auto releases the manual and priority overrides and waits for automatic, unlocked operation. Never request an AE lock while AE is OFF.

Steps 1 and 2 are replaced by the latest exposure result from the same generation when the previous mode was full manual, the device does not advertise AE lock, or Wait To Lock AE is off. This does not guarantee locked continuity. With the setting off, there is also no intermediate handoff (steps 3 and 4): the target is submitted directly and confirmed by a result, and controls that were already manual keep their values.

The transition fails if required exposure metadata is missing. On failure, the coordinator tries to restore Auto and reports whether a camera result confirmed the restore. A completed interop future alone does not count as confirmation.

Focus and CCT/tint keep their own policies and do not use the AE sequence. A future gains-based white-balance handoff must use Android's AWB-lock and result-copy sequence. Gains must not be reinterpreted as CCT/tint.

### Results, telemetry, and lifecycle

`CameraResultReader` keeps only the latest frame for the active generation and drops out-of-order frames. Camera results and other telemetry are consumed at different rates:

| Consumer | Rate |
| --- | --- |
| Exposure handoffs, temporary-metering monitor | Every result (unthrottled), only while active |
| Capture-cadence FPS estimate | Every accepted result while recording (`TelemetryCoordinator`) |
| Slider telemetry | Every 250 ms (`TelemetryCoordinator`) |
| Statistics | Every 500 ms (`TelemetryCoordinator`) |
| Power sampling | Every 500 ms (`StatsManager`) |
| Thermal forecasts | About every 10 s (`StatsManager`) |
| Free storage space | On destination change and around recording, and every 2 min while idle; not polled during recording (`StatsManager`) |

Camera timestamps estimate capture cadence. They do not count encoded frames or confirm encoder drops.

Stopping the lifecycle or rebinding ends the current generation and clears live results. Starting again binds a fresh generation. CameraX owns its `CameraDevice`, session, surfaces, templates, and repeating requests. Callbacks must never close those objects or submit requests to them directly.

## Settings and compatibility policy

- Opening the compatibility screen shows the saved report, marked stale if the device or app environment changed. It scans only when no completed report exists, or when the user refreshes. The report is advisory and never blocks entry to the camera.
- Session setup tries the requested configuration as-is. Nothing rejects a frame rate, resolution, stabilization, codec, or color combination in advance. The one exception: preview stabilization is requested only where CameraX reports support, while video stabilization is requested as set.
- When the user changes codec, bit depth, or encoding, automatic selection keeps the setting they just changed and adjusts the others, preserving the most recently changed ones first. The video codec list is every codec `Recorder.getSupportedVideoMimeTypes()` reports for the device; codecs, bit depths, and encodings are grayed per camera from `getVideoCapabilities(cameraInfo, mime)`, never hidden. Offered color modes come from the reported supported combinations. A combination the device does not advertise may appear grayed out, but stays selectable; a codec with no reported combination on the camera keeps the current bit depth and encoding and is tried as-is.
- The compatibility report's Camera2 section lists the camera's `DynamicRangeProfiles`, including SMPTE 2094-50 variants that CameraX 1.7 keeps library-internal and the app therefore cannot record.
- Preview frame rate and dynamic range are never rejected in advance or silently replaced.
- When construction, binding, or recording actually fails, the app reports diagnostics and cleans up. Numeric input checks and the recording/lifecycle concurrency gates remain.

## Future pipelines

These packages do not exist yet:

| Future work | Package |
| --- | --- |
| Direct Camera2 device, session, and output ownership | `camera/direct/` |
| GPU processing | `camera/processing/gpu/` |
| Direct MediaCodec encoding | `camera/encoding/mediacodec/` |

A direct pipeline can reuse the catalog, typed key snapshots, control policies, and result reader. It would need to:

- Implement its own versions of the CameraX-native controls (zoom, metering, low light).
- When releasing an override, restore the template or baseline value rather than leave a stale builder value.
- Change sessions and outputs through real session/output configuration, not repeating overrides.

## Physical-device acceptance

Desktop builds and lint cannot show whether a device honors the requested modes. Check these on the Samsung S24 / Android 17:

- Camera inventory and reported telemetry.
- Auto, manual, and priority exposure handoffs, and restoring Auto.
- Focus and CCT.
- EV, metering, and low light.
- Processing controls and rapid slider changes.
- Recording, rotation, and background/resume.
- Changing settings during a rebind.

Also confirm that unchanged requests cause no interop writes, and that late results never repopulate an inactive generation.
