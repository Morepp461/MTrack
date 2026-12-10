# GPS parity audit: Smart GPS Tracker → MTrack

Date: 2026-12-10

## Authority and scope

The original implementation in `Morepp461/Smart-GPS-Tracker-` is the behavioral source of truth for the rebuild. The PRD is the acceptance authority. MTrack keeps Android platform integration in Kotlin and the deterministic GPS/journey domain engine in Rust.

This document records source-level parity work. It does not claim physical-device accuracy or release readiness.

## Original validator behavior

Compared with `app/src/main/java/com/example/location/LocationValidator.kt`, the original validator:

1. Rejects invalid coordinates and fixes outside the selected profile's accuracy ceiling (Balanced 55 m; High Accuracy 35 m). GPS status remains ACQUIRING until a first fix exists, is GOOD at accuracy ≤25 m, and becomes WEAK only after an existing fix is older than 25 seconds.
2. Uses the first valid fix as the route origin and may initialize moving-state from a reliable Android sensor speed.
3. Rejects non-monotonic wall-clock timestamps and duplicate points below 0.5 m when less than 1.5 seconds apart.
4. Calculates geodesic distance and implied speed; rejects mode-specific implausible jumps above 115% of the mode's realistic speed ceiling.
5. Calculates the stationary-noise floor as `max(horizontalAccuracy × 0.45, mode.minDisplacementMeters)`.
6. Treats a sample as stationary drift only when displacement is below that floor and either reliable sensor speed is below the mode movement threshold, or (when sensor speed is unavailable) implied speed is below 1.5 times that threshold.
7. Otherwise selects reliable sensor speed when available, falls back to implied speed, clamps it to the mode ceiling, and classifies movement when speed reaches the mode threshold OR displacement reaches the accuracy floor.
8. Keeps a four-sample moving-speed smoothing window. A rejected stationary-drift sample leaves that window intact. An accepted non-moving sample contributes zero distance and zero speed and resets the speed window.

## Transport-mode threshold parity

The original `DomainModels.kt` and Rust `TransportMode` definitions match:

| Mode | Maximum realistic speed (km/h) | Movement threshold (km/h) | Minimum displacement (m) |
|---|---:|---:|---:|
| Walking | 18 | 1.2 | 3.0 |
| Running | 35 | 2.0 | 3.5 |
| Bicycle | 85 | 2.5 | 4.0 |
| Motorcycle | 200 | 3.2 | 5.0 |
| Car | 240 | 3.2 | 5.0 |
| Bus | 160 | 3.2 | 5.0 |
| Train | 380 | 3.5 | 6.0 |
| Other / Custom | 350 | 2.5 | 4.0 |

## Auto Pause/Resume parity

The original `AutoPauseController.kt` treats only accepted samples and `STATIONARY_NOISE_DRIFT` rejections as stationary evidence. Duplicate, poor-accuracy, invalid-coordinate, timestamp, and implausible-jump rejections reset the stationary/moving hysteresis. Auto Pause requires three stationary samples over 20 seconds; timer-tick fallback still requires three samples and a latest stationary sample no older than 20 seconds. Auto Resume requires two moving samples after the GPS validator is reset at auto-pause.

MTrack's Rust journey engine and Android service now mirror these rules: invalid/duplicate fixes do not create stationary evidence; auto-pause resets the GPS anchor and speed smoothing; accepted route samples during the auto-paused interval are not persisted as route points; route breaks are marked at pause/resume boundaries; and auto-paused duration remains stopped time. Interrupted-session recovery resumes tracking after the user selects Recover, excludes downtime, and starts from a fresh GPS origin.

## MTrack parity changes

The Rust implementation in `rust/gps-engine/src/lib.rs` now restores the original 45% accuracy scaling and the original stationary/moving classification. All eight mode speed ceilings, movement thresholds, and minimum displacements were compared with the original `DomainModels.kt` and match. It also restores first-fix sensor-speed initialization and the accepted-zero-distance result for a valid sample that does not meet movement criteria.

MTrack intentionally retains monotonic elapsed-realtime ordering for sample sequencing and journey timing. This is a platform-hardening difference from the original validator's wall-clock delta; it avoids clock-change corruption and is consistent with the PRD's monotonic stopwatch requirement. Epoch timestamps remain persisted for display/export.

The MTrack Rust filter's mode thresholds and speed ceilings must continue to be checked against the original `TransportMode` definitions whenever those source values change. Profile ceilings must remain 35 m for High Accuracy and 55 m for Balanced.

## Regression coverage added or updated

- First fix can initialize movement from a reliable sensor speed without adding route distance.
- A walking displacement above the original scaled accuracy floor can count as movement.
- Low sensor speed plus small displacement is rejected as stationary drift.
- Sensor-speed behavior below the full reported accuracy radius follows the original validator.
- Mode-specific movement thresholds remain distinct; a sample can be valid but non-moving only where the original rule allows it.
- Rejected stationary-drift samples preserve the original four-sample speed smoothing history; an accepted non-moving sample resets it.
- GPS status thresholds match the original: ACQUIRING until the first fix, GOOD at 25 m or better, and WEAK more than 25 seconds after an existing fix.
- Existing tests continue to cover duplicate points, implausible jumps, coordinate validity, train-speed handling, sensor-speed smoothing, and monotonic timestamp behavior.

## Required validation before merge

- [ ] Rust format, unit tests, and Clippy pass on the exact final branch head.
- [ ] Android CI, JNI native compilation, emulator instrumentation, and Debug APK build pass on the exact final branch head.
- [ ] Compare original Kotlin and Rust outcomes using equivalent deterministic sample fixtures across all eight modes and both GPS profiles.
- [ ] Run outdoor physical-device tests in walking, running, bicycle, motorcycle, car, bus, and train scenarios.
- [ ] Verify stationary drift does not materially inflate distance or moving time during a stationary 10-minute test.
- [ ] Verify short genuine walking displacement is not systematically discarded.
- [ ] Verify weak GPS, urban multipath, sensor-speed spikes, wall-clock changes, and pause/resume boundaries.
- [ ] Record device model, Android version, build SHA, route conditions, and observed distance/time deltas in the device QA record.

## Important interpretation

Source parity is not a claim that GPS is physically exact. GPS accuracy depends on device hardware, satellite visibility, Android location provider behavior, and environment. The release gate is measured device evidence, not merely passing unit tests.
