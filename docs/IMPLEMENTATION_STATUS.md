# MTrack Implementation Status

This document separates code implementation from verified behavior. A feature is not release-ready merely because its UI or source code exists.

## Implemented in source

- [x] Native Android application shell using Kotlin and Jetpack Compose.
- [x] Home, History, Statistics, and Settings navigation.
- [x] Indonesian/English interface selection and Light/Dark/System themes.
- [x] Eight journey modes: Walking, Running, Bicycle, Motorcycle, Car, Bus, Train, Other/Custom.
- [x] Multi-mode journey segments; mode can be changed while tracking or paused.
- [x] Rust GPS engine with coordinate/range checks, accuracy validation, duplicate filtering, mode-aware plausibility checks, and Haversine distance.
- [x] Rust journey engine with monotonic elapsed-time accounting, separate moving/stopped/paused time, manual pause/resume/stop, auto-pause, and auto-resume confirmation.
- [x] Stationary duplicate GPS fixes contribute to stopped-time detection and can trigger Auto Pause; manual-pause callbacks are rejected without changing route distance.
- [x] Current speed becomes unavailable after 30 seconds without a valid GPS fix; the Android service advances the Rust clock every 5 seconds and refreshes the notification when stale speed is cleared. A Rust regression test covers the engine threshold.
- [x] JNI bridge between Kotlin and Rust.
- [x] Android location foreground service using the platform GPS provider and precise-location permission.
- [x] Tracking commands, GPS callbacks, Rust engine operations, and SQLite writes are serialized on a dedicated service HandlerThread rather than the Android main thread.
- [x] Balanced and High Accuracy GPS profiles with adaptive 1–7 second sampling cadence based on motion and auto-pause state; manual pause removes GPS callbacks and stationary detection retains zero minimum-distance filtering.
- [x] GPS state labels: Acquiring, Good, Weak, Unavailable.
- [x] Live dashboard displays current speed, moving-time average speed, total-duration average speed, and maximum speed; moving and total averages are persisted separately. Widgets and notification retain the moving-average field.
- [x] Ongoing notification with journey status, duration, distance, current/average speed, Pause/Resume, Stop, and app-open action.
- [x] Notification Stop opens the same explicit confirmation flow as the dashboard; cancelling does not stop the active journey.
- [x] Location and notification permissions are requested in stages; tracking starts only after precise location is granted, while notification denial is explained without blocking a user-requested journey.
- [x] TTS with configurable 1/2/5-minute frequency, language, spoken fields, pause announcements, test voice, and transient audio-focus ducking; automatic speech requires granted audio focus and a supported selected locale, and releases focus on completion, interruption, or error.
- [x] Local SQLite persistence for journeys, samples, and transport segments.
- [x] Each valid GPS sample and its derived journey snapshot are committed in the same SQLite transaction, preventing route samples from getting ahead of recovered distance/time totals after a crash.
- [x] Additive database migrations through schema version 3; rejected GPS samples retain a validation status/reason and are excluded from route rendering.
- [x] Interrupted-session prompt with Recover, Finish, and Discard. Recovery starts paused and excludes interruption downtime; manual resume clears the previous route anchor to avoid connecting across the pause gap. A stale 90-second service heartbeat and boot-count change are detected as interruption candidates.
- [x] Live OpenStreetMap raster basemap, GPS route overlay, start/latest markers, attribution, and app-identifying User-Agent.
- [x] History list, detail dialog with route map and metrics, rename, notes, delete confirmation, two-journey comparison, and text sharing.
- [x] History/detail map frames the saved route bounds instead of remaining at the default map center.
- [x] Route points, latest-sample lookup, journey segments, elevation accumulation, and exports use database insertion order, preserving append order across wall-clock changes and elapsed-realtime resets after device reboot.
- [x] GPX export normalizes point timestamps to remain chronological after wall-clock rollback, using monotonic elapsed-time deltas when available; calorie estimates return Unavailable when a segment duration becomes invalid due to clock rollback.
- [x] Users can transactionally delete an individual journey or all saved journeys, GPS samples, and transport segments after confirming; delete-all is blocked while a journey is active.
- [x] GPX export and GPX import through Android document pickers, with route preview, explicit import confirmation, parsing/persistence on an IO dispatcher, and a visible Imported GPX source label in history/details and GPX/CSV/PDF/PNG exports.
- [x] CSV export with journey summary and GPS sample/validation columns.
- [x] PDF journey report and shareable PNG summary image through scoped FileProvider cache access.
- [x] Separate small and large Android home-screen widgets showing actual local tracking status, duration, distance, and speed metrics.
- [x] Statistics screen with route-derived speed/elevation graphs and elevation-gain summary for the latest journey.
- [x] Release signing configuration that reads publisher-managed CI environment variables; no signing key is stored in the repository.
- [x] Release workflow requires all publisher signing secrets, validates the upload keystore, and builds both signed AAB and installable release APK; it fails closed rather than uploading an unsigned artifact.
- [x] Draft privacy policy, terms, Play Store listing, release checklist, and release AAB workflow.

## Automated validation evidence

- [x] Rust formatting, unit tests, and Clippy passed on commit `aac4d65d602bef269b3d724a3bfc0bd2b8645775`; subsequent commits on this branch changed Android/Kotlin, database, and documentation files only.
- [x] Rust regression tests cover stationary duplicate samples triggering Auto Pause and queued GPS callbacks after Manual Pause.
- [x] Android instrumentation coverage added for route ordering when the wall clock moves backward.
- [x] Android instrumentation coverage added for atomic deletion of all journey records, samples, and segments.
- [x] Rust Android native library cross-compilation passed in the Android workflow associated with that validation.
- [x] A previous Android workflow failed because several declared AndroidX dependency versions were not published. Dependencies were corrected to published stable versions; the resulting Android build still needs a fresh successful run.
- [x] Instrumentation/unit coverage exists for fresh database persistence, v1-to-v3 migration, GPX import persistence, GPX parsing, PDF/share-image rendering, multi-mode segment ordering, history order after wall-clock rollback, atomic individual/all-journey deletion, separate live average speeds, explicit interruption, stale-heartbeat recovery, and chronological GPX timestamps. These tests still need a successful current emulator run.
- [x] The first branch-head Android CI attempt passed Rust checks, Android unit tests, and lint, but emulator instrumentation could not start because the hosted Linux runner had no KVM and the emulator rejected software acceleration without explicit TCG opt-in. The CI workflow now enables `ANDROID_I_WANT_MY_TCG=yes` and allows a longer emulator boot window; this correction still requires a new green run.
- [x] A subsequent CI run showed AGP 9.6.0 was not resolvable from the configured repositories. The build toolchain is reset to published AGP 9.4.0, its Gradle 9.6.0 requirement, and Compose compiler 2.2.10 matching AGP 9.4's built-in Kotlin Gradle Plugin default; a fresh green CI run is still required.
- [ ] Current branch-head Android CI must pass Rust checks, Android unit tests/lint, emulator instrumentation tests, debug APK build, and artifact upload.
- [ ] Confirm the final branch-head commit and its exact CI run before marking CI complete.

## Not yet verified on a physical device

- [ ] JNI library loading and Rust calls on physical arm64 Android hardware.
- [ ] Outdoor GPS accuracy, urban/weak-signal behavior, and all eight transport modes.
- [ ] Screen-off/background tracking and Android foreground-service behavior.
- [ ] Notification action behavior on the device and Android version.
- [ ] TTS voice availability, audio ducking, pause announcements, mute/DND limitations.
- [ ] Auto-pause/auto-resume hysteresis in real movement.
- [ ] Process termination, interrupted-session recovery, and reboot recovery.
- [ ] Map tile availability, route camera behavior, and poor-network behavior.
- [ ] Widget rendering and refresh on supported launchers.
- [ ] Battery drain, thermal behavior, long-duration sessions, and Infinix/XOS restrictions.
- [ ] Install, upgrade, and uninstall behavior on the target device.

## Remaining product/release work

- [x] Calculate a rough mode-weighted calorie estimate from moving time using a disclosed generic 70 kg reference profile; unsupported/custom modes remain Unavailable.
- [x] Calculate elevation gain from reliable accepted altitude pairs with a noise deadband; GPX imports calculate gain from available elevation points.
- [ ] Verify start/end timestamp presentation and all journey summary fields against the PRD.
- [ ] Add/verify additional end-to-end tests for notification controls, tracking lifecycle, recovery, and export/share flows.
- [ ] Execute the physical-device test matrix in `docs/DEVICE_QA.md`; the checklist is prepared but no physical-device result is claimed.
- [ ] Complete privacy/network review for third-party map tiles and the selected Android TTS engine.
- [ ] Review and publish the privacy policy at a public URL; add a monitored support email and effective date.
- [ ] Prepare final store icon/feature graphic/screenshots and complete Play Console declarations.
- [ ] Configure the publisher's upload key as GitHub Actions secrets and build a signed release AAB.
- [ ] Install and test the signed release build before store submission.
- [ ] Review approved extensions such as Mountain Mode and smartwatch interoperability separately from the original PRD Initial Release gate.

## Important platform limitations

- Journey recording is local-first. The app does not implement an MTrack account, cloud sync, advertising, or an MTrack-operated location upload endpoint.
- Online OpenStreetMap tile requests require internet and disclose the requested map tiles and device network metadata to the tile provider. This is separate from uploading a recorded journey.
- Recovery is offered when the app next opens; Android/OEM restrictions mean the app must not promise uninterrupted tracking after force-stop, device power-off, or system denial.
- Calorie estimates are not medical measurements. If required personal inputs are unavailable, the UI must say Unavailable rather than fabricate a number.

## Additional QA documentation

- Physical-device execution checklist: `docs/DEVICE_QA.md`.

## Release gate

MTrack is not complete or publish-ready until every PRD Initial Release acceptance criterion is implemented, the current branch-head CI passes, physical-device QA passes, a signed release artifact installs successfully, and publisher/store requirements are complete.
