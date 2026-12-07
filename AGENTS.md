# Repository Guidelines

HDRRecorder is a single-module Android camera app (Kotlin, Jetpack Compose, CameraX, MVVM) that records HDR video with manual Camera2 controls. Read [docs/architecture.md](docs/architecture.md) for the source map, data flow, and camera-pipeline rules before changing camera, state, or storage code.

## Project Structure

Production code lives in `app/src/main/java/com/pilerks1/hdrrecorder/` under three package roots plus two root types:

- `MainActivity` (permissions, CameraX provider warm-up, Compose host) and `HdrRecorderApplication` (crash handler, `StorageManager`, `ErrorReporter`, CameraX config).
- `ui/`: `AppContent.kt` (root navigation, private screen enum, permission message), shared `ChoiceDropdown.kt`, and `style/` (theme, `UiDimensions`, `UiTextStyles`).
  - `ui/camera/`: `CameraRoute`, `CameraScreen`, window effects, and the `CameraRuntime` contract, with `state/`, `controls/` (`panels/`, `slider/`), `preview/`, `layout/`, `stats/`, and `settings/`.
  - `ui/compatibility/` and `ui/diagnostics/`: those screens and their presentation state.
- `camera/`:
  - `model/`: shared capability, capture, recording, control, zoom, metering, gamma, and low-light models; bitrate validation; `MeasurementFormatting` (formatting and time units).
  - `camera2/`: reusable Camera2 metadata, request compilation, overrides, and result reading. Must not import CameraX, Compose, or ViewModels.
  - `camerax/`: CameraX sessions, control submission, configuration, and recording.
- `data/`: `storage/` (private documents, recording destinations, preferences; no CameraX), `presets/`, `telemetry/`, `compatibility/`, `diagnostics/`. Each package owns its models and any `<Type>Codec` serialization.
- Resources and the manifest are in `app/src/main/res/` and `app/src/main/AndroidManifest.xml`.

Keep responsibilities narrow: UI renders state, ViewModels coordinate work, and engines own platform APIs. Screen controllers in `ui/camera/state/` share the `CameraViewModel` state and scope; do not add parallel state stores, coroutine scopes, or camera writers.

## Build and Manual Validation

Run from the repository root (use Android Studio's bundled JDK if Java is not configured):

```powershell
.\gradlew.bat :app:assembleDebug       # build a debug APK
.\gradlew.bat :app:lintDebug           # run Android lint
```

minSdk is 30, target/compile SDK is 37. The reference device is a Samsung S24 on Android 17. Do not introduce undocumented or deprecated CameraX APIs.

The UI testbed is a debug-only tool in `app/src/debug/java/com/pilerks1/hdrrecorder/ui/camera/`: `CameraRuntimeProvider.kt` selects it and `UiTestbedCameraRuntime.kt` holds its private simulated data. It renders the real UI without camera hardware. The release provider always returns `RealCameraRuntime`. Keep simulation code out of main/release and keep the `ui_testbed` intent flag:

```powershell
adb shell am start -n com.pilerks1.hdrrecorder/.MainActivity --ez ui_testbed true
```

Launch a fresh process when changing that flag; a normal launch uses hardware. Validate layout with the testbed and real camera behavior on a physical device. Report pending device checks explicitly.

## Coding Style & Naming

- Idiomatic Kotlin, four-space indentation. Types, composables, and files use `PascalCase`; functions and properties use `camelCase`; packages are lowercase without underscores.
- Name files after their primary type or composable, or a clearly scoped responsibility. Use `Route` for ViewModel/lifecycle integration, `Screen` for rendering, `UiState`/`UiEvent` for presentation contracts, `Controller` for ViewModel-scoped helpers, and `Codec` for persisted formats. Use `CameraX`/`Camera2` prefixes when backend ownership matters.
- Keep standard camera abbreviations and existing serialized enum identifiers (`storageId`, or the constant name for enums persisted by name).
- Avoid new generic `Utils`, `Helpers`, `Shared`, or `Wrapper` files.
- Prefer immutable state, small focused functions, and descriptive names over clever abstractions.
- Keep Compose styling consistent with existing controls; do not change established UI structure unless asked. Put dimensions and explicit text styles in the named groups of `UiDimensions`/`UiTextStyles`. Keep runtime measurements, insets, and density conversions beside layout code. Preserve existing values; equal numbers do not imply a shared design decision.
- Keep dependency versions in `gradle/libs.versions.toml`.

## File and Folder Size

- Aim for files of 50-250 lines. Review functions over 50 lines and extract named responsibilities rather than meeting a hard limit for both file and function length. Long cohesive Compose declarations and ordered camera transactions are acceptable.
- Deliberate larger-file exceptions: `CameraViewModel` wiring, `CameraControlCoordinator` serialization/recovery, and `CameraXSessionManager` lifecycle/observation. Do not scatter their coupled state just to reduce line counts.
- A folder should represent a substantial responsibility; a file should be a useful ownership or lookup boundary. Keep related companion declarations together. Avoid single-file wrapper folders. Small independent contracts may stay separate.

## Change Discipline

- Keep edits simple, concise, and on plan. Do not over-engineer or add "nice to haves."
- Clean up code replaced by a change. Maximize reuse and minimize duplication.
- If you add an unstated fallback, say exactly what it is and what it does.
- Update `docs/architecture.md` when you move files or change ownership, flow, or pipeline rules.

## Automated Tests

Do not add automated tests, test fixtures, or test-framework dependencies. Keep the production calculations the app uses and the debug UI testbed. Validate with debug builds, lint, and manual checks; do not use release builds for testing.
