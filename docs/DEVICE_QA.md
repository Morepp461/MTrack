# MTrack Physical Device QA Checklist

This checklist is an execution record, not evidence that a test has already passed. Complete it on the actual target device and attach build SHA, Android version, device model, and notes before private-test acceptance. Public release checks are deferred.

## Test record

- Build version:
- Git commit SHA:
- Device model:
- Android version:
- OEM / firmware version:
- Test date:
- Tester:

## Installation and permissions

- [ ] Install the debug or release APK from a clean state.
- [ ] Launch the app without a crash.
- [ ] Confirm no account, sign-in, or unrelated permission is requested.
- [ ] Start a journey and verify location permission is requested in context.
- [ ] Deny location permission and verify tracking does not start and the explanation is clear.
- [ ] Grant precise location first and verify notification permission is requested separately afterward on Android 13+.
- [ ] Deny notification permission and verify tracking can still start with a clear explanation of notification limitations.
- [ ] Grant precise location and verify GPS acquisition status is shown.
- [ ] Revoke location permission while idle and verify the next start attempt handles it safely.

## Journey modes and GPS

Run a separate short journey for each mode:

- [ ] Walking
- [ ] Running
- [ ] Bicycle
- [ ] Motorcycle
- [ ] Car
- [ ] Bus
- [ ] Train
- [ ] Other / Custom

For each suitable mode:

- [ ] Confirm the first valid GPS fix does not create a distance spike.
- [ ] Confirm distance increases only from accepted GPS samples.
- [ ] Confirm current speed is unavailable when there is insufficient GPS data and clears no later than 15 seconds after the last valid fix; verify the notification also removes the stale speed.
- [ ] Confirm maximum speed ignores rejected GPS spikes.
- [ ] Confirm GPS status transitions through acquiring, good, weak, and unavailable as conditions change.
- [ ] Confirm a system wall-clock adjustment does not reverse route order or corrupt elapsed time.
- [ ] Change transport mode during a journey and confirm the journey remains continuous with separate history segments.
- [ ] Open journey details and verify every mode segment is listed in chronological order with its start/end timestamps.

## Original GPS behavior parity

Run this section on the same phone/build used for the rest of device QA. Compare MTrack results with the original Smart GPS Tracker using equivalent route conditions; do not use fabricated journey history as evidence.

- [ ] Confirm Balanced rejects fixes worse than 55 m accuracy and High Accuracy rejects fixes worse than 35 m.
- [ ] Confirm a first valid fix records the route origin with zero distance; a reliable sensor speed may initialize moving-state without adding distance.
- [ ] Confirm a short walking displacement above the original `max(accuracy × 0.45, 3 m)` floor is not systematically discarded.
- [ ] Confirm displacement below the effective floor with low sensor speed is rejected as stationary drift.
- [ ] Confirm a valid sample below the movement threshold adds zero distance and does not increase moving time.
- [ ] Confirm mode-specific thresholds and speed ceilings for all eight modes.
- [ ] Stand still outdoors for 10 minutes; record any distance added, moving time, rejected-sample count, and GPS accuracy.
- [ ] Walk a measured short route (at least 500 m); compare MTrack distance with a measured reference and the original app under similar conditions.
- [ ] Repeat in an urban/obstructed environment and record weak-signal behavior.
- [ ] Verify current/average/maximum speed do not retain rejected spikes.
- [ ] Verify pause/resume and mode changes create route breaks without adding distance across gaps.

GPS parity execution record:

- MTrack commit SHA:
- Original Smart GPS Tracker commit SHA:
- Device model / Android / OEM firmware:
- GPS profile:
- Transport mode:
- Route/environment:
- Reference distance:
- MTrack distance:
- Original app distance:
- Stationary test distance delta:
- Notes / screenshots:

## Stopwatch and pause behavior

- [ ] Start, pause, resume, and stop a journey.
- [ ] Confirm Stop requires an explicit confirmation.
- [ ] Confirm Total Time, Moving Time, Stopped Time, and Paused Time remain distinct.
- [ ] Leave the device stationary long enough to trigger Auto Pause.
- [ ] Resume movement and verify Auto Resume waits for the configured confirmation samples.
- [ ] Confirm duplicate, poor-accuracy, and implausible GPS fixes reset Auto Pause stationary evidence rather than counting as stationary.
- [ ] Confirm Auto Pause resets the GPS anchor, paused-interval fixes are not drawn as route points, and Auto Resume starts a separate route segment after two moving confirmations.
- [ ] Disable Auto Pause and verify stationary samples do not pause the journey.
- [ ] Disable Auto Resume and verify an automatically paused journey does not resume by itself.
- [ ] Press Manual Pause while a location callback is pending and verify no extra route distance is added.
- [ ] Change mode while paused and verify the segment history remains valid.
- [ ] Pause manually, move a short distance, resume, and verify the route map, PDF/PNG, GPX, and CSV start a separate route segment instead of drawing/counting a line across the pause gap.
- [ ] Change transport mode and verify the first accepted point in the new mode begins a separate route segment.

## Background, screen-off, and recovery

- [ ] Start tracking and switch to another app.
- [ ] Start tracking and lock the screen for at least 10 minutes.
- [ ] Verify the ongoing notification remains present and updates in place.
- [ ] Verify notification Pause / Resume actions.
- [ ] Tap notification Stop and confirm a confirmation dialog opens; Cancel must keep tracking active, while confirming must finish and save the journey.
- [ ] Verify the app-open notification action.
- [ ] Enable Battery Saver and record any OS/OEM restrictions.
- [ ] Simulate process termination using an approved test method; reopen MTrack and verify Recover / Finish / Discard. Selecting Recover must restart GPS tracking automatically, exclude downtime, and use a fresh route origin.
- [ ] After several GPS fixes, terminate the process and recover; verify saved route points, distance, durations, and average speeds agree without losing the last committed sample.
- [ ] Verify the first accepted GPS point after recovery begins a new route segment and no line bridges the process/device downtime.
- [ ] Restart the device, open MTrack, verify interrupted-session recovery resumes GPS tracking automatically, then record another sample and confirm downtime is excluded, the first fix creates a route break without a distance spike, and the combined route, latest-sample summary, journey segment timeline, elevation gain, and exports remain in insertion order across the elapsed-realtime reset.
- [ ] Confirm downtime while the process or device was unavailable is not counted as moving time.
- [ ] Confirm force-stop and power-off limitations are communicated honestly.

## Notifications and text-to-speech

- [ ] Confirm one ongoing notification is updated instead of creating a new notification every minute.
- [ ] Change the app language while tracking and verify notification title, status, actions, and channel labels use the selected language.
- [ ] Test Indonesian TTS when the voice is available.
- [ ] Test English TTS when the voice is available.
- [ ] Test each supported announcement interval.
- [ ] Test selectable duration, distance, current speed, moving-time average speed, total-duration average speed, and maximum speed fields; verify both live average values update and persist independently.
- [ ] Test pause/resume announcements.
- [ ] Confirm TTS can be disabled while the visual notification remains active.
- [ ] Confirm speech does not overlap itself.
- [ ] Verify music is ducked and returns to its prior level when the Android audio-focus policy permits.
- [ ] Record unavailable voice, mute, and Do Not Disturb limitations without treating them as app defects.

## Maps, history, and statistics

- [ ] Confirm the map displays the current route and start/latest markers when online.
- [ ] Confirm the live map appends all newly recorded GPS samples between refreshes and keeps separate polylines at route-break boundaries.
- [ ] Open History while a journey is active and verify the active journey is not exposed to destructive history actions; after finishing, verify it appears without leaving/reopening the screen.
- [ ] Confirm GPS recording and stopwatch continue when internet is unavailable.
- [ ] Confirm visible OpenStreetMap attribution is not obscured.
- [ ] Confirm history is newest first by actual save order, remains after app relaunch, and does not reorder if the system clock changes.
- [ ] Open journey details and verify route, start/end timestamps, start/end coordinates, statistics, and every transport-mode segment with its start/end time and ACTIVE / PAUSED_MANUAL / PAUSED_AUTO label.
- [ ] Rename a journey and edit its notes.
- [ ] Compare two journeys and verify all comparison fields.
- [ ] Delete a journey and verify its route samples and segments are deleted.
- [ ] With no active journey, use Delete all journeys and verify all journey rows, route samples, and segments are removed; verify the action is blocked while a journey is active.
- [ ] Confirm speed and elevation graphs handle missing data as Unavailable.
- [ ] Confirm calorie estimates are labelled as rough estimates and unsupported modes show Unavailable.

## Import, export, and sharing

- [ ] Import a valid GPX, inspect its route preview, cancel once to confirm no journey is inserted, then confirm import and verify the History list and detail explicitly label it as Imported GPX, not a live GPS recording.
- [ ] Import a GPX containing multiple `trkseg` elements and verify each segment remains disconnected in the preview and saved route.
- [ ] Reject malformed, oversized, invalid-coordinate, or non-chronological GPX input with a clear message.
- [ ] Export GPX and open it in a compatible viewer; verify metadata preserves whether the journey was imported, multiple route segments remain separate, and timestamps remain chronological after any system clock adjustment.
- [ ] Export CSV and open it in a spreadsheet; verify the `journey_source` column distinguishes imported GPX from MTrack GPS recordings and `route_break_before` marks separate route segments as documented in `docs/CSV_FORMAT.md`.
- [ ] Export PDF and inspect pagination, units, route, notes, and imported-source label.
- [ ] Share a PNG summary and confirm it is not clipped and carries the correct source label.
- [ ] Confirm export and sharing do not upload journey data to an MTrack server.

## Settings, widgets, and device behavior

- [ ] Test Indonesian and English UI.
- [ ] Test Light, Dark, and System themes.
- [ ] Test metric and imperial units across dashboard, history, notification, TTS, reports, and widgets.
- [ ] Test Balanced and High Accuracy GPS profiles.
- [ ] Verify Balanced cadence slows at low speed and tightens at higher speed, High Accuracy remains more responsive, Auto Pause still detects stationary samples, and Manual Pause stops GPS callbacks.
- [ ] Test keep-screen-on preference.
- [ ] Test Auto Pause and Auto Resume settings during an active session.
- [ ] Test small and large widgets on the device launcher.
- [ ] Confirm widgets show actual persisted tracking state and refresh after pause/resume/stop.
- [ ] Test storage nearly full and confirm safe error handling without silent data loss.
- [ ] Measure battery use and device temperature during a 60-minute journey.
- [ ] Repeat background, notification, widget, and recovery tests on Infinix/XOS firmware.

## Privacy and network review

- [ ] Verify no MTrack account, cloud sync, analytics SDK, advertising SDK, or app-owned location upload endpoint exists.
- [ ] Verify GPS tracking, timing, persistence, and calculations work without internet.
- [ ] Verify map requests are limited to tiles needed for the visible map.
- [ ] Verify the OpenStreetMap tile User-Agent identifies MTrack and the cache honours provider expiry headers.
- [ ] Verify no journey route is transmitted to the tile provider as an app-owned upload.
- [ ] Review the selected Android TTS engine's own privacy behavior.
- [ ] For private testing, review local storage and third-party map/TTS behavior. Public privacy-policy hosting, support contact, and effective date are deferred until public distribution is planned.

## Private test sign-off

- [ ] All blocking defects resolved.
- [ ] All failed tests have documented retest evidence.
- [ ] No unresolved data-loss or privacy blocker remains.
- [ ] The debug APK build SHA matches the CI-verified branch head.

## Public distribution sign-off (deferred)

- [ ] Public privacy policy, support contact, publisher keystore, signed release artifact, store declarations, and distribution approval are completed only if public distribution is later approved.

A successful emulator run does not replace this physical-device checklist.
