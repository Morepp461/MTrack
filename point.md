# MTrack — Project Progress & Engineering Log

> Living source of truth for approved features, fixes, implementation stages, QA evidence, and outstanding work.
> Update this file **before starting each implementation stage** (scope, acceptance criteria, risks) and **after completing each stage** (files/systems changed, tests, CI, device evidence, remaining issues). Never mark work complete without evidence.

## Project rules

1. MTrack is a faithful rebuild of **Smart GPS Tracker**, not a new product. Preserve the original feature set, interaction patterns, and UI/UX unless the owner explicitly approves a change.
2. Android app uses Rust for core tracking/domain logic with the existing Android/Kotlin integration where required. Do not rewrite or replace working subsystems without a demonstrated need.
3. Work on a dedicated branch for every stage. Run relevant tests, Android lint, Rust checks, instrumentation tests, and build checks before merging. Merge only after required CI passes.
4. Do not invent features, alter scope, or silently change product behavior. Record decisions and unresolved questions here.
5. Keep this log current before and after every stage. Include honest status labels: Planned, In Progress, Blocked, Implemented, CI Passed, Device Verified.
6. Automated CI is not physical-device QA. Do not claim device verification without actual device evidence.
7. Keep the initial-release exclusions unless explicitly approved. GPX import, cloud sync, smartwatch integrations, and other previously excluded capabilities stay excluded unless specifically approved. GPX export remains in scope.

## Product baseline

- Offline-first; journey data remains local on device.
- Transport modes: Walking, Running, Bicycle, Motorcycle, Car, Bus, Train, and Other/Custom.
- Multi-mode journeys, GPS tracking, background foreground service, elapsed-time tracking, pause/resume, auto-pause/resume, live map/dashboard.
- Spoken announcements (TTS), notifications, journey history/statistics/comparison.
- GPX/CSV/PDF/share-image export, home-screen widget.
- Indonesian and English; light, dark, and system themes.
- Recovery, privacy, and robust error handling.
- Refer to the original Smart GPS Tracker repository and PRD for exact parity details. Do not treat this summary as permission to simplify the original behavior.

## Workflow status at log creation

### Existing parity work

- **PR #24 — Settings/GPS/segment parity:** Open; branch `fix/restore-settings-parity`. Contains parity work for GPS validation, auto-pause/resume, journey segment persistence/recovery, and settings behavior. Do not consider merged to `main` until its required CI passes.
- **PR #25 — Custom transport mode state:** Open; branch `fix/tracking-service-custom-mode-state`, stacked on PR #24. Adds custom-mode state retention and an instrumentation test. Merge only after instrumentation passes.
- **PR #26 — QA documentation corrections:** Merged into PR #24's branch. Corrected release-scope checklist and documented schema v7, segment types, and auto-pause evidence rules.
- Previous PRs #19–#23 were reported merged into `main`. Verify GitHub state when needed.

## Owner-reported device feedback — 2026-12-10

The owner installed and tried the app and reported these issues:

1. **TTS elapsed-time wording — Confirmed by owner, fix planned.**
   - Current incorrect output example: `durasi nol nol, pukul satu lewat satu`.
   - Elapsed journey duration must never be spoken as a clock time or parsed using a time-of-day formatter.
   - Required semantic format: `durasi 0 jam, 1 menit, 30 detik` for an elapsed duration of 00:01:30.
   - The formatter must decompose elapsed seconds into hours, minutes, and seconds; use localized Indonesian/English unit labels and natural speech; handle zero values and hour/day boundaries consistently.
   - Add deterministic unit tests for 00:00:00, 00:00:01, 00:01:30, 00:59:59, 01:00:00, and multi-hour durations. Verify all TTS duration announcement call sites use the elapsed-duration formatter, not a wall-clock formatter.
   - Preserve existing TTS preferences and announcement cadence.

2. **Liquid Glass visual treatment — Not implemented; planned.**
   - Owner explicitly reports Liquid Glass is absent.
   - Audit the original Smart GPS Tracker UI and MTrack UI before changing components. Establish a reusable visual system (translucent surfaces, layered depth, restrained blur, fine borders/highlights, readable contrast, consistent elevation) and apply it consistently to the existing screens/components.
   - This is a visual parity/presentation implementation, not permission to redesign navigation, remove controls, or change workflows.
   - Must remain legible in light/dark themes and on Android devices where blur is expensive or unsupported; provide a graceful low-cost fallback.
   - Capture before/after screenshots and validate key screens on a physical device.

3. **Mountain Mode — Not implemented; newly approved by owner.**
   - Previously excluded from initial release; the owner's explicit request on 2026-12-10 supersedes that exclusion for this feature.
   - Research and inspect the original Smart GPS Tracker implementation/specification first. Preserve original behavior rather than inventing a new interpretation.
   - Define exact data inputs, UI, tracking effects, statistics, permissions, and offline behavior from source evidence before coding. If the original source does not define a behavior, document the gap and request a decision rather than guessing.
   - Add focused domain/unit tests and Android integration/UI coverage. Verify GPS/elevation behavior and battery impact on device.
   - Keep this feature isolated behind an explicit mode/setting only if that matches the original product behavior.

## Current implementation stages

### Stage 0 — Establish project log

- **Status:** Complete.
- **Completion evidence:** PR #27 merged into `fix/restore-settings-parity` (merge commit `6f135b55ec1bcf28319df624bb425b70fa01a0a4`).
- **Scope:** Add this `point.md` as the single living progress and decision log.
- **Acceptance:** File exists in repository; records project rules, existing PR state, owner feedback, feature acceptance criteria, and the required before/after update discipline.
- **Completion evidence:** PR merged and file visible on the integration branch.

### Stage 1 — Correct TTS elapsed-duration formatting

- **Status:** CI Passed; physical-device TTS verification pending.
- **Branch:** `fix/tts-elapsed-duration-speech` (PR #28, stacked on `fix/restore-settings-parity`).
- **Pre-work completed:** Traced MTrack `TrackingService.speakUpdate()`: elapsed milliseconds are passed to `formatDuration()`, which returns a clock-shaped `HH:MM:SS` string; that string is inserted directly into spoken text. This explains why the TTS engine reads it like a time rather than explicit elapsed units. The separate `MainActivity.formatDuration()` is a visual display formatter and must remain unchanged.
- **Original-source check:** Located the correct original repository, `Morepp461/Smart-GPS-Tracker-` (the repository name includes a trailing hyphen). Inspected `app/src/main/java/com/example/speech/JourneyTtsManager.kt` and `app/src/main/java/com/example/util/Formatters.kt` on `fix/smart-gps-final-ci`. Original TTS uses a spoken-duration formatter with hours/minutes but omits seconds; this MTrack fix follows the owner-approved requirement by explicitly speaking hours, minutes, and seconds.
- **Acceptance criteria:**
  - Elapsed duration is treated as a duration, never a time-of-day.
  - 90 seconds is spoken as `durasi 0 jam, 1 menit, 30 detik` (Indonesian example).
  - Hour/minute/second boundaries are correct and deterministic.
  - Indonesian and English output are natural and grammatically sensible.
  - All duration announcement paths share the correct formatter.
  - Regression tests cover zero, seconds, minutes, hour rollover, and multi-hour values.
- **Implementation plan:** Add a pure, deterministic spoken-duration formatter with Indonesian and English output; use it only in the TTS announcement path; preserve numeric/clock-style UI duration formatting. Test zero, seconds, minutes, hour rollover, and multi-hour durations.
- **Validation:** Rust CI run #913, Android CI run #879 (including Android unit tests, lint, and emulator instrumentation), and Debug APK run #414 all passed on commit `001ca71252e7b729a397b6c19b62e9532181e6b1`.
- **Physical-device status:** Pending owner installation and TTS playback verification; emulator CI is not physical-device evidence.
- **Post-work record:** Add final owner device retest status before closing the stage.

### Stage 2 — Implement Liquid Glass UI treatment

- **Status:** Implemented; CI and physical visual verification pending.
- **Branch:** `feat/liquid-glass-parity` (branched from PR #28 head `001ca71252e7b729a397b6c19b62e9532181e6b1`; stacked until the TTS integration branch is merged).
- **Original-source references inspected:** `Morepp461/Smart-GPS-Tracker-`, branch `fix/smart-gps-final-ci`, `app/src/main/java/com/example/ui/components/GlassComponents.kt` (`LiquidGlassCard` and `LiquidGlassNavigationBar`). The original uses 16 dp card shadow, 20 dp navigation shadow, multi-stop translucent gradients, a 42 dp specular top reflection, 1 dp horizontal highlight, and a dedicated transparent navigation surface. It explicitly avoids expensive real-time backdrop blur during GPS tracking.
- **MTrack audit:** `android/app/src/main/java/id/morepp/mtrack/MainActivity.kt` has a private `GlassPanel` used by dashboard, history, statistics, detail, settings, dialogs, and bottom navigation. Its current treatment is a two-stop vertical gradient and border only; it lacks the original shadow and specular/highlight layers. The bottom navigation is custom content inside `GlassPanel`, not the original dedicated navigation component.
- **Pre-implementation plan:** Port the original static gradient/shadow/reflection/highlight treatment into the shared MTrack `GlassPanel` and apply a navigation-specific glass wrapper to the existing bottom navigation. Preserve all content, callbacks, tab indices, route/tracking state, hit targets, and screen hierarchy. Do not introduce real-time blur or change navigation behavior. Keep theme-aware contrast and a low-cost non-blur fallback.
- **Implementation summary:** Updated the shared `GlassPanel` to use the original three-stop linear gradients, 16 dp shadow, translucent theme-aware edge, 42 dp specular top reflection, and 1 dp horizontal highlight. Added `GlassNavigationPanel` with the original two-stop navigation gradient, 20 dp shadow, translucent border, and top highlight; replaced only the existing bottom navigation wrapper. No runtime blur, new dependency, route/tracking logic, callbacks, navigation order, or screen content was changed.
- **Files changed:** `android/app/src/main/java/id/morepp/mtrack/MainActivity.kt`.
- **Tests added/updated:** None yet; visual work is presentation-only. Branch-head Android unit/instrumentation/lint/build and Rust CI are queued for verification after PR creation.
- **Physical-device evidence:** Pending light/dark screenshots and navigation interaction check on the owner device.
- **Acceptance criteria:**
- **Acceptance criteria:**
  - A consistent reusable Liquid Glass treatment exists and is used across the intended app surfaces.
  - Existing information architecture, controls, feature parity, and interaction behavior are preserved.
  - Light/dark/system themes remain readable and visually coherent.
  - Blur/transparency has a performance-safe fallback.
  - Screenshots document representative dashboard, tracking, history/detail, and settings states.
  - Android build, lint, tests, and physical visual review pass.
- **Post-work record:** Add visual implementation details, screen coverage, screenshots/evidence, performance notes, and CI/device results.

### Stage 3 — Restore Mountain Mode

- **Status:** Pre-implementation audit complete; implementation blocked until Stage 2 Android CI passes.
- **Branch:** 'feat/mountain-mode', branched from Liquid Glass PR #30 head 'e10bbf1adb1a5dbd77a3365136bdf6633c335ecf'. This is stacked on PR #30, itself stacked on PR #28.
- **Original-source references inspected:** Original repo 'Morepp461/Smart-GPS-Tracker-', draft PR #5 ('feat/audio-ducking-mountain-gpx-wearables'), 'docs/PRD-v2-feature-addendum.md' sections 2–3, 'app/src/main/java/com/example/model/DomainModels.kt', 'mountain/MountainMetrics.kt', 'mountain/TemperatureReading.kt', 'ui/components/MountainTelemetryCard.kt', 'ui/screens/HomeTrackingScreen.kt', and 'tracking/TrackingCoordinator.kt'.
- **Source status warning:** Original PR #5 is explicitly WIP/draft. Its Mountain UI, elevation/compass/temperature integration, tests, migrations, CI, and physical QA are incomplete. The addendum defines intended product behavior; partial code is evidence, not a production-ready implementation.
- **Original Hiking configuration:** max realistic speed 18 km/h; movement threshold 1.0 km/h; minimum displacement 2.5 m; MET 6.0. Preserve original ordering in the visible selector (Hiking before Train) while retaining MTrack's existing persisted mode IDs.
- **Original elevation algorithm parameters:** maximum vertical accuracy 20 m; low-pass weighting 35% new / 65% previous filtered altitude; 2.5 m gain/loss deadband. The source draft only tests poor-accuracy rejection and no-usable-altitude behavior. Its Mountain card currently passes null vertical accuracy into the summarizer, so that adapter is incomplete. MTrack must use its actually persisted vertical-accuracy values and add boundary, noise, gain/loss, ordering, and vertical-speed tests.
- **Required live/summary behavior:** dedicated Hiking mode separate from Walking; current/minimum/maximum altitude; cumulative ascent/descent; vertical speed only when enough valid samples exist; existing distance, duration, moving/stopped time, speed, GPS state and coordinates; informational compass; ambient temperature with explicit source and freshness. Missing/unreliable values must be shown as unavailable, never fabricated.
- **MTrack persistence audit:** 'JourneyDatabase.kt' already stores raw nullable altitude_m and vertical_accuracy_m in location_samples; 'TrackingService.kt' passes Android altitude and vertical accuracy. 'JourneySample' exposes both values, but the lightweight 'RoutePoint' projection omits them. Existing elevation_gain_m is derived from raw samples using a separate 3 m rule; do not overwrite raw samples or silently change historical elevation calculations. Database is schema v7; any new environmental/derived metadata requires additive migration and migration tests.
- **Stable mode-ID contract:** Kotlin/Rust/FFI currently map Walking=0, Running=1, Bicycle=2, Motorcycle=3, Car=4, Bus=5, Train=6, Other/Custom=7. Add Hiking as ID 8; never insert it before Train in persisted enums or shift IDs. Update RustJourneyEngine, TrackingService bounds, JNI mapping, both Rust enums/conversions, GPS thresholds, UI selector/display mapping, stats, calorie MET mapping, and labels/icons. Imported journeys remain Other/Custom (7).
- **Temperature source contract:** The original draft's only implemented source is Android TYPE_AMBIENT_TEMPERATURE. Register it only while Hiking is active, persist source and measurement timestamp, and mark readings stale after 30 minutes. If no genuine ambient sensor exists, show Unavailable. The original addendum mentions weather providers, but no provider has been selected or integrated; do not add network calls, credentials, wearable readings, or battery/device thermal readings in this stage.
- **Compass contract:** Use Android TYPE_ROTATION_VECTOR while the Hiking dashboard is visible. Show unavailable if the sensor is absent or reports unreliable accuracy. Label heading informational, not guaranteed navigation.
- **Scope exclusions:** No GPX route progress, route following, smartwatch/Health Connect, heart-rate integration, weather network integration, or cloud service in this stage. Offline GPS tracking must remain unchanged.
- **Pre-implementation plan:** After Stage 2 CI passes, implement a pure elevation summarizer and focused tests; add additive environmental-sample persistence and algorithm-version metadata; add Hiking ID 8 through Kotlin/Rust/FFI; add a Hiking telemetry card using real accepted samples, ambient sensor source/time, and compass; then update history/detail summary and physical QA documentation. No implementation before this audit is recorded.
- **Acceptance criteria:** Stable old IDs; Hiking thresholds match source; valid raw GPS samples and old journeys remain intact; filtered elevation and gain/loss use source parameters and real vertical accuracy; no false temperature or compass values; offline operation; Indonesian/English and light/dark parity; schema migration from v7; Rust/unit/lint/instrumentation/APK CI; physical-device GPS/elevation/compass/temperature/battery verification.
- **Post-work record:** Record source references, schema changes, algorithm version, UI paths, tests, CI, battery/GPS observations, and physical-device evidence.
## Stage tracking template

Copy this section for every new stage and update it before implementation begins:

### Stage N — [Name]

- **Status:** Planned / In Progress / Blocked / Implemented / CI Passed / Device Verified
- **Owner-approved scope:**
- **Original-source references inspected:**
- **Branch / PR:**
- **Pre-implementation plan:**
- **Acceptance criteria:**
- **Risks / dependencies:**
- **Implementation summary:**
- **Files and components changed:**
- **Tests added/updated:**
- **Validation results:** Rust / Android unit / lint / instrumentation / APK / manual
- **Physical-device evidence:**
- **Outstanding issues:**
- **Next stage:**

## Release readiness gates

Do not label MTrack ready for general use until all applicable gates are satisfied:

- [ ] Required parity fixes and approved features are implemented.
- [ ] Rust checks and tests pass.
- [ ] Android unit tests and lint pass.
- [ ] Android instrumentation tests pass.
- [ ] Debug/release build succeeds as appropriate; release signing is separately verified.
- [ ] No unresolved blocker or known regression remains.
- [ ] Physical-device QA passes on the owner's Android device, including GPS, background/screen-off behavior, XOS battery restrictions, TTS, auto-pause/resume, recovery, exports, widget, themes, and language.
- [ ] Owner confirms the reported issues are resolved.
- [ ] This file reflects the final evidence and remaining limitations.

## Change history

- **2026-12-10:** Initial project log created. Recorded owner-reported TTS duration bug, missing Liquid Glass implementation, and newly approved Mountain Mode. Established mandatory pre-stage and post-stage documentation updates.

- **2026-12-10 update:** Corrected the original repository reference after discovering its exact name includes a trailing hyphen. Recorded source findings for original TTS, Liquid Glass, and the WIP Mountain Mode addendum/PR #5.

- **2026-12-10 source audit:** Verified the original Smart GPS Tracker's Liquid Glass component implementation and the WIP Mountain Mode addendum/partial code. Recorded exact visual primitives, Hiking thresholds, elevation-filtering constants, and MTrack's stable mode-ID constraint before feature implementation.


- **2026-12-10 Stage 2 pre-work:** Created `feat/liquid-glass-parity` and documented the original component behavior, MTrack gaps, scope boundaries, and acceptance criteria before implementation. TTS branch CI is fully green; physical-device TTS verification remains outstanding.

- **2026-12-10 Stage 2 implementation update:** Ported the original Liquid Glass card and navigation primitives into MTrack. CI and physical-device screenshot/interaction verification remain pending; this is not yet marked complete.

- **2026-12-10 Stage 3 pre-work:** Created 'feat/mountain-mode' and completed the source-to-MTrack integration audit before implementation. Implementation is intentionally held until Stage 2 Android instrumentation and CI finish.
