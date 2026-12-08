# MTrack Implementation Roadmap

## Phase 0 — Repository and specification
- [x] Initialize repository.
- [x] Establish Rust rebuild branch.
- [x] Rebrand product documentation to MTrack.
- [x] Define PRD, architecture, UI/UX, database, FFI, testing, and roadmap.
- [ ] Audit legacy app screenshots and screen behavior against UI/UX spec.
- [ ] Confirm Android minimum/target SDK and dependency versions from current Android requirements.

## Phase 1 — Build foundation
- [ ] Rust workspace and crate boundaries.
- [ ] Android Gradle project and module structure.
- [ ] UniFFI toolchain and generated Kotlin bindings.
- [ ] Reproducible Android Rust cross-compilation.
- [ ] CI: formatting, clippy, Rust tests, Kotlin tests, lint, debug APK.
- [ ] Basic app launch and Rust FFI smoke test.

## Phase 2 — Rust domain engines
- [ ] Shared domain types and error model.
- [ ] GPS validation and filtering.
- [ ] Distance and speed calculations.
- [ ] Journey state machine and multi-mode segments.
- [ ] Monotonic stopwatch accounting.
- [ ] Movement detection and auto pause/resume.
- [ ] Statistics and checkpoint serialization.
- [ ] GPX import/export.

## Phase 3 — Android tracking platform
- [ ] Permission education and request flow.
- [ ] Location foreground service.
- [ ] Fused location adapter and engine coordinator.
- [ ] Room schema, transactional persistence, migrations.
- [ ] Ongoing notification and actions.
- [ ] Recovery and reboot-permitted flow.
- [ ] Physical-device background validation.

## Phase 4 — User experience and platform features
- [ ] Legacy UI audit and Compose design system.
- [ ] Home dashboard and live map.
- [ ] History, detail, notes, rename, delete, compare.
- [ ] Statistics and graphs.
- [ ] Settings, language, and themes.
- [ ] TTS, audio ducking, and pause announcements.
- [ ] Small and large widgets.
- [ ] PDF, CSV, GPX, and share-image export.
- [ ] Mountain Mode.
- [ ] Supported smartwatch integrations.

## Phase 5 — Hardening and release
- [ ] End-to-end mode and journey scenario tests.
- [ ] GPS accuracy and drift test matrix.
- [ ] Battery and long-duration tests.
- [ ] OEM compatibility tests, including Infinix/XOS.
- [ ] Privacy and data deletion verification.
- [ ] Release APK build, install, and smoke test.
- [ ] Complete documentation and known-limitations report.

## Definition of milestone completion

A checkbox is completed only with evidence (test result, code review, build artifact, or physical-device test). Documentation progress is not evidence that the corresponding feature is implemented.
