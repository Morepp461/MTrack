# MTrack Rust ↔ Kotlin API Contracts

## 1. Contract goals

The boundary is a stable, typed domain API generated with UniFFI. Android framework classes never cross into Rust. Keep contracts independent of Compose and Android lifecycle.

All numeric fields must state units. Null sensor values remain optional. All methods return structured domain errors or explicit results.

## 2. Shared enums

- TransportMode: WALKING, RUNNING, BICYCLE, MOTORCYCLE, CAR, BUS, TRAIN, OTHER.
- GpsProfile: BALANCED, HIGH_ACCURACY.
- GpsStatus: ACQUIRING, GOOD, WEAK, UNAVAILABLE.
- JourneyStatus: IDLE, TRACKING, PAUSED_MANUAL, PAUSED_AUTO, STOPPED.
- SampleDecision: ACCEPTED, REJECTED, DUPLICATE.
- PauseReason: MANUAL, AUTO.

## 3. Input DTOs

### LocationSampleInput
- latitude_deg: f64
- longitude_deg: f64
- timestamp_epoch_ms: i64
- elapsed_realtime_ns: i64
- horizontal_accuracy_m: Option<f64>
- altitude_m: Option<f64>
- vertical_accuracy_m: Option<f64>
- speed_mps: Option<f64>
- bearing_deg: Option<f64>

### JourneyConfig
- journey_id: String
- initial_mode: TransportMode
- gps_profile: GpsProfile
- auto_pause_enabled: bool
- auto_resume_enabled: bool
- auto_pause_threshold_ms: u64
- auto_resume_confirmation_samples: u32

## 4. Engine commands

- create_journey(config, start_epoch_ms, elapsed_realtime_ns)
- ingest_location(sample) -> EngineUpdate
- pause(reason, epoch_ms, elapsed_realtime_ns)
- resume(reason, epoch_ms, elapsed_realtime_ns)
- change_transport_mode(mode, epoch_ms, elapsed_realtime_ns)
- stop(epoch_ms, elapsed_realtime_ns) -> JourneySummary
- snapshot() -> JourneySnapshot
- export_checkpoint() -> bytes
- restore_checkpoint(bytes) -> JourneySnapshot

## 5. EngineUpdate

Contains:
- sample_decision
- rejection_reason (optional)
- gps_status
- journey_snapshot
- emitted_events
- accepted_location_sample (optional)

## 6. JourneySnapshot

Contains:
- journey_id and status
- current transport mode
- total_distance_m
- total_duration_ms
- moving_duration_ms
- stopped_duration_ms
- paused_duration_ms
- current_speed_mps (optional)
- average_speed_mps_moving (optional)
- average_speed_mps_total (optional)
- max_speed_mps (optional)
- gps_status
- last_sample_epoch_ms (optional)

## 7. Errors

Use typed errors for invalid coordinates, invalid timestamps, invalid state transition, corrupt checkpoint, unsupported checkpoint version, invalid configuration, and internal engine failure. Do not panic across the FFI boundary.

## 8. State and persistence ownership

Kotlin service coordinator owns command ordering and Room transactions. Rust owns deterministic calculation/state-transition logic. Room stores durable session state, accepted samples, events, and checkpoint bytes. On recovery, Kotlin restores the latest valid checkpoint and reconciles it with the database.

## 9. Versioning

- Additive optional fields are preferred.
- Breaking changes require API version increment and coordinated binding regeneration.
- CI must regenerate UniFFI bindings and verify generated sources are current.
- Keep a compatibility test for serialized checkpoint versions.
