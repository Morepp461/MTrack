# MTrack Implementation Roadmap

A checkbox is complete only when backed by code and evidence. Source implementation, automated validation, physical-device validation, and store readiness are separate gates.

## Phase 0 — Repository and specification
- [x] Create the new MTrack repository without modifying the legacy repository.
- [x] Rebrand product documentation to MTrack.
- [x] Define PRD, architecture, UI/UX, database, FFI, QA, and release gates.

## Phase 1 — Build foundation
- [x] Rust workspace, GPS engine, journey engine, and JNI bridge.
- [x] Android Gradle project and Jetpack Compose application shell.
- [x] Rust Android cross-compilation in CI.
- [x] Correct AndroidX dependency declarations to published stable versions.
- [x] PR #20 and PR #21 branch-head Rust CI, Android unit tests/lint, and emulator instrumentation workflows passed; exact run IDs are recorded in `docs/IMPLEMENTATION_STATUS.md`.
- [x] Installable debug APK artifact built and uploaded from PR #21 head `9d0681d1aca84128574439880c6f104f9b26c030`.

## Phase 2 — Journey and GPS engine
- [x] GPS coordinate/range validation, accuracy checks, duplicate rejection, mode-aware plausibility filtering, and distance calculation.
- [x] Multi-mode journey segments for all eight modes.
- [x] Manual pause/resume/stop and monotonic elapsed-time accounting.
- [x] Separate moving, stopped, and paused time.
- [x] Auto-pause and auto-resume confirmation logic.
- [x] Stationary duplicate fixes drive Auto Pause; queued callbacks after Manual Pause cannot add route distance.
- [x] Stale current speed is cleared after 12 seconds without a valid GPS fix.
- [x] Avoid route-distance bridging across manual pauses and interrupted recovery.
- [x] Persist route-break markers and keep route rendering, distance/elevation, GPX, CSV, and share outputs separated across manual pause/resume, recovery, mode changes, and GPX track segments.
- [x] Persist accepted and rejected GPS sample validation state.
- [ ] Validate filtering thresholds using recorded traces for each transport mode.
- [ ] Complete defensible calorie estimate behavior or explicit Unavailable handling.

## Phase 3 — Android tracking platform
- [x] Location foreground service and precise-location permission flow.
- [x] Balanced and High Accuracy GPS profiles.
- [x] GPS signal status reporting.
- [x] Ongoing notification with pause/resume/stop actions and minute updates.
- [x] TTS language, field selection, pause announcements, test voice, and audio-focus ducking request.
- [x] Local SQLite journey/sample/segment persistence.
- [x] Additive v1-to-v5 database migrations and instrumentation coverage.
- [x] Staged precise-location then notification permission flow; notification denial does not block user-requested tracking.
- [x] Immediate interrupted-session detection when the tracking service is absent, backed by heartbeat and boot-count checks.
- [x] Interrupted-session Recover/Finish/Discard flow.
- [ ] Verify process-death/reboot recovery on physical devices.
- [ ] Verify permission revocation, GPS outage, low-storage, and OEM background restrictions.

## Phase 4 — Maps, history, analytics, and sharing
- [x] Live OpenStreetMap basemap and current route overlay.
- [x] History list excludes active journeys and refreshes when a journey is completed; journey detail shows the route map and multi-mode segment timeline.
- [x] Saved journey detail maps frame the complete route bounds.
- [x] Route, latest-sample, journey, and transport-segment ordering use database insertion IDs across wall-clock changes and elapsed-realtime resets.
- [x] Live map loads a route once and appends all new accepted samples incrementally using indexed route deltas.
- [x] Live map, preview, speed graph, PDF/PNG, GPX, and CSV preserve route-break boundaries.
- [x] Confirmed delete-all journeys action removes all local journey records, GPS samples, and segments, and is blocked while a journey is active.
- [x] Rename, notes, delete, compare, and text sharing.
- [x] GPX import and export, including multiple `trkseg` boundaries, route preview, explicit confirmation, off-main-thread parsing/persistence, chronological timestamp normalization, and visible imported-source labeling across history, GPX metadata, CSV, PDF, and share image.
- [x] CSV export with summary, sample validation fields, and documented route-break metadata (`docs/CSV_FORMAT.md`).
- [x] PDF report and shareable PNG summary.
- [x] Speed and elevation graphs for the latest journey.
- [ ] Verify map, history, graph, PDF, image, GPX, and CSV flows on physical devices.
- [ ] Verify all PRD summary fields and timestamp presentation.
- [ ] Finish calorie estimate behavior with no fabricated personal inputs.

## Phase 5 — Settings and widgets
- [x] Indonesian/English UI and Light/Dark/System themes.
- [x] Localized tracking notification content/channel, settings labels, and map markers.
- [x] GPS profile and auto-pause/resume controls.
- [x] TTS frequency, language, spoken-field, pause announcement, and test voice settings.
- [x] Separate small and large home-screen widgets backed by actual local tracking state.
- [ ] Verify widget refresh and layout across supported launchers and screen sizes.
- [ ] Verify all settings persist and take effect during an active session, including metric/imperial updates.

## Phase 6 — Hardening and private device-test readiness
- [x] Current PR #20/#21 branch-head Rust formatting/tests/Clippy, Android unit tests/lint, emulator instrumentation tests, debug APK build, and artifact uploads passed. Exact commit SHAs and run IDs are recorded in `docs/IMPLEMENTATION_STATUS.md`.
- [ ] Install the CI-verified debug APK on the owner's Android phone and complete `docs/DEVICE_QA.md`.
- [ ] Fix blocking defects found during physical-device tests and rerun affected CI/device checks.
- [ ] Battery, thermal, long-duration, and Infinix/XOS tests pass.
- [ ] Complete the privacy/network review needed for private use, including map tiles and the selected Android TTS engine.

## Deferred public distribution (not part of current completion target)
- [ ] Public privacy-policy hosting, effective date, and support contact.
- [ ] Publisher keystore, signed release APK/AAB, and install/upgrade verification.
- [ ] Play Store icon, feature graphic, screenshots, listing, Data safety, rating, and target audience declarations.
- [ ] Publisher review and release approval.

## Approved extensions after core release gate
- [ ] Mountain Mode must include temperature information and trip-support functionality. Detailed data fields and UX behavior are not yet approved, so do not invent them during implementation.
- [ ] Smartwatch interoperability is a cross-brand goal only through integrations actually supported by the device/platform. Do not claim universal compatibility or invent device protocols.

## Definition of done

MTrack is ready for private owner testing when every PRD Initial Release behavior that can be verified in code is implemented, current branch-head CI and emulator instrumentation pass, and an installable debug APK is uploaded. The owner's actual phone tests determine final personal-use acceptance. Signed release artifacts, support contact, public privacy-policy hosting, store assets, and publishing remain deferred until public distribution is approved.


## Phase 4 — Restore original Smart GPS Tracker UI/UX
- [x] Inspect the untouched legacy app's real screen, component, and theme sources.
- [x] Restore the idle Home mode selector as the original 4×2 icon grid with red selection state.
- [x] Restore the optional journey-title input and pass it through the Android service into SQLite.
- [x] Rebuild the bottom navigation dock and active Home information hierarchy toward the legacy layout.
- [x] Port History, Journey Detail, Comparison, Statistics, and Settings source flows against the legacy source; see `docs/UI_UX_SPEC.md`.
- [x] Restore original typography assets.
- [ ] Complete screenshot-based visual regression and responsive checks on matching phone dimensions.
- [ ] Run screenshot-based visual regression on representative phone dimensions and all supported themes/languages.
- [ ] Pass full CI and emulator tests on the exact final commit.
- [ ] Complete physical-device tracking, background, recovery, TTS, widget, battery, and export QA.

Source-level screen restoration is complete; Phase 4 visual parity is not complete until screenshot comparisons and physical-device interaction checks have evidence. A build alone is not UI/UX acceptance.
