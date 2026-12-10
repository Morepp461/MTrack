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

- **Status:** Planned; source behavior located, implementation scope audit required.
- **Branch:** Dedicated feature branch after Stage 2 and the required pre-implementation documentation update.
- **Original-source references:** Original repo `Morepp461/Smart-GPS-Tracker-`, WIP draft PR #5 (`feat/audio-ducking-mountain-gpx-wearables`), `docs/PRD-v2-feature-addendum.md` sections 2–3, `app/src/main/java/com/example/mountain/MountainMetrics.kt`, `TemperatureReading.kt`, `ui/components/MountainTelemetryCard.kt`, and `ui/screens/HomeTrackingScreen.kt`.
- **Source status warning:** Original PR #5 is explicitly WIP/draft and says Mountain Mode UI, elevation/compass/temperature implementation, tests, database migrations, CI, and physical QA are not complete. Treat the addendum as the feature requirement source and the code as partial reference, not as a finished implementation.
- **Required behavior found:** Dedicated Hiking/Mountain activity mode separate from generic Walking; live current/min/max altitude, cumulative elevation gain/loss, vertical speed only with sufficient valid samples, existing journey distance/time/speed/GPS metrics, coordinate readout, reliable compass heading, and ambient temperature with source/freshness. Preserve raw altitude and vertical accuracy; derive filtered elevation separately; reject/down-weight poor vertical accuracy; suppress stationary oscillation; show unavailable rather than invent values. Compass must gracefully degrade and be described as informational. Temperature must never use battery/device thermal readings as ambient; supported sources and freshness must be labeled. Offline tracking must remain functional.
- **Original partial implementation findings:** Original feature branch adds `TransportMode.HIKING` with max speed 18 km/h, movement threshold 1.0 km/h, minimum displacement 2.5 m, and MET 6.0; it also adds `MountainMetrics` with 20 m vertical-accuracy ceiling, 35% new-sample low-pass weighting, and 2.5 m elevation deadband. The original draft tests only poor-accuracy filtering and no-usable-altitude behavior, so these algorithms/tests must be expanded before porting.
- **MTrack integration findings:** MTrack already persists nullable altitude and vertical accuracy in `location_samples` and passes Android altitude/vertical accuracy from `TrackingService`. The current `RoutePoint`/dashboard projection does not yet carry vertical accuracy. Existing mode IDs 0–7 are in use, with `7` reserved for Other/Custom in Kotlin, SQLite, and Rust. Preserve every existing ID; add Hiking as a new stable ID (candidate 8) rather than inserting it and shifting Train/Other. Verify the JNI conversion and every mode label/icon/filter/statistic path before coding.
- **Scope guard:** Optional GPX route progress is not part of this stage because GPX import/route following remains separately excluded from MTrack's initial-release scope. Wearable/Health Connect integrations are also not silently included by this Mountain Mode request; they require their own explicitly scoped integration stage. The addendum's temperature source hierarchy must be implemented honestly, with unsupported sources shown as unavailable until a source integration is approved and implemented. Weather-provider selection is unresolved; do not add network calls or credentials without documenting the provider, privacy implications, attribution, and offline behavior first.
- **Pre-work:** Audit MTrack altitude persistence and vertical-accuracy availability, mode model/UI selectors, dashboard/detail/history models, sensor permissions, and temperature source capabilities. Record any missing provider decision before adding external weather networking.
- **Post-work record:** Record source references, agreed behavior, data model/API/UI changes, tests, battery/GPS observations, CI, and device verification.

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
