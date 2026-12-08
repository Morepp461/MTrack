# MTrack Implementation Roadmap

A checkbox is complete only when backed by code and evidence. A successful compile does not prove physical-device behavior.

## Phase 0 — Repository and specification
- [x] Initialize repository and preserve the legacy repository.
- [x] Rebrand product documentation to MTrack.
- [x] Define PRD, architecture, UI/UX, database, FFI, testing, and roadmap.
- [ ] Audit legacy app screenshots and screen behavior against UI/UX spec.
- [x] Research and pin Android Gradle/SDK toolchain baseline.

## Phase 1 — Build foundation
- [x] Rust workspace and initial crate boundaries.
- [x] Android Gradle project and application module.
- [x] JNI bridge and reproducible Android Rust cross-compilation script.
- [x] CI: Rust formatting, Clippy, Rust tests, Android debug APK build.
- [ ] Confirm all branch CI jobs green.
- [ ] Verify JNI smoke test on physical Android arm64 device.

## Phase 2 — Rust domain engines
- [x] GPS coordinate validation and initial filtering.
- [x] Haversine distance primitive.
- [x] Journey state machine and multi-mode segment model.
- [x] Manual pause/resume/stop state transitions.
- [x] Monotonic stopwatch accumulators and distinct time buckets.
- [x] Automatic pause/resume primitives with confirmation samples.
- [ ] Improve drift filtering and validate thresholds against recorded test traces.
- [ ] Complete statistics, elevation handling, and calorie estimate.
- [ ] Versioned checkpoint serialization and compatibility tests.
- [ ] GPX import/export.

## Phase 3 — Android tracking platform
- [x] Location foreground service and platform GPS adapter.
- [x] Location permission request from visible Activity.
- [x] Ongoing notification and notification actions.
- [x] SQLite journey/sample/segment persistence foundation.
- [x] Additive v2 schema migration and persisted monotonic GPS/vertical-accuracy metadata.
- [x] Persist journey endpoint coordinates and average-speed summary.
- [x] Add fresh-schema Android instrumentation test for journey and location persistence.
- [x] Implement journey rename, notes, delete confirmation, two-item comparison, and text sharing.
- [x] Persist moving-time and total-duration average speed independently.
- [x] Minute timer updates and optional TTS/audio ducking foundation.
- [ ] Persist/recover active engine checkpoint and interrupted session.
- [ ] Reboot recovery using Android-permitted mechanisms.
- [ ] Validate foreground service behavior on Android versions and OEMs.
- [ ] Add robust error handling for permission revocation, GPS outage, low storage, and service interruption.

## Phase 4 — User experience and platform features
- [x] Compose navigation shell and initial Home dashboard.
- [x] Mode selector, start/pause/resume/stop controls.
- [x] Local route-shape preview.
- [x] Initial History and aggregate Statistics screens.
- [x] Language and theme preference controls.
- [ ] Legacy UI audit and full Compose design system matching approved UI/UX.
- [ ] Live map basemap/provider abstraction and route camera.
- [ ] Complete history detail route view, PDF/share-image output; rename, notes, delete, comparison, and text share are implemented.
- [ ] Speed/elevation graphs and calorie estimate.
- [ ] Full Settings for GPS profiles, TTS fields, pause announcements, and auto pause/resume.
- [ ] Small and large widgets.
- [ ] GPX, CSV, PDF, and share-image export.
- [ ] GPX import.
- [ ] Mountain Mode.
- [ ] Supported smartwatch integrations.

## Phase 5 — Hardening and release
- [ ] Unit, legacy database migration, and end-to-end tests (fresh-schema instrumentation coverage added).
- [ ] GPS accuracy/drift test matrix across all transport modes.
- [ ] Background/screen-off/process-death/reboot test matrix.
- [ ] Battery and long-duration tests.
- [ ] OEM compatibility tests, including Infinix/XOS.
- [ ] Privacy and local data deletion verification.
- [ ] Release APK build, install, upgrade, and smoke test.
- [ ] Complete documentation and known-limitations report.

## Definition of done

MTrack is complete only when every initial-release acceptance criterion in the PRD is implemented and verified, physical-device tests pass, release APK installation succeeds, and no core control is decorative or disconnected.
