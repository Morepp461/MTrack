# MTrack Release Checklist

This checklist covers **future public distribution**. It is not a blocker for the current private debug-APK testing phase. The current phase requires green branch-head Android CI and emulator instrumentation, an installable debug APK, and owner-led physical-device QA.

## Private testing target

- [x] Current PR #21 branch-head Android CI and emulator instrumentation pass (commit `9d0681d1aca84128574439880c6f104f9b26c030`, run `48340304881`).
- [x] CI uploads an installable debug APK built from that exact commit (run `48340304680`, artifact `mtrack-debug-apk-preview`).
- [ ] Owner installs the debug APK and completes `docs/DEVICE_QA.md`.
- [ ] Blocking physical-device defects are fixed and retested.

## Public distribution checklist (deferred)

## Engineering

- [ ] All PRD Initial Release requirements implemented.
- [ ] Rust formatting, unit tests, and Clippy pass on the final commit.
- [ ] Android unit tests, lint, and emulator instrumentation tests pass on the final commit.
- [ ] Release AAB builds from a clean checkout.
- [ ] Release AAB is signed with the publisher-controlled upload key.
- [ ] Installable release APK is signed with the same publisher-controlled key and installs successfully.
- [ ] Install, upgrade, and uninstall behavior verified.
- [ ] JNI library packaged for every supported ABI.
- [ ] ProGuard/R8 behavior verified if minification is enabled.
- [ ] No placeholder, dead, or nonfunctional controls remain.
- [ ] No crash or data loss in GPS loss, permission denial, process death, reboot, or low-storage scenarios.

## Physical-device QA

- [ ] GPS accuracy tested outdoors and in weak-signal environments.
- [ ] Walking, running, bicycle, motorcycle, car, bus, train, and custom mode tested.
- [ ] Screen-off and background tracking tested.
- [ ] Notification pause/resume/stop actions tested.
- [ ] TTS language, selected fields, audio ducking, pause announcements, and DND behavior tested.
- [ ] Auto-pause and auto-resume hysteresis tested.
- [ ] Process-kill and device-reboot recovery tested.
- [ ] Battery use and thermal behavior measured.
- [ ] Tested on the publisher's actual Android/OEM devices, including relevant Infinix/XOS versions.

## Store and legal

- [ ] Final app icon PNG and feature graphic prepared.
- [ ] Screenshots captured from the final tested build.
- [ ] Privacy policy reviewed and published at a public URL.
- [ ] Terms reviewed and published if required by the publisher's release approach.
- [ ] Support email added and monitored (deferred until public distribution is planned).
- [ ] Google Play Data safety form completed from the final SDK/network audit.
- [ ] Content rating and target audience declarations completed.
- [ ] Store description matches the actual shipped features.
- [ ] Upload key securely stored outside the repository and configured in CI secrets (deferred until a signed public-release build is authorized).
- [ ] Publisher has reviewed and approved the final release.

## Release decision

A debug APK or successful CI build alone is not public-release approval. This public-release checklist remains deferred until distribution is approved. Do not request a support email or publisher keystore for private testing.
