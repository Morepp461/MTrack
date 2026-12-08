# MTrack Testing and QA Strategy

## 1. Quality gates

No feature is complete based only on a successful build. Every milestone requires:
- Rust unit tests and clippy.
- Kotlin unit tests and Android lint.
- Instrumentation tests for Android integration.
- Build verification for target Android ABIs.
- Manual physical-device verification for GPS/background/battery-sensitive behavior.
- Documentation and known-limitations update.

## 2. Rust tests

- Haversine distance and coordinate edge cases.
- Accuracy rejection and duplicate detection.
- Timestamp ordering and monotonic-clock behavior.
- Mode-aware implausible movement handling.
- GPS drift and weak-signal handling.
- Moving/stopped classification.
- Auto-pause/resume hysteresis.
- Multi-mode segment transitions.
- Total/moving/stopped/paused time accounting.
- Speed and elevation aggregates.
- Missing sensor data behavior.
- Checkpoint round-trip and version rejection.
- GPX parsing, malformed files, and export round-trip.

Tests must be deterministic and must not rely on real GPS hardware.

## 3. Android tests

- Permission request sequencing and denial recovery.
- Foreground service start/stop and notification channel/actions.
- Location callback conversion.
- Service behavior across screen lock/background.
- Process recreation and checkpoint recovery.
- Room transaction integrity and migration paths.
- TTS availability, queue behavior, audio focus ducking/release.
- Widget state refresh and action restrictions.
- SAF export/import and Sharesheet.
- Compose navigation, screen state, accessibility, language, and themes.

## 4. Scenario matrix

Journey modes: walking, running, bicycle, motorcycle, car, bus, train, other.  
Environments: open sky, dense buildings, weak GPS, tunnel/temporary signal loss, long stop, high speed, mode changes, long-duration journey.  
Lifecycle: foreground, background, screen off, locked, Battery Saver, process termination, reboot, force stop, revoked permission.  
Device: multiple Android versions and OEM power-management behaviors, including Infinix/XOS.

## 5. Data correctness

- No distance increase from rejected samples.
- No fake current speed when sample data is stale/insufficient.
- Average moving speed and average total-duration speed use distinct denominators.
- Paused time is not counted as moving or stopped time.
- Imported GPX is not mislabeled as a live-recorded journey.
- Corrupt checkpoint must not erase valid database data.
- No location data leaves the device through app-owned services.

## 6. Export validation

- GPX opens in at least two compatible GPX viewers.
- CSV opens in spreadsheet software with documented headers and units.
- PDF pagination and optional map layout are checked.
- Share image is readable and not clipped at supported device sizes.

## 7. Release gate

Release candidate requires all automated checks green, no unresolved blocker/critical defects, physical-device GPS/background test evidence, battery test notes, successful APK build/install/launch, and privacy review. Clearly list Android/OEM limitations. Do not call the product complete until all PRD Definition of Done items pass.
