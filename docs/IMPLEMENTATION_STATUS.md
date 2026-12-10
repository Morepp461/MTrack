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
- [x] Live stopwatch snapshot cadence is 1 second; the Compose client already polls persisted tracking state every 1 second.
- [x] Port original AutoPauseController semantics: 20-second stationary delay, 3 fresh stationary samples to pause, 2 moving confirmation samples to resume, and auto-paused time counted as stopped time rather than manual pause time. Timer ticks do not bypass the stationary-sample requirement.
- [x] Port the original Smart GPS Tracker LocationValidator rules into Rust: mode-specific movement thresholds, minimum displacement floors, realistic speed ceilings, the original 45%-of-reported-accuracy stationary-noise floor, reliable Android sensor-speed handling, first-fix speed initialization, and Balanced/High Accuracy accuracy limits. Valid non-moving samples add zero distance and zero speed. Exact rules and intentional monotonic-clock difference are recorded in `docs/GPS_PARITY_AUDIT.md`; physical GPS behavior remains unverified.
- [x] Stationary duplicate GPS fixes contribute to stopped-time detection and can trigger Auto Pause; manual-pause callbacks are rejected without changing route distance.
- [x] Current speed becomes unavailable after 12 seconds without a valid GPS fix; the Android service advances the Rust clock every 1 second and refreshes the notification when stale speed is cleared. A Rust regression test covers the 12-second engine threshold.
- [x] JNI bridge between Kotlin and Rust.
- [x] Android location foreground service using the platform GPS provider and precise-location permission.
- [x] Tracking commands, GPS callbacks, Rust engine operations, and SQLite writes are serialized on a dedicated service HandlerThread rather than the Android main thread.
- [x] Balanced and High Accuracy GPS profiles with adaptive 1–7 second sampling cadence based on motion and auto-pause state; manual pause removes GPS callbacks and stationary detection retains zero minimum-distance filtering.
- [x] GPS state labels: Acquiring, Good, Weak, Unavailable.
- [x] Live dashboard displays current speed, moving-time average speed, total-duration average speed, and maximum speed; moving and total averages are persisted separately. Widgets and notification retain the moving-average field.
- [x] Ongoing notification with journey status, duration, distance, current/average speed, localized Pause/Resume, Stop, and app-open action; notification channel and text refresh after language changes.
- [x] Notification Stop opens the same explicit confirmation flow as the dashboard; cancelling does not stop the active journey.
- [x] Location and notification permissions are requested in stages; tracking starts only after precise location is granted, while notification denial is explained without blocking a user-requested journey.
- [x] TTS with configurable 1/2/5-minute frequency, language, spoken fields, pause announcements, test voice, and transient audio-focus ducking; automatic speech requires granted audio focus and a supported selected locale, and releases focus on completion, interruption, or error.
- [x] Local SQLite persistence for journeys, samples, and transport segments.
- [x] Each valid GPS sample and its derived journey snapshot are committed in the same SQLite transaction, preventing route samples from getting ahead of recovered distance/time totals after a crash.
- [x] Additive database migrations through schema version 7; rejected GPS samples retain a validation status/reason and are excluded from route rendering. Accepted samples carry a persisted route-break marker, and a journey/sample index supports efficient incremental map updates. Version 7 adds persisted ACTIVE / PAUSED_MANUAL / PAUSED_AUTO journey segment types.
- [x] Interrupted-session prompt with Recover, Finish, and Discard. Recovery resumes tracking like the original app, excludes interruption downtime, resets the GPS anchor, and starts a new route segment at the first accepted post-recovery sample. A live service-instance check, stale 90-second heartbeat, and boot-count change detect interrupted sessions.
- [x] Live OpenStreetMap raster basemap, GPS route overlay, start/latest markers, attribution, and app-identifying User-Agent.
- [x] History list, detail dialog with route map and metrics, rename, notes, delete confirmation, two-journey comparison, and text sharing.
- [x] History/detail map frames the saved route bounds instead of remaining at the default map center; live route updates append only new sample rows instead of rescanning the full journey every refresh.
- [x] Live map, route preview, speed graph, PDF/PNG share route, GPX, and CSV preserve route-segment boundaries so no straight line is drawn across a manual pause/recovery gap.
- [x] Settings, map markers, notification content, and notification channel labels respect the selected Indonesian/English language.
- [x] Route points, incremental route deltas, latest-sample lookup, journey history, journey segments, elevation accumulation, and exports use database insertion order, preserving append order across wall-clock changes and elapsed-realtime resets after device reboot.
- [x] GPX export preserves multiple track segments and manual-pause/recovery/mode-change route breaks; export normalizes point timestamps to remain chronological after wall-clock rollback, using monotonic elapsed-time deltas when available. Calorie estimates return Unavailable when a segment duration becomes invalid due to clock rollback. GPX import is excluded from the initial release and is not exposed in the MTrack UI.
- [x] Users can transactionally delete an individual journey or all saved journeys, GPS samples, and transport segments after confirming; delete-all is blocked while a journey is active.
- [x] GPX export through Android document picker. No GPX import action or Imported GPX source label is part of the initial-release UI.
- [x] CSV export with journey summary, GPS sample/validation columns, and documented `route_break_before` markers (`docs/CSV_FORMAT.md`).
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
- [x] Instrumentation/unit coverage exists for fresh database persistence, v1-to-v5 migration, PDF/share-image rendering, multi-mode segment ordering, history order after wall-clock rollback, atomic individual/all-journey deletion, separate live average speeds, explicit interruption, stale-heartbeat recovery, and chronological GPX timestamps, GPX multi-track-segment export, route-break persistence and distance/elevation isolation, and incremental route-delta sample ordering. The CI workflow retains connected-test HTML/XML reports on every run so failures can be diagnosed accurately.
- [x] The first branch-head Android CI attempt passed Rust checks, Android unit tests, and lint, but emulator instrumentation could not start because the hosted Linux runner had no KVM and the emulator rejected software acceleration without explicit TCG opt-in. The CI workflow now enables `ANDROID_I_WANT_MY_TCG=yes` and allows a longer emulator boot window; this correction still requires a new green run.
- [x] A subsequent CI run showed the Compose compiler plugin marker for Kotlin 2.2.10 could not be resolved by the runner. The build now uses the published Kotlin Compose compiler plugin 2.5.0 with AGP 9.4.0 and Gradle 9.6.0; Kotlin's compatibility matrix supports this AGP/Gradle range. A fresh green CI run is required before accepting the toolchain.
- [x] Current PR #21 branch-head Android CI passed Rust checks (33 Rust unit tests: 16 GPS + 17 journey), Android unit tests/lint, emulator instrumentation (26/26 tests passed), and artifact upload on `9d0681d1aca84128574439880c6f104f9b26c030` (Android CI run `48340304881`).
- [x] Current PR #21 branch-head Android CI uploaded its debug APK after the 26/26 emulator tests passed (run `48340304881`; artifact `mtrack-debug-apk`, ID `16304169770`, 20,806,627 bytes).
- [x] The dedicated PR #21 Debug APK workflow also passed (run `48340304680`; artifact `mtrack-debug-apk-preview`, ID `16301064881`, 20,806,631 bytes).
- [x] PR #20 base branch Android CI passed on `b41272e4364d512deed8ccec383316b8bad0b5ed` (run `48340277599`); debug APK artifact passed (run `48340277632`).
- [x] Rust CI passed on PR #20 commit `b41272e4364d512deed8ccec383316b8bad0b5ed` (run `48340277606`) and PR #21 commit `9d0681d1aca84128574439880c6f104f9b26c030` (run `48340304537`).
- [x] Exact tested branch-head and workflow run IDs recorded. The PR #21 Android-CI debug APK SHA-256 is `9c0df2f05071ee46145a2bed4d6e0e30b58bee6ad2724ae099880a8b5126bee8` (contains `arm64-v8a` and `x86_64` Rust JNI libraries).

## Not yet verified on a physical device

- [ ] Re-run the GPS parity regression matrix against the updated Rust filter on a real Android device; record short-displacement walking behavior and stationary-drift distance delta.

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
- [ ] Verify start/end timestamp presentation and all journey summary fields against the PRD on device.
- [ ] Expand end-to-end coverage for notification controls, tracking lifecycle, recovery, and export/share flows beyond the current database/export instrumentation coverage.
- [ ] Execute the physical-device test matrix in `docs/DEVICE_QA.md`; the checklist is prepared but no physical-device result is claimed.
- [ ] Complete privacy/network review for third-party map tiles and the selected Android TTS engine.
- Public privacy-policy hosting, effective date, and support contact are deferred until public distribution is planned.
- Store icon/feature graphic/screenshots and Play Console declarations are deferred until public distribution is planned.
- Publisher keystore, signed release APK/AAB, and release install/upgrade testing are deferred until private device testing is accepted and public distribution is approved.
- [ ] Keep Mountain Mode and smartwatch interoperability out of the initial release unless the owner explicitly approves them.

## Important platform limitations

- Journey recording is local-first. The app does not implement an MTrack account, cloud sync, advertising, or an MTrack-operated location upload endpoint.
- Online OpenStreetMap tile requests require internet and disclose the requested map tiles and device network metadata to the tile provider. This is separate from uploading a recorded journey.
- Recovery is offered when the app next opens; Android/OEM restrictions mean the app must not promise uninterrupted tracking after force-stop, device power-off, or system denial.
- Calorie estimates are not medical measurements. If required personal inputs are unavailable, the UI must say Unavailable rather than fabricate a number.

## Additional QA documentation

- Physical-device execution checklist: `docs/DEVICE_QA.md`.

## Current private-test completion gate

MTrack is ready for private owner testing when every PRD Initial Release behavior that can be verified in code is implemented, current branch-head CI and emulator instrumentation pass, and an installable debug APK is uploaded. The owner's actual phone tests are still required to verify GPS accuracy, background/screen-off behavior, recovery, TTS, widgets, battery, and Infinix/XOS behavior. A signed release artifact, support email, public privacy-policy hosting, store assets, and publishing are intentionally not required for this phase.


## UI/UX rebuild parity work (2026-12-09)

- [x] Located and inspected the original Smart GPS Tracker repository and its actual Compose screen/component/theme sources.
- [x] Replaced the MTrack idle Home screen's dropdown-based mode selection with the original 4×2 transport icon grid, red selected state, optional journey title, multi-mode hint, and prominent Start action.
- [x] Added end-to-end persistence of the optional journey title through the start intent, foreground service, and local SQLite journey row.
- [x] Reworked the live Home screen composition and navigation dock toward the original information hierarchy and visual treatment.
- [ ] Validate this branch head with current Rust CI, Android CI, emulator instrumentation, and APK artifact workflows.
- [x] Restore source-level History, Journey Detail, Comparison, Statistics, and Settings flows based on the untouched legacy Compose implementation; see `docs/UI_UX_SPEC.md`.
- [x] Restore the original typography font assets.
- [ ] Complete screenshot-by-screenshot visual comparison for History, Journey Detail, Comparison, Statistics, and Settings on matching phone viewport dimensions.
- [ ] Verify custom font scaling/fallback and responsive behavior on the physical Android device.
- [ ] Complete physical-device QA on the owner's Android device. This cannot be inferred from CI.

The source-level UI port is implemented, but visual screenshot parity and physical-device interaction QA remain open. MTrack is not yet declared ready for daily use or public release.

## GPS parity follow-up (2026-12-10)

- [x] Created branch `fix/strict-smart-gps-parity-qa` from the latest stacked UI/tracking/documentation branch.
- [x] Restored the original 45% accuracy-scaled displacement floor and original movement classification in the Rust GPS filter.
- [x] Restored original first-fix reliable sensor-speed initialization without adding route distance.
- [x] Added/updated Rust regression cases for first-fix speed, short walking displacement, low-speed stationary drift, and mode-specific movement thresholds.
- [x] Added `docs/GPS_PARITY_AUDIT.md` documenting source behavior, deliberate monotonic-time handling, and required validation.
- [ ] Latest branch-head Android CI and Debug APK workflows must pass before this branch is eligible for merge.
- [ ] Physical-device GPS parity and full device QA remain mandatory and have not been performed by CI.


## Settings parity follow-up (2026-12-10)

- [x] Restore the original notification interval options: 1, 5, 10, 30, and 60 minutes.
- [x] Schedule notification refresh by elapsed journey-duration buckets, independently from the one-minute TTS cadence.
- [x] Remove the added Imperial selector from Settings and keep the user-facing unit system metric.
- [x] Add pure notification interval scheduling helpers and unit tests for interval normalization and bucket boundaries.
- [ ] Current branch-head Android unit tests, lint, emulator instrumentation, and debug APK build must pass.
- [ ] Verify live interval changes, post-recovery interval state, and same-notification updates on a physical device.
- [ ] Finish exact Settings screenshot comparison and TTS engine status parity.
- Details: `docs/SETTINGS_PARITY_AUDIT.md`.

- [x] Restore original GPS speed-window behavior: a rejected stationary-drift fix does not clear the four-sample smoothing history; an accepted non-moving fix does.

- [x] Restore original GPS status thresholds: GOOD at ≤25 m accuracy and WEAK after more than 25 seconds without a fix; add boundary tests.
- [x] Keep GPS status ACQUIRING until a first fix exists; apply the original 25-second stale threshold only after a fix has been received.

- [x] Restore original Auto Pause hysteresis: only valid non-moving or stationary-drift samples count; invalid/duplicate/poor-accuracy/jump samples reset evidence; three recent samples and the 20-second threshold are required even on timer fallback.
- [x] Reset the GPS validator at Auto Pause, require two post-origin moving samples to resume, omit paused-interval fixes from route history, and mark route breaks at pause/resume boundaries.
- [ ] Physical-device Auto Pause/Resume, route-break, and stopped-time validation remains open.

- [x] Restore automatic tracking after the user selects Recover; the service restarts GPS updates while excluding the interrupted downtime and preserving a route break.

- [x] Restore ACTIVE, PAUSED_MANUAL, and PAUSED_AUTO journey segment records, show their labels in journey details, and exclude paused segments from calorie weighting. SQLite schema v7 adds the segment type additively; v6 rows migrate as ACTIVE.
- [x] Add instrumentation coverage for pause-segment persistence and v6→v7 migration.
