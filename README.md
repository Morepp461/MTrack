# MTrack

MTrack is an offline-first Android GPS journey tracker, rebuilt from the original Smart GPS Tracker requirements. The legacy repository remains separate and untouched.

## Product constraints

- Android native application.
- Rust owns GPS validation, journey state, movement timing, distance, and statistics logic.
- Kotlin + Jetpack Compose owns Android framework integration and the application UI.
- Local SQLite storage; no account, cloud sync, location upload, or advertising.
- Indonesian and English; Light, Dark, and System themes.
- All original initial-release requirements remain in scope.

## Repository layout

- `android/app`: Android application, Compose UI, foreground tracking service, local SQLite store.
- `rust/gps-engine`: coordinate validation, GPS filtering, distance calculation.
- `rust/journey-engine`: journey state machine, multi-mode segments, monotonic timers.
- `rust/mtrack-ffi`: Android JNI bridge to the Rust journey engine.
- `docs`: product, architecture, data, UI/UX, API, testing, and roadmap specifications.

## Build requirements

- JDK 17
- Android SDK Platform 36
- Android NDK 28.2.13676358
- Gradle 9.6.0
- Rust stable (minimum 1.82)
- Android Rust target `aarch64-linux-android`
- `cargo-ndk`

Build the native Rust library, then the Android debug APK:

```bash
cargo install cargo-ndk --locked
cargo ndk -t arm64-v8a -o android/app/src/main/jniLibs build --release -p mtrack-ffi
gradle --no-daemon assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/`. GitHub Actions performs the same native and Android build and publishes the APK as a workflow artifact.

## Current status

The repository now contains the Android project shell, Rust GPS and journey engines, a JNI bridge, local SQLite journey/sample storage, a location foreground service, and an initial Compose dashboard/navigation shell.

This is an implementation milestone, **not a release-complete application**. The map basemap/provider, checkpoint recovery, full history editing/comparison, detailed analytics/graphs/calorie estimate, GPX/CSV/PDF/share exports, widgets, GPX import, Mountain Mode, and supported smartwatch integrations still require implementation. Physical-device GPS, battery, OEM background behavior, and release-signing tests are also outstanding. See [Implementation Status](docs/IMPLEMENTATION_STATUS.md) and [Roadmap](docs/ROADMAP.md).

## Privacy

MTrack records location only after the user explicitly starts a journey. Journey records and accepted location samples are stored locally. No account or app-owned location upload is implemented. Online map tile requests, once a provider is selected, must be reviewed and documented separately.
