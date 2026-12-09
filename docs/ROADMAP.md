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
- [ ] Confirm all current branch-head CI jobs green.
- [ ] Confirm a debug APK artifact from the current branch head.

## Phase 2 — Journey and GPS engine
- [x] GPS coordinate/range validation, accuracy checks, duplicate rejection, mode-aware plausibility filtering, and distance calculation.
- [x] Multi-mode journey segments for all eight modes.
- [x] Manual pause/resume/stop and monotonic elapsed-time accounting.
- [x] Separate moving, stopped, and paused time.
- [x] Auto-pause and auto-resume confirmation logic.
- [x] Stationary duplicate fixes drive Auto Pause; queued callbacks after Manual Pause cannot add route distance.
- [x] Stale current speed is cleared after 30 seconds without a valid GPS fix.
- [x] Avoid route-distance bridging across manual pauses and interrupted recovery.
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
- [x] Additive v1-to-v3 database migrations and instrumentation coverage.
- [x] Interrupted-session Recover/Finish/Discard flow.
- [ ] Verify process-death/reboot recovery on physical devices.
- [ ] Verify permission revocation, GPS outage, low-storage, and OEM background restrictions.

## Phase 4 — Maps, history, analytics, and sharing
- [x] Live OpenStreetMap basemap and current route overlay.
- [x] History list and journey detail with route map.
- [x] Saved journey detail maps frame the complete route bounds.
- [x] Route ordering uses monotonic elapsed time rather than wall-clock time.
- [x] Confirmed delete-all journeys action removes all local journey records, GPS samples, and segments, and is blocked while a journey is active.
- [x] Rename, notes, delete, compare, and text sharing.
- [x] GPX import and export, including route preview, explicit confirmation, off-main-thread parsing/persistence, and visible imported-source labeling across history, GPX metadata, CSV, PDF, and share image.
- [x] CSV export with summary and sample validation fields.
- [x] PDF report and shareable PNG summary.
- [x] Speed and elevation graphs for the latest journey.
- [ ] Verify map, history, graph, PDF, image, GPX, and CSV flows on physical devices.
- [ ] Verify all PRD summary fields and timestamp presentation.
- [ ] Finish calorie estimate behavior with no fabricated personal inputs.

## Phase 5 — Settings and widgets
- [x] Indonesian/English UI and Light/Dark/System themes.
- [x] GPS profile and auto-pause/resume controls.
- [x] TTS frequency, language, spoken-field, pause announcement, and test voice settings.
- [x] Separate small and large home-screen widgets backed by actual local tracking state.
- [ ] Verify widget refresh and layout across supported launchers and screen sizes.
- [ ] Verify all settings persist and take effect during an active session, including metric/imperial updates.

## Phase 6 — Hardening and private device-test readiness
- [ ] Current branch-head Android CI, emulator instrumentation tests, debug APK build, and artifact upload all pass. Rust formatting, tests, and Clippy passed on the latest validation commit; verify the exact run and commit before marking this complete.
- [ ] Physical GPS, background, screen-off, notification, TTS, auto-pause, recovery, and widget test matrix passes using `docs/DEVICE_QA.md`.
- [ ] Battery, thermal, long-duration, and Infinix/XOS tests pass.
- [ ] Complete the privacy/network review needed for private use, including third-party map tiles and the selected TTS engine.
- [ ] Install the debug APK on the owner's Android phone and complete `docs/DEVICE_QA.md`.
- [ ] Fix all blocking defects found in physical-device testing and rerun relevant CI and device checks.
- [ ] Record battery, thermal, long-duration, and Infinix/XOS results.

## Deferred public distribution (not part of current completion target)
- [ ] Public privacy-policy hosting, effective date, and support contact.
- [ ] Publisher-managed signing key, signed release APK/AAB, and install/upgrade verification.
- [ ] Play Store icon, feature graphic, screenshots, listing, Data safety, rating, and target audience declarations.
- [ ] Publisher review and release approval.

## Approved extensions after core release gate
- [ ] Mountain Mode must include temperature information and trip-support functionality. Detailed data fields and UX behavior are not yet approved, so do not invent them during implementation.
- [ ] Smartwatch interoperability is a cross-brand goal only through integrations actually supported by the device/platform. Do not claim universal compatibility or invent device protocols.

## Definition of done

MTrack is ready for private owner testing when every PRD Initial Release behavior that can be verified in code is implemented, current branch-head CI and emulator instrumentation pass, an installable debug APK is uploaded, and the APK is available for physical-device QA. The final personal-use acceptance decision depends on the owner's actual phone tests. Public signing, support contact, store/legal assets, and publishing remain deferred.
