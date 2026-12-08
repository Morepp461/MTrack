# MTrack Architecture

## 1. Architecture principles

- **Rust owns deterministic domain logic:** GPS sample validation, distance calculations, movement classification, journey state transitions, time accounting, statistics, GPX parsing/serialization, and export data preparation.
- **Kotlin owns Android integration:** location provider, foreground service, permissions, notifications, TTS/audio focus, Room/SQLite, DataStore, maps, widgets, SAF, Sharesheet, and Compose UI.
- UI is never the source of truth for tracking state.
- The local database is the durable source of truth; the Rust engine is a deterministic processor whose state can be checkpointed and restored.
- No network dependency in the core tracking pipeline.

## 2. System view

```text
Jetpack Compose UI
       |
 ViewModels / Use Cases (Kotlin)
       |
 Android Platform Adapters
       |---- Location Foreground Service
       |---- Fused Location Provider
       |---- Notification + TTS + Audio Focus
       |---- Room / SQLite + DataStore
       |---- Map / Widget / SAF / Sharesheet
       |
 UniFFI typed boundary
       |
 Rust Workspace
       |---- gps-engine
       |---- journey-engine
       |---- statistics-engine
       |---- gpx-engine
       |---- shared-types
```

## 3. Rust/Kotlin boundary

Use UniFFI-generated Kotlin bindings for typed domain inputs/outputs. Keep the interface coarse-grained and versioned. Do not send every UI frame across the boundary. Kotlin submits location samples and commands; Rust returns state snapshots and domain events.

Boundary rules:
- Use explicit units in names and documentation (meters, meters/second, milliseconds, epoch milliseconds).
- Use integer monotonic elapsed nanoseconds/milliseconds for durations, never wall-clock deltas.
- Use epoch timestamps only for persisted/displayed event time.
- Represent missing sensor data as optional values, not zero.
- Return structured errors; never silently coerce invalid coordinates.
- Keep Android classes, Context, Location, Bitmap, and framework objects out of Rust API types.
- Persist a versioned engine checkpoint alongside journey records so sessions can be recovered.

## 4. Android modules

- `app`: application bootstrap, navigation, dependency graph.
- `core/model`: Kotlin UI/domain DTOs and mapping.
- `core/database`: Room entities, DAOs, migrations.
- `core/datastore`: preferences.
- `core/designsystem`: theme, typography, reusable components.
- `feature/home`: dashboard and live map state.
- `feature/history`: list, detail, compare, notes, rename, delete.
- `feature/statistics`: aggregated statistics and charts.
- `feature/settings`: theme, language, GPS, TTS, auto-pause preferences.
- `platform/location`: permission and fused location adapter.
- `platform/tracking`: location foreground service, session coordinator, boot recovery.
- `platform/notification`: ongoing notification and actions.
- `platform/speech`: TextToSpeech and audio focus ducking.
- `platform/map`: provider abstraction and map presentation.
- `platform/widget`: small/large widgets.
- `platform/export`: SAF, PDF rendering, image sharing, CSV file output.

## 5. Rust workspace

- `gps-engine`: coordinate validation, accuracy/drift filters, mode-aware plausibility.
- `journey-engine`: state machine, multi-mode segments, movement and pause state.
- `statistics-engine`: distance/time/speed/elevation/calorie estimates and graph samples.
- `gpx-engine`: GPX import/export parsing and validation.
- `shared-types`: stable types, units, error definitions, UniFFI interface.
- `mtrack-ffi`: exported facade if needed to keep bindings stable.

Keep crates small and dependency-light. Prefer pure functions for calculations and deterministic tests.

## 6. Tracking lifecycle

1. User grants required permissions and explicitly starts a journey.
2. Kotlin starts a location foreground service and creates the local journey record.
3. Service restores or creates the Rust engine session.
4. Location adapter delivers samples with provider timestamps and accuracy metadata.
5. Kotlin converts Android objects into shared DTOs and submits them to Rust.
6. Rust validates samples, updates distance/speed/movement/timers, and emits a snapshot plus events.
7. Kotlin persists accepted samples, events, and checkpoint transactionally.
8. Notification is refreshed on schedule; Compose observes persisted/streamed state.
9. Pause/resume/mode-change/stop commands flow through the same coordinator and engine state machine.
10. On stop, finalize statistics, persist completion, stop service, and release speech/audio resources.

## 7. Recovery and consistency

Persist a checkpoint after state-changing events and at a bounded interval. A checkpoint includes schema version, journey ID, engine state, active segment, pause state, timer accumulators, and last accepted sample metadata. Use database transactions to prevent a sample from being persisted without its corresponding journey state update. Recovery must distinguish an interrupted active session from a user-stopped session.

Android force-stop and device power-off limitations must be stated accurately. Do not promise automatic service resurrection where the platform disallows it.

## 8. Data flow and threading

- Location callbacks run on a dedicated service executor/dispatcher.
- Rust processing must be bounded and non-blocking.
- Room writes are batched/transactional and performed off the main thread.
- Compose receives immutable state snapshots via StateFlow.
- TTS and notification work are rate-limited and must not block location ingestion.
- Backpressure must be explicit; never silently drop accepted GPS samples.

## 9. Build and ABI

Build Rust Android libraries for supported ABIs (initial target: arm64-v8a; add armeabi-v7a and x86_64 only when CI/device support is established). Use cargo-ndk or an equivalent reproducible NDK toolchain. Pin Rust toolchain, Android Gradle Plugin, Kotlin, Compose BOM, UniFFI, NDK, and dependency versions. CI must generate bindings and fail on stale generated APIs.

## 10. Security and privacy

No remote location API, analytics SDK collecting route data, account backend, or cloud database. Map tile requests are isolated from journey persistence and only occur when the user views a map and has network access. Do not transmit journey coordinates to map providers except what is technically necessary for map display, and document the selected provider's privacy behavior before integration.
