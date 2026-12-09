# MTrack

MTrack is an offline-first Android GPS journey tracker built from the Smart GPS Tracker product requirements. The legacy repository remains separate and untouched. Its actual Compose screens, shared components, and theme source are the UI/UX source of truth for this rebuild; MTrack must preserve their layout and interaction flow rather than redesign them.

## Product constraints

- Native Android application using Kotlin and Jetpack Compose.
- Rust owns GPS validation, journey state, distance, and monotonic movement timing.
- Local SQLite storage; no account, cloud sync, advertising, or MTrack-operated location upload.
- Indonesian and English interface; Light, Dark, and System themes; metric/imperial units and keep-screen-on preference.
- All original PRD Initial Release requirements remain the acceptance baseline.

## Current source capabilities

- Eight transport modes and multi-mode journey segments, with route breaks after manual pause/resume, interrupted-session recovery, mode changes, and imported GPX track-segment boundaries.
- GPS foreground service on a dedicated worker thread, adaptive Balanced/High Accuracy sampling, GPS signal status, and notification controls.
- Manual and automatic pause/resume with separate moving, stopped, and paused time.
- Configurable 1/2/5-minute TTS with language/field/pause settings; playback requires supported device voice and granted transient audio focus.
- Local journey history, route detail with multi-mode segment timeline, rename, notes, delete, comparison, and sharing. Heavy history reads and export/image generation run on IO dispatchers.
- OpenStreetMap live basemap, GPX import/export with multiple track segments, CSV export with documented columns and route-break markers, PDF report, shareable PNG image.
- Live moving-time and total-duration average speed, speed/elevation graphs, mode-weighted rough calorie estimates, separate small/large home-screen widgets, Battery Saver warning, and battery settings help.
- Interrupted-session recovery prompt that restores a session paused.

## Repository layout

- `android/app`: Android application, Compose UI, foreground tracking service, SQLite store, widget, import/export.
- `rust/gps-engine`: coordinate validation, GPS filtering, distance primitives.
- `rust/journey-engine`: journey state machine, multi-mode segments, monotonic timers.
- `rust/mtrack-ffi`: Android JNI bridge.
- `docs`: implementation status, roadmap, device QA, privacy, terms, store listing, release checklist, and [CSV format](docs/CSV_FORMAT.md).

## Build requirements

- JDK 17
- Android SDK Platform 37 and Build Tools 36.0.0 (targetSdk 36)
- Android NDK 28.2.13676358
- Gradle 9.5.0 (CI-tested; the checked-in wrapper currently points to 9.6.0)
- Rust stable
- Android Rust targets `aarch64-linux-android` and `x86_64-linux-android`
- `cargo-ndk`

Build the Rust Android libraries and debug APK:

```bash
cargo install cargo-ndk --locked
cargo ndk -t arm64-v8a -t x86_64 -o android/app/src/main/jniLibs build --release -p mtrack-ffi
gradle --no-daemon assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/`. GitHub Actions builds the native libraries, runs Rust checks, Android lint/unit tests, emulator instrumentation tests, and uploads a debug APK artifact when successful.

## QA and release readiness

- Physical-device execution checklist: [`docs/DEVICE_QA.md`](docs/DEVICE_QA.md).
- Implementation evidence and unresolved release gates: [`docs/IMPLEMENTATION_STATUS.md`](docs/IMPLEMENTATION_STATUS.md).
- Detailed milestones: [`docs/ROADMAP.md`](docs/ROADMAP.md).

## Release status

MTrack is in **private device-testing preparation**, not public release. The immediate target is a CI-verified, installable **debug APK** for the owner to test personally. No support email, publisher keystore, signed release APK/AAB, Play Store assets, or public publishing setup is required for this phase. Current branch-head Android CI and emulator instrumentation must pass first; GPS accuracy, background/screen-off behavior, recovery, TTS, widgets, battery, and Infinix/XOS behavior must then be tested on the actual phone. These physical-device checks cannot be marked complete from CI alone. Public-release tasks remain deliberately deferred until after private testing.

See [Implementation Status](docs/IMPLEMENTATION_STATUS.md), [Roadmap](docs/ROADMAP.md), and [Release Checklist](docs/RELEASE_CHECKLIST.md).

## Privacy

Journey data is stored locally. Online OpenStreetMap tile requests require internet and may expose the requested map tiles and device network metadata to the tile provider. Text-to-speech privacy depends on the Android TTS engine selected on the device. See [Privacy Policy draft](docs/PRIVACY_POLICY.md).
