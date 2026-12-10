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

- **Status:** Implemented; CI passed; physical-device visual verification pending.
- **Branch / PR:** `feat/liquid-glass-parity`, PR #30 (draft), stacked on PR #28. PR #29's actual head is `e10bbf1adb1a5dbd77a3365136bdf6633c335ecf`; 
- **Original-source references inspected:** `Morepp461/Smart-GPS-Tracker-`, branch `fix/smart-gps-final-ci`, `app/src/main/java/com/example/ui/components/GlassComponents.kt` (`LiquidGlassCard` and `LiquidGlassNavigationBar`).
- **Implementation:** Shared `GlassPanel` now uses the original three-stop translucent gradient, 16 dp shadow, theme-aware translucent edge, 42 dp specular top reflection, and 1 dp horizontal highlight. Added `GlassNavigationPanel` with the dedicated two-stop gradient, 20 dp shadow, translucent border, and top highlight. Bottom navigation wrapper only was replaced; content, callbacks, tab order, hit targets, tracking, and route behavior are preserved. No runtime blur or new dependency.
- **Files changed:** `android/app/src/main/java/id/morepp/mtrack/MainActivity.kt`.
- **Validation:** Rust CI run `48464020862` passed; Android CI run `48464020856` passed, including unit tests, lint, emulator instrumentation, and debug build.
- **Physical-device evidence:** Pending owner review of light/dark screenshots, font scale, representative surfaces, and bottom-navigation interactions. Emulator CI is not physical-device evidence.
- **Acceptance criteria:** Reusable original Liquid Glass treatment; existing behavior unchanged; light/dark/system readability; no expensive live blur; physical screenshot and interaction review remains outstanding.
- **Post-work record:** Implementation and CI are complete. Do not close this stage until physical-device visual review is recorded.

### Stage 3 — Restore Mountain Mode

- **Status:** Implemented; Rust and Android CI passed; installable debug APK produced; physical-device sensor and interaction verification remains pending.
- **Branch / PR:** `feat/mountain-mode`, branched from PR #30 head `e10bbf1adb1a5dbd77a3365136bdf6633c335ecf`. The PR must target `feat/liquid-glass-parity` so the stack remains PR #28 → PR #30 → Mountain Mode.
- **Original-source references inspected:** `Morepp461/Smart-GPS-Tracker-`, draft PR #5 (`feat/audio-ducking-mountain-gpx-wearables`), `docs/PRD-v2-feature-addendum.md` sections 2–3, `DomainModels.kt`, `MountainMetrics.kt`, `TemperatureReading.kt`, `MountainTelemetryCard.kt`, `HomeTrackingScreen.kt`, and `TrackingCoordinator.kt`.
- **Source status warning:** Original PR #5 is WIP/draft, not a complete reference implementation. MTrack follows its approved product behavior and verified source parameters, not unfinished integration code.
- **Stable mode IDs:** Walking=0, Running=1, Bicycle=2, Motorcycle=3, Car=4, Bus=5, Train=6, Other/Custom=7 remain unchanged. Hiking is added as ID 8 through Kotlin, Rust journey/GPS engines, JNI, service mode bounds, selectors, history, statistics, and labels. Visible selector order is Hiking before Train while persisted IDs are stable.
- **Original Hiking configuration:** max realistic speed 18 km/h; movement threshold 1.0 km/h; minimum displacement 2.5 m; MET 6.0.
- **Elevation algorithm:** Pure `MountainMetrics` uses maximum vertical accuracy 20 m, 35% new-sample / 65% prior-filtered low-pass weighting, and 2.5 m deadband. It derives filtered altitude, min/max, cumulative gain/loss, and vertical speed without mutating raw GPS samples. Vertical speed uses the full elapsed interval from the last deadband anchor, not only the immediately preceding GPS sample; this corrects a timing defect inherited from the original partial implementation while preserving its filter parameters. Poor/invalid accuracy, invalid altitude, duplicate timestamps, and noise are filtered. Algorithm version 1 is stored on Mountain journeys.
- **Database:** Schema upgraded additively from v7 to v8. Raw altitude and vertical accuracy remain in `location_samples`; new `ambient_temperature_samples` stores timestamp, Celsius value, and source. Existing historical elevation calculations and journey rows are not overwritten. Migration tests verify old journey/sample retention and the new schema.
- **Temperature:** Register only Android `TYPE_AMBIENT_TEMPERATURE` while Hiking is active; persist real phone ambient readings with timestamp/source; throttle redundant samples; mark readings stale after 30 minutes. No ambient sensor means Unavailable. Battery/device thermal values are never used. No weather provider has been approved, so no weather network calls, credentials, or invented readings are added.
- **Compass:** Android `TYPE_ROTATION_VECTOR` while the Hiking dashboard is visible. Heading is shown only at medium-or-better sensor accuracy; missing/unreliable sensors show Unavailable. The UI explicitly labels it informational, not a navigation guarantee.
- **UI:** Dedicated Hiking selector option, live elevation/gain/loss/vertical-speed telemetry, ambient temperature/source/freshness/update time, coordinates, compass, and a historical hiking summary for journeys containing a Hiking segment. Existing distance, duration, speed, GPS state, and map remain unchanged.
- **Tests added:** Mountain elevation unit tests cover accuracy boundary, unusable data, ordering/deduplication, stationary noise, ascent/descent, vertical speed across multiple samples since the elevation anchor, temperature freshness, and invalid accuracy. Database instrumentation tests cover altitude acceptance/rejection, ambient source persistence/cascade deletion, algorithm version, and legacy-to-v8 migration preservation. Rust tests cover Hiking movement thresholds, speed limit, journey segment retention, and JNI ID mapping.
- **Scope exclusions:** No GPX route progress/following, smartwatch/Health Connect, heart-rate integration, weather network integration, or cloud service. These remain separate scope items and do not block the three agreed MTrack jobs.
- **Validation:** Latest PR head `a356a8c51eeb8ed804538b7dafe09f8b3f4f46c4`: Rust checks run `48493599440` passed; Android/Rust integration run `48493599531` passed, including Rust Android library build, Rust checks, Android unit tests, lint, emulator instrumentation, debug APK build, and artifact upload. Debug APK artifact ID `16376912602` (`mtrack-debug-apk`, 20,851,428 bytes; artifact SHA-256 `9d88a0400b585e449b9327e654a136868b33d004a6392367b8e602c1b855b9c8`). This latest-head validation supersedes the earlier `4496bd9...` validation record.
- **Physical-device evidence:** Pending on the owner's Android device: GPS altitude quality, compass calibration/heading, ambient sensor availability, stale state, battery impact, and Indonesian/English light/dark UI. Emulator tests cannot prove physical sensor availability or outdoor accuracy.
- **Acceptance criteria:** Stable old IDs and journeys; source-aligned Hiking GPS settings; raw samples preserved; filtered elevation uses actual vertical accuracy; unavailable sensor values are never fabricated; offline tracking remains intact; Indonesian/English and light/dark parity; schema migration from v7; Rust/unit/lint/instrumentation/APK CI; physical sensor verification.
- **Post-work record:** Implementation, final branch-head CI, and debug APK artifact are complete. The PR remains draft and the release-readiness gate remains open until physical-device QA and owner confirmation are recorded.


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
- [x] Rust checks and tests pass on final Mountain head (`48491357813`).
- [x] Android unit tests and lint pass on final Mountain head (`48491357779`).
- [x] Android emulator instrumentation tests pass on final Mountain head (`48491357779`).
- [x] Installable debug APK builds and is uploaded (`mtrack-debug-apk`, artifact `16375498730`); production release signing has not been configured or verified.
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

- **2026-12-10 Stage 3 implementation:** Added Hiking mode ID 8, source-aligned GPS thresholds and elevation filtering, additive v8 persistence, honest ambient-temperature sensor reporting, compass, live and historical telemetry, and regression tests. Fixed the inherited vertical-speed interval defect by timing from the last elevation anchor; added a multi-sample regression test. Final head commit `4496bd9ef7aa78d48f29b156146c8a50fae4f3eb` passed Rust run `48491357813` and Android run `48491357779`; debug APK artifact `16375498730` was produced. Physical-device QA and owner confirmation remain outstanding; do not merge the stack yet.

- **2026-12-10 Stage 3 latest-head revalidation:** Rechecked PR #31 at `a356a8c51eeb8ed804538b7dafe09f8b3f4f46c4`. Rust checks `48493599440` and Android/Rust integration `48493599531` both passed; emulator instrumentation and debug APK build/upload passed. Latest APK artifact `16376912602`. PR #31 remains draft; physical-device GPS/elevation/compass/ambient-sensor and battery verification is still pending.
