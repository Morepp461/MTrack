# Settings parity audit

Date: 2026-12-10

## Legacy source findings

The original `SettingsScreen.kt` in `Morepp461/Smart-GPS-Tracker-` exposes:
- App language: System, Indonesian, English.
- Theme: System, Light, Dark.
- GPS profile: Balanced and High Accuracy.
- Auto Pause and Auto Resume.
- Notification refresh interval: 1, 5, 10, 30, and 60 minutes.
- TTS enable, Indonesian/English voice, voice status/test, selectable spoken fields, and pause announcements.
- Battery optimization guidance and a delete-all-data action.
- Metric distance and speed presentation (km, km/h, m); no Imperial selector is present in the inspected legacy Settings screen.

## MTrack corrections

- Replaced the added notification-update enable/disable switch with the original five notification interval choices.
- Notification refresh now follows elapsed journey-duration buckets, independent from the TTS one-minute schedule.
- Changing the interval while a journey is active updates the service configuration and refreshes the existing notification without creating a new notification.
- Removed the added Imperial selector from Settings and force the visible measurement system to metric.
- Added a pure notification interval scheduler and unit tests for supported values, invalid-value fallback, interval bucket boundaries, and non-positive durations.

## Remaining parity verification

- [ ] Verify exact Settings screen screenshot parity on the same viewport and font scale as the original app.
- [ ] Verify interval changes during an active journey and after process recovery.
- [ ] Verify each interval refreshes the same ongoing notification at the correct journey-duration boundary.
- [ ] Verify TTS continues every minute regardless of the selected notification interval and speaks only the original default-selected fields until changed by the user.
- [ ] Verify Indonesian and English labels, theme variants, and TalkBack labels.
- [ ] Compare TTS engine ready/unavailable indicator behavior against the original on physical Android hardware.

## Scope

No new product capability is introduced by this correction. It restores original settings behavior and removes an added unit selector from the user-facing Settings page.
