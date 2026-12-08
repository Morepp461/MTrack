# MTrack — Product Requirements Document

**Product:** MTrack  
**Former name:** Smart GPS Tracker  
**Developer:** Morepp  
**Platform:** Android  
**Languages:** Bahasa Indonesia and English  
**Storage:** Local device storage  
**Distance:** km  
**Speed:** km/h  
**Monetization:** Free, no advertisements  
**Architecture direction:** Kotlin Android shell + Rust core

## 1. Product overview

MTrack is an Android application for recording and monitoring journeys in real time using GPS. It supports walking, running, bicycle, motorcycle, car, bus, train, and custom/other transport modes.

MTrack must calculate distance, total duration, moving time, stopped time, speed, route geometry, and journey statistics; retain a live journey while in the background and with the screen off when Android permits; and provide minute-based notifications and optional text-to-speech (TTS).

The application is offline-first. GPS tracking, stopwatch, distance calculations, local persistence, and statistics must work without internet. Internet is only needed for features that inherently require it, such as loading an online map.

## 2. Journey modes and multi-mode journeys

Users must select a transport mode before starting. Supported modes:
- Walking
- Running
- Bicycle
- Motorcycle
- Car
- Bus
- Train
- Other / Custom

One journey may contain multiple transport segments. Users can change the active mode without ending the journey. Each segment records its mode and start/end timestamps.

## 3. GPS tracking requirements

The location pipeline must:
- Receive periodic coordinates and timestamps.
- Record horizontal accuracy, altitude, vertical accuracy, speed, and bearing when available.
- Calculate distance and speed from validated samples.
- Persist accepted samples locally.
- Work without internet.
- Detect GPS drift, inaccurate coordinates, implausible movement, duplicate points, invalid timestamps, weak GPS, and GPS outages.
- Avoid distance spikes caused by bad samples.
- Use transport-mode-aware plausibility checks. A single universal speed threshold is prohibited because trains and road vehicles have different movement profiles.

GPS profiles:
- **Balanced** (default): balance accuracy and battery use.
- **High Accuracy:** prioritize accuracy at higher battery cost.

GPS states: Acquiring GPS, GPS Good, GPS Weak, GPS Unavailable.

## 4. Journey stopwatch and state

Controls: Start, Pause, Resume, Stop, Auto Pause, Auto Resume.

Track separately:
- Total Time: elapsed wall-independent journey duration from start, including pauses.
- Moving Time: validated moving intervals.
- Stopped Time: stationary intervals while the journey remains active.
- Paused Time: manually or automatically paused intervals, with manual and automatic causes distinguishable.

Use a monotonic time source for elapsed-time accounting. Stopwatch operation must not depend on UI lifecycle.

## 5. Background tracking and recovery

A location foreground service is mandatory. It owns location collection, engine updates, time accounting, persistence coordination, notifications, and TTS coordination. UI is a client of the active journey, not its owner.

Tracking should continue when the user changes apps, locks the phone, turns the screen off, or returns to the home screen, subject to Android and device-vendor restrictions.

Persist active-session state and location samples regularly. On app launch, detect interrupted sessions and offer Recover, Finish, or Discard. Implement reboot recovery only through Android-permitted mechanisms. Never claim tracking continues while the phone is powered off or when Android blocks service startup.

Test device compatibility, including Infinix/XOS background and battery restrictions.

## 6. Live map and dashboard

Live map:
- Current position, recorded route, start point, latest point, and finish point.
- Route-aware camera framing.
- Route map in journey details.
- Online map loading may require internet; tracking must not.

Dashboard:
- Total duration and distance.
- Current, average, and maximum speed.
- Moving and stopped time.
- GPS status and active transport mode.
- Live map.
- Pause, Resume, Stop.
- Stop requires confirmation.
- Do not show fabricated speed when GPS data is insufficient.

## 7. Notifications

Maintain one ongoing notification while tracking. Update it every minute without creating a new notification each time.

Show duration, distance, current and average speed, tracking state, and controls for Pause/Resume, Stop, and opening the app. Paused state must be explicit.

## 8. Text-to-speech

Optional TTS reads journey duration, distance, current speed, average speed, and relevant pause/stopped announcements every minute.

Settings: enable/disable, Indonesian/English, test voice, selectable spoken fields, and pause announcements. Use Android TextToSpeech. Prevent overlapping utterances, avoid intentionally interrupting calls, and respect voice/engine availability. TTS may be disabled without disabling visual notifications. TTS is not guaranteed when device mute, DND, or unavailable voice settings prevent playback.

**Approved extension:** when TTS speaks, request audio focus with ducking behavior so music volume is temporarily lowered rather than intentionally stopped. Restore normal audio focus/volume behavior after speech. Respect Android audio-focus policy and other apps.

## 9. Auto pause and auto resume

Both features are user-configurable. Auto Pause detects sustained lack of movement; Auto Resume detects consistent movement. Require multiple validated samples and hysteresis to prevent GPS drift from causing repeated toggles. Keep manual pause and automatic pause distinguishable in state and stored events.

## 10. Journey statistics

Per journey:
- Total distance and duration.
- Moving, stopped, and paused time.
- Average speed over moving time.
- Average speed over total duration.
- Maximum validated speed.
- Speed graph and elevation graph.
- Estimated calories, clearly labelled as an estimate, not a medical measurement.
- Start/end location and timestamps.

If a statistic cannot be calculated reliably, show Unavailable instead of inventing a value. Maximum speed must use validated GPS data.

## 11. History and comparison

Persist completed journeys locally, newest first. Users can view details and route maps, rename journeys, add/edit notes, delete journeys, compare journeys, and share summaries.

Comparison fields: distance, total duration, moving time, average speed, maximum speed, transport mode, and date.

## 12. Export and sharing

All exports are local:
- GPX: route coordinates and timestamps.
- CSV: documented statistics and location-sample columns.
- PDF: journey summary, statistics, optional map, and notes.
- Share Image: summary image with key statistics and optional route.

Use Android Storage Access Framework and Android Sharesheet. Avoid broad storage permissions. Never upload journey data automatically.

**Approved extension:** GPX import. Imported tracks must be validated, previewed, and stored as imported journey data without silently presenting them as a live GPS-recorded session.

## 13. Home-screen widgets

Small widget: tracking status, stopwatch, distance.  
Large widget: stopwatch, distance, current speed, average speed, and app shortcut.

Widgets must show actual persisted session state. Widget actions must obey Android restrictions on starting foreground services.

## 14. UI, navigation, themes, and language

Visual direction: dark minimalist + light minimalist + sporty black/red + selective liquid-glass surfaces. Base palette black/gray, red accent, white text; no excessive neon.

Themes: Light, Dark, System Default.  
Languages: Bahasa Indonesia and English, changeable in Settings.

Primary navigation:
1. Home
2. History
3. Statistics
4. Settings

The Rust rebuild must preserve the previously approved Smart GPS Tracker screen structure, user flows, and visual behavior. Do not redesign or remove UI/UX elements without explicit approval. The old application and supplied screenshots/designs are the visual source of truth; generic reference imagery is not.

## 15. Additional approved scope

The following items were separately agreed in project discussion and are retained as approved extensions beyond the original PRD:
- Mountain Mode with relevant trip/environment information, including temperature where a supported data source is available. Clearly show when network/data is unavailable; do not fabricate conditions.
- Smartwatch interoperability across brands only through supported platform/vendor integrations. Compatibility must be documented per integration; do not promise universal support.
- TTS audio ducking as described in section 8.
- GPX import as described in section 12.

These extensions must not compromise offline GPS tracking or the original release acceptance criteria.

## 16. Technical architecture requirements

- Android native application.
- Kotlin + Jetpack Compose for Android UI and framework integration.
- Rust for portable domain/core engines.
- UniFFI Kotlin bindings as the preferred typed boundary between Kotlin and Rust; JNI may be used only where UniFFI cannot express a required Android-specific boundary.
- Android Fused Location Provider / platform location APIs for sensor access.
- Android Foreground Service with location type for background tracking.
- Android TextToSpeech and audio focus APIs.
- Room/SQLite for local persistence; DataStore for preferences.
- Jetpack Glance or current supported Android widget APIs.
- Map provider abstraction.
- Kotlin coroutines for Android-side asynchronous work.
- Rust core must not depend on Android UI or Android lifecycle.

## 17. Data model

Journey: ID, name, initial mode, start/end timestamps, status, distance, total/moving/stopped/paused durations, average/max speed, elevation summary, calorie estimate, start/end coordinates, notes.

Location sample: ID, journey ID, latitude, longitude, timestamp, horizontal accuracy, altitude, vertical accuracy, speed, bearing, validation status, rejection reason.

Journey segment: ID, journey ID, segment type, transport mode, start/end timestamps.

Preferences: language, theme, units, GPS profile, TTS configuration, notification configuration, auto-pause/resume, widget preferences.

Use schema migrations. Updating the app must not erase existing journey data.

## 18. Privacy and permissions

No account, login, cloud storage, cloud synchronization, advertising, or third-party location-history collection. Location is recorded only after the user explicitly starts a journey. Users can export their own data and delete all local data.

Request permissions contextually and incrementally as required by Android version and implemented functionality. Relevant permissions may include fine/coarse location, background location when justified, foreground service and location service type, notifications, and boot-completed handling if implemented. Explain why each permission is needed.

## 19. Error handling

Handle GPS disabled/unavailable/weak, network loss, map failure, revoked permissions, denied notifications, unavailable TTS or language, Battery Saver, process/service termination, reboot, low storage, corrupt journey data, and implausible coordinates. Every user-facing error needs a clear explanation and actionable recovery path.

## 20. Battery requirements

Balanced GPS is the default. Use adaptive sampling, avoid unnecessary computation and excessive UI updates, and persist efficiently. WorkManager is not a substitute for a location foreground service. Battery behavior must be measured on physical devices.

## 21. Testing and QA

Functional tests: start/pause/resume/stop, auto pause/resume, TTS, notification actions, widget, history, exports, themes, language, GPX import, and mode switching.

GPS scenarios: walking, running, cycling, motorcycle, car, bus, train; open areas, urban canyons, weak GPS, long stops, fast movement, mode changes, and long journeys.

Background scenarios: screen off, locked device, app background, Battery Saver, process termination, reboot, force stop, and permission revocation.

Export validation: GPX interoperability, CSV spreadsheet readability, PDF layout, and untruncated share image. Test on real Android devices, including Infinix/XOS.

## 22. Initial release scope

All features described in sections 2–21 are in the initial release except where an integration is explicitly dependent on a third-party provider or device capability. In such cases, implement the supported path, document limitations, and never simulate success.

Explicit exclusions from the original scope remain excluded: login/registration, cloud sync, social features, leaderboard, subscription, ads, turn-by-turn navigation, cloud route processing, server-side location storage, and offline map download packs.

## 23. Acceptance criteria

1. All listed transport modes can be selected.
2. Multi-mode journeys work without ending the journey.
3. GPS distance is reasonable and filtering prevents implausible spikes.
4. Stopwatch and tracking continue in background when Android permits.
5. One ongoing notification updates every minute and its actions work.
6. Indonesian and English TTS work when a compatible voice is available; TTS can be disabled independently.
7. Auto Pause and Auto Resume work without GPS-drift flapping.
8. Total, moving, stopped, and paused time are distinct.
9. History survives app closure and device restart; interrupted sessions can be recovered.
10. Journey data is viewable offline.
11. GPX, CSV, PDF, and Share Image work.
12. Rename, notes, delete, compare, and share work.
13. Both languages and all three themes work.
14. Widgets show actual current data.
15. No journey location is uploaded to a server.
16. Android platform limitations are communicated honestly.
17. Approved extensions are implemented where supported and capability limitations are documented.

## 24. Definition of Done

MTrack is complete only when all initial-release features are implemented, core GPS and background behavior are tested on physical Android devices, timing and statistics are verified, recovery and local persistence work, notifications/TTS/auto pause/widgets/exports work, language and theme work, privacy requirements are met, no core control is a placeholder, and a release APK builds and is tested.

## 25. Developer rules

1. Preserve this product scope unless the product owner approves a change.
2. Keep Rust core independent of Android UI and lifecycle.
3. Keep Android-specific integrations in Kotlin.
4. Never fabricate user journey data or statistics.
5. No login, cloud, server-side location storage, or advertising.
6. Every visible control must perform its real function.
7. Test on physical Android hardware.
8. Document limitations and decisions.
9. Do not claim completion before the Definition of Done is satisfied.
