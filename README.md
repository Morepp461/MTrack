# MTrack

MTrack is an offline-first Android GPS journey tracker. This repository is the Rust-based rebuild of Smart GPS Tracker.

The original Smart GPS Tracker repository remains untouched and is retained as a reference.

Project implementation starts on a dedicated feature branch after this repository bootstrap commit.

## Product constraints

- Android native application.
- Rust owns the portable tracking and calculation core.
- Kotlin owns Android framework integration and Jetpack Compose UI.
- Local-first storage; no account, cloud sync, location upload, or advertising.
- Preserve the approved Smart GPS Tracker product requirements and first-release scope.

## Status

Repository initialized. Product and technical documentation are being established before feature implementation.
