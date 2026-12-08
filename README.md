# Overview

TenBitRec is a free and open source professional video recording app for Android using CameraX, featuring a clean, modern, and approachable UI. To take full advantage of the app's features, your phone needs a new Android version (Android 16+), and your OEM must allow 3rd party apps to access low level Camera2 operations. A full compatibility report for your device is available in app.

I am using CameraX as opposed to Camera2 for now largely for compatibility reasons to reach as many devices as possible. Google has lately put major commitment into developing CameraX. Major competing apps include MCPro24fps, Blackmagic Camera App, and MotionCam, which all use Camera2 to my knowledge.

# Features

**Capture**

* FHD/QHD/UHD recording resolution
* 4:3 and 16:9 recording aspect ratios
* 24/30/60 fps capture
* Variable framerate adjustment while recording
* 8bit and 10bit video recording

**Controls**

* Full manual control of zoom, shutter speed, ISO, EV, focus, white balance, tint
* Tap to meter and hold to lock 3A system
* "Advanced Videography" features such as hybrid auto exposure, precise CCT, night video mode, post RAW ISO
* Deep Camera2 key control, noise reduction, sharpening, etc
* Settings and camera preview presets
* Preview framerate and dynamic range

**Color \& HDR**

* HLG, HDR10, HDR10+, Dolby Vision encodings
* BT.709, HLG, PQ, Apple Log gamma curves with target AE grey point
* PQ gamma curve has controllable max brightness and BT.2390 tonemap support

**Codecs**

* H264, H265, AV1, APV video codecs with user selectable bit rate (up to 2147 Mbps)
* AAC, Opus, Vorbis audio codecs with user selectable bitrate

**Monitoring**

* Live reporting of shutter, ISO, live fps, dropped frames, storage, and thermal information
* Comprehensive crash reports on device (no telemetry)

**Other**

* User selectable write location, including external USB/SD card
* Material 3 UI

# Compatibility

Android 11 is required to install the app. Android 13 is required to film a 10 bit video stream. Other advanced videography features require a newer version of Android.

A comprehensive compatibility check is included in the settings to determine what combinations of resolution, frame rate, bit depth, encoding, etc, your device supports, as well as the Camera2 capabilities the app relies on.

I am a single developer with 1 phone. The app is tested only for Samsung S24. All other devices are untested. I am sure there are numerous bugs on other devices that remain undiscovered.

# Install

The latest .apk download is available in the [releases](https://github.com/pilerks1/TenBitRec/releases). A Google Play Store listing is coming soon.

# Recording Output

Videos are saved as MP4 to DCIM/TenBitRec by default. VP8/VP9 recordings with Opus or Vorbis audio are saved as WebM. You can choose a different folder in settings.

# Permissions and Privacy

The app requests only camera and microphone permissions. A custom save folder is granted through Android's folder picker, so no broad storage permission is needed. The app contains no ads, analytics, or tracking, and does not request internet access.

# Discussion

Report bugs with the [bug report form](https://github.com/pilerks1/TenBitRec/issues/new/choose) on the Issues page. For questions about the app or feature requests, use the [Discussions page](https://github.com/pilerks1/TenBitRec/discussions).

If you use a device other than the Samsung S24, please share your device compatibility report in the [Device Compatibility](https://github.com/pilerks1/TenBitRec/discussions/categories/device-compatibility) discussion category, even if everything works.

# Known Bugs

None (help me find some)

# Planned Features

Software defined, GPU shader accelerated custom image processing pipeline (using Camera2)

# Development

See [source organization and UI testbed](docs/architecture.md) for the package map, naming rules, and debug testbed launch command. It also covers camera pipeline ownership. Build/lint and manual-validation guidance is in [AGENTS.md](AGENTS.md).

# License

TenBitRec is licensed under the [Mozilla Public License 2.0](LICENSE).

