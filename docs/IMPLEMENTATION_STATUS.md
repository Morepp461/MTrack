# MTrack Implementation Status

Status is evidence-based. A screen or documented requirement is not considered implemented unless its behavior is connected to working code and tested.

## Implemented in the current branch

- [x] Android Gradle project and application manifest.
- [x] Compose shell with Home, History, Statistics, and Settings navigation.
- [x] Indonesian/English UI text for the initial shell.
- [x] Light, Dark, and System theme selection.
- [x] Journey mode selection for all eight PRD modes.
- [x] Rust GPS coordinate validation, accuracy checks, duplicate rejection, mode-aware plausibility checks, Haversine distance, and monotonic sample timing.
- [x] Rust journey state machine with multi-mode segments, manual pause/resume/stop, elapsed-time accounting, and automatic pause/resume primitives.
- [x] JNI bridge for Rust journey commands and snapshots.
- [x] Android location foreground service using the platform GPS provider.
- [x] Ongoing notification with pause/resume and stop actions.
- [x] Local SQLite tables for journeys, location samples, and mode segments.
- [x] Live OpenStreetMap raster basemap with GPS route polyline and start/latest markers.
- [x] Visible OpenStreetMap attribution and app-identifying User-Agent for tile requests.
- [x] Local route-shape preview retained as a lightweight fallback component.
- [x] Optional minute-based TTS announcement and transient audio-focus ducking request.
- [x] Rust formatting, tests, Clippy, and Android build CI definitions (execution still pending on the current head).
- [x] Android foreground-service permission/startup constraints documented.

## In progress / not release-ready

- [ ] Run and fix all CI checks for the latest branch head (a previous run exposed AGP/Kotlin DSL migration issues; fixes have been committed but are not yet validated by a new run).
- [ ] Verify Android compilation and APK artifact from GitHub Actions.
- [ ] Verify JNI library loading and Rust calls on an actual Android arm64 device.
- [ ] Verify live GPS, permissions, notification actions, and foreground tracking.
- [x] Restore the Rust journey engine from persisted local metrics and the last accepted GPS sample.
- [x] Detect stale active sessions across process death/reboot and present Recover / Finish / Discard.
- [x] Recover into a paused state and exclude device/app downtime from journey duration.
- [ ] Verify recovery behavior under real process termination and device reboot on physical devices.
- [ ] Verify monotonic timestamp handling across all location providers and reboot boundaries.
- [ ] Verify live basemap tile delivery, caching behavior, and route usability on physical devices and poor networks.
- [ ] Implement full history detail with route map and export/share-image; rename, notes, delete, text share, and two-journey comparison are implemented.
- [ ] Implement speed/elevation graphs and defensible calorie estimates.
- [x] GPX export through Android Storage Access Framework.
- [x] CSV export with journey summary and ordered GPS samples through Android Storage Access Framework.
- [ ] Implement GPX import, PDF report, and share image.
- [ ] Implement small and large Android home-screen widgets.
- [ ] Implement complete GPS profile controls and adaptive sampling.
- [ ] Implement TTS field selection, pause announcements, and language/voice availability UX.
- [ ] Implement Mountain Mode and supported smartwatch integrations as approved extensions.
- [x] Add instrumentation coverage for legacy-v1-to-v3 migration without losing journey/sample records.
- [ ] Add broader end-to-end tests for background lifecycle, recovery, exports, and notification controls.
- [ ] Test battery usage, screen-off tracking, process termination, Android restrictions, and Infinix/XOS behavior on physical devices.
- [ ] Complete privacy review, release signing, APK install/upgrade test, and final release notes.

## Release gate

MTrack must not be called complete until every original PRD acceptance criterion and Definition of Done item is verified. CI success alone does not prove physical-device GPS/background reliability.
