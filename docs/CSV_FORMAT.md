# MTrack CSV export format

MTrack CSV exports use UTF-8 and a header row. A file contains one `journey` summary row followed by zero or more `sample` rows. Fields that do not apply to a row type are empty.

## Record types

- `journey`: one summary record for the saved journey.
- `sample`: one stored GPS sample, in database insertion order.

## Column reference

| Column | Meaning |
|---|---|
| `record_type` | `journey` or `sample`. |
| `journey_id` | Local database ID. It is not an account or cloud identifier. |
| `journey_name` | User-visible journey name. |
| `transport_mode` | Numeric mode ID: 0 walking, 1 running, 2 bicycle, 3 motorcycle, 4 car, 5 bus, 6 train, 7 other. |
| `journey_source` | `mtrack_gps` for a recorded journey or `imported_gpx` for an imported file. |
| `started_at` | Journey start timestamp in ISO 8601 UTC. |
| `ended_at` | Journey end timestamp in ISO 8601 UTC; empty while no end timestamp exists. |
| `total_distance_m` | Total accepted route distance in metres. |
| `total_duration_ms` | Total journey duration in milliseconds. |
| `moving_time_ms` | Moving duration in milliseconds. |
| `stopped_time_ms` | Stationary-but-not-paused duration in milliseconds. |
| `paused_time_ms` | Manually or automatically paused duration in milliseconds. |
| `average_speed_moving_mps` | Average speed over moving time, in metres per second. |
| `average_speed_total_mps` | Average speed over total journey duration, in metres per second. |
| `maximum_speed_mps` | Maximum accepted speed, in metres per second. |
| `elevation_gain_m` | Estimated elevation gain in metres; empty when unavailable. |
| `calories_estimate` | Estimated calories; empty when unavailable. |
| `sample_index` | Zero-based index of a sample row in this export. |
| `latitude` | Latitude in decimal degrees. |
| `longitude` | Longitude in decimal degrees. |
| `timestamp_iso8601` | Stored sample timestamp in ISO 8601 UTC. |
| `elapsed_realtime_ms` | Android monotonic elapsed time in milliseconds. It can reset after a device reboot; use row order and timestamps when analyzing a journey across reboots. |
| `horizontal_accuracy_m` | Horizontal GPS accuracy in metres; empty when unavailable. |
| `vertical_accuracy_m` | Vertical accuracy in metres; empty when unavailable. |
| `altitude_m` | Altitude in metres; empty when unavailable. |
| `speed_mps` | Provider-reported speed in metres per second; empty when unavailable. |
| `bearing_deg` | Bearing in degrees; empty when unavailable. |
| `validation_status` | Sample validation state, such as `accepted`, `rejected`, or `imported`. |
| `route_break_before` | `true` when this accepted/imported point begins a separate route segment. Do not draw a line from the previous point to this point. |
| `rejection_reason` | Reason a sample was rejected; empty when no rejection reason exists. |

## Route segment handling

A `sample` row with `route_break_before=true` starts a new polyline segment. This is used after manual pause/resume, interrupted-session recovery, transport-mode changes, and GPX track-segment boundaries. Distance and elevation calculations do not bridge these gaps.

CSV timestamps reflect the stored device timestamps. GPX export separately normalizes track-point timestamps to remain chronological if the device wall clock moves backward.
