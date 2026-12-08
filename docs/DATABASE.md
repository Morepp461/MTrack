# MTrack Local Database Specification

## 1. Storage policy

Use Room over SQLite as the Android persistence layer. All journey data remains on-device. No account, cloud sync, server-side location storage, or advertising. Rust processes domain data but does not own the Android database connection.

Use explicit Room migrations. Never use destructive migration in production.

## 2. Tables

### journeys
- id: TEXT/UUID primary key
- title: TEXT
- status: TEXT enum (ACTIVE, PAUSED, INTERRUPTED, COMPLETED, DISCARDED)
- initial_mode: TEXT enum
- started_at_epoch_ms: INTEGER
- ended_at_epoch_ms: INTEGER nullable
- total_distance_m: REAL
- total_duration_ms: INTEGER
- moving_duration_ms: INTEGER
- stopped_duration_ms: INTEGER
- paused_duration_ms: INTEGER
- average_speed_mps_moving: REAL nullable
- average_speed_mps_total: REAL nullable
- max_speed_mps: REAL nullable
- elevation_gain_m: REAL nullable
- elevation_loss_m: REAL nullable
- calories_estimate_kcal: REAL nullable
- start_latitude: REAL nullable
- start_longitude: REAL nullable
- end_latitude: REAL nullable
- end_longitude: REAL nullable
- notes: TEXT nullable
- created_at_epoch_ms: INTEGER
- updated_at_epoch_ms: INTEGER

### location_samples
- id: TEXT/UUID primary key
- journey_id: TEXT foreign key
- sequence_number: INTEGER
- latitude_deg: REAL
- longitude_deg: REAL
- timestamp_epoch_ms: INTEGER
- elapsed_realtime_ns: INTEGER nullable
- horizontal_accuracy_m: REAL nullable
- altitude_m: REAL nullable
- vertical_accuracy_m: REAL nullable
- speed_mps: REAL nullable
- bearing_deg: REAL nullable
- validation_status: TEXT enum (ACCEPTED, REJECTED, DUPLICATE)
- rejection_reason: TEXT nullable

Unique constraint: (journey_id, sequence_number). Index by journey_id and timestamp.

### journey_segments
- id: TEXT/UUID primary key
- journey_id: TEXT foreign key
- segment_type: TEXT
- transport_mode: TEXT
- started_at_epoch_ms: INTEGER
- ended_at_epoch_ms: INTEGER nullable

### journey_events
- id: TEXT/UUID primary key
- journey_id: TEXT foreign key
- event_type: TEXT (START, PAUSE_MANUAL, PAUSE_AUTO, RESUME_MANUAL, RESUME_AUTO, MODE_CHANGED, GPS_STATE_CHANGED, STOP, RECOVERY)
- occurred_at_epoch_ms: INTEGER
- elapsed_realtime_ns: INTEGER nullable
- payload_json: TEXT nullable

### engine_checkpoints
- journey_id: TEXT primary key / foreign key
- checkpoint_schema_version: INTEGER
- engine_version: TEXT
- checkpoint_blob: BLOB
- saved_at_epoch_ms: INTEGER

### app_preferences
Use DataStore for preferences rather than duplicating them in Room. Store language, theme, units, GPS profile, TTS configuration, notification settings, auto-pause/resume configuration, and widget preferences.

### imported_tracks
- id: TEXT/UUID primary key
- source_filename: TEXT
- imported_at_epoch_ms: INTEGER
- format: TEXT (GPX)
- validation_status: TEXT
- linked_journey_id: TEXT nullable
- metadata_json: TEXT nullable

## 3. Data integrity

- Foreign keys cascade only where product behavior explicitly requires it.
- Deleting a journey removes its dependent samples, segments, events, and checkpoint in one transaction.
- Never delete data merely because a migration or checkpoint restore fails.
- Store distance in meters and speed in meters/second; convert for display.
- Store timestamps as UTC epoch milliseconds; store elapsed timing separately using monotonic values.
- Missing sensor values are NULL, never fabricated zeroes.

## 4. Transactions and write strategy

For each accepted location update, coordinate sample persistence and journey aggregate/checkpoint updates transactionally or through a recoverable write queue. Use bounded batching to reduce write overhead without risking loss of significant route data. Record sequence numbers to detect gaps and duplicates.

## 5. Migrations

- Every schema change increments database version.
- Add migration tests from every supported prior version.
- Test preservation of journeys, samples, segments, notes, and active-session checkpoints.
- No destructive fallback in release builds.

## 6. Retention and user controls

Users can export their own journey data and delete an individual journey or all local data. Explain that clearing app storage/uninstalling may remove locally stored journeys unless exported or backed up by the user.
