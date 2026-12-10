//! Deterministic GPS validation and geodesic primitives for MTrack.
//!
//! This crate deliberately contains no Android APIs and no I/O. Android location
//! objects must be converted into LocationSample by the Kotlin platform layer.

use std::collections::VecDeque;
use std::f64::consts::PI;

const EARTH_RADIUS_M: f64 = 6_371_008.8;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TransportMode {
    Walking,
    Running,
    Bicycle,
    Motorcycle,
    Car,
    Bus,
    Train,
    Other,
    Hiking,
}

impl TransportMode {
    fn max_realistic_speed_kmh(self) -> f64 {
        match self {
            Self::Walking => 18.0,
            Self::Running => 35.0,
            Self::Bicycle => 85.0,
            Self::Motorcycle => 200.0,
            Self::Car => 240.0,
            Self::Bus => 160.0,
            Self::Train => 380.0,
            Self::Other => 350.0,
            Self::Hiking => 18.0,
        }
    }

    fn moving_threshold_kmh(self) -> f64 {
        match self {
            Self::Walking => 1.2,
            Self::Running => 2.0,
            Self::Bicycle => 2.5,
            Self::Motorcycle | Self::Car | Self::Bus => 3.2,
            Self::Train => 3.5,
            Self::Other => 2.5,
            Self::Hiking => 1.0,
        }
    }

    fn min_displacement_m(self) -> f64 {
        match self {
            Self::Walking => 3.0,
            Self::Running => 3.5,
            Self::Bicycle => 4.0,
            Self::Motorcycle | Self::Car | Self::Bus => 5.0,
            Self::Train => 6.0,
            Self::Other => 4.0,
            Self::Hiking => 2.5,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct LocationSample {
    pub latitude_deg: f64,
    pub longitude_deg: f64,
    pub timestamp_epoch_ms: i64,
    pub elapsed_realtime_ms: u64,
    pub horizontal_accuracy_m: Option<f64>,
    pub reported_speed_mps: Option<f64>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum RejectionReason {
    InvalidCoordinate,
    InvalidTimestamp,
    InvalidAccuracy,
    AccuracyTooLow,
    DuplicatePoint,
    StationaryNoiseDrift,
    ImplausibleMovement,
    JourneyPaused,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum SampleDecision {
    Accepted {
        segment_distance_m: f64,
        derived_speed_mps: Option<f64>,
        is_moving_sample: bool,
    },
    Rejected(RejectionReason),
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct FilterConfig {
    pub max_horizontal_accuracy_m: f64,
    pub duplicate_distance_m: f64,
    pub minimum_time_delta_ms: i64,
}

impl Default for FilterConfig {
    fn default() -> Self {
        Self {
            max_horizontal_accuracy_m: 55.0,
            duplicate_distance_m: 0.5,
            minimum_time_delta_ms: 1,
        }
    }
}

#[derive(Debug, Clone, PartialEq)]
pub struct GpsFilter {
    config: FilterConfig,
    recent_speeds_kmh: VecDeque<f64>,
}

impl GpsFilter {
    #[must_use]
    pub fn new(config: FilterConfig) -> Self {
        Self {
            config,
            recent_speeds_kmh: VecDeque::with_capacity(4),
        }
    }

    pub fn set_max_horizontal_accuracy_m(&mut self, max_accuracy_m: f64) {
        if max_accuracy_m.is_finite() && max_accuracy_m > 0.0 {
            self.config.max_horizontal_accuracy_m = max_accuracy_m;
        }
    }

    pub fn reset_speed_history(&mut self) {
        self.recent_speeds_kmh.clear();
    }

    /// Mirrors the original Smart GPS Tracker LocationValidator:
    /// accuracy-aware stationary drift filtering, mode-specific movement
    /// thresholds, and mode-specific realistic speed ceilings.
    #[must_use]
    pub fn evaluate(
        &mut self,
        previous: Option<LocationSample>,
        current: LocationSample,
        mode: TransportMode,
    ) -> SampleDecision {
        if !is_valid_coordinate(current.latitude_deg, current.longitude_deg) {
            return SampleDecision::Rejected(RejectionReason::InvalidCoordinate);
        }
        if current.timestamp_epoch_ms < 0 {
            return SampleDecision::Rejected(RejectionReason::InvalidTimestamp);
        }

        let Some(accuracy_m) = current.horizontal_accuracy_m else {
            return SampleDecision::Rejected(RejectionReason::AccuracyTooLow);
        };
        if !accuracy_m.is_finite() || accuracy_m <= 0.0 {
            return SampleDecision::Rejected(RejectionReason::InvalidAccuracy);
        }
        if accuracy_m > self.config.max_horizontal_accuracy_m {
            return SampleDecision::Rejected(RejectionReason::AccuracyTooLow);
        }

        let movement_threshold_kmh = mode.moving_threshold_kmh();
        let sensor_speed_kmh = reliable_sensor_speed_kmh(current, mode);

        let Some(previous) = previous else {
            // Match Smart GPS Tracker: the first accepted fix establishes the
            // route origin, while a reliable Android speed may initialize the
            // moving-state estimate without adding distance.
            let initial_speed_kmh = sensor_speed_kmh;
            return SampleDecision::Accepted {
                segment_distance_m: 0.0,
                derived_speed_mps: initial_speed_kmh.map(|speed| speed / 3.6),
                is_moving_sample: initial_speed_kmh
                    .is_some_and(|speed| speed >= movement_threshold_kmh),
            };
        };

        if !is_valid_coordinate(previous.latitude_deg, previous.longitude_deg)
            || current.elapsed_realtime_ms <= previous.elapsed_realtime_ms
        {
            return SampleDecision::Rejected(RejectionReason::InvalidTimestamp);
        }

        let delta_ms = current.elapsed_realtime_ms - previous.elapsed_realtime_ms;
        if delta_ms < self.config.minimum_time_delta_ms as u64 {
            return SampleDecision::Rejected(RejectionReason::InvalidTimestamp);
        }

        let distance_m = haversine_distance_m(
            previous.latitude_deg,
            previous.longitude_deg,
            current.latitude_deg,
            current.longitude_deg,
        );
        if distance_m < self.config.duplicate_distance_m && delta_ms < 1_500 {
            return SampleDecision::Rejected(RejectionReason::DuplicatePoint);
        }

        let effective_time_seconds = (delta_ms.max(500) as f64) / 1_000.0;
        let implied_speed_kmh = distance_m / effective_time_seconds * 3.6;
        let max_speed_kmh = mode.max_realistic_speed_kmh();
        if !implied_speed_kmh.is_finite() || implied_speed_kmh > max_speed_kmh * 1.15 {
            return SampleDecision::Rejected(RejectionReason::ImplausibleMovement);
        }

        // Port the original Smart GPS Tracker drift rule. The accuracy
        // radius is scaled to 45%, then bounded by the transport-mode minimum
        // displacement. A low/absent sensor speed plus low implied speed
        // identifies stationary drift; otherwise the original validator may
        // accept a sample using either reliable sensor speed or displacement.
        let accuracy_floor_m = (accuracy_m * 0.45).max(mode.min_displacement_m());
        let looks_stationary = distance_m < accuracy_floor_m
            && match sensor_speed_kmh {
                Some(sensor_speed) => sensor_speed < movement_threshold_kmh,
                None => implied_speed_kmh < movement_threshold_kmh * 1.5,
            };
        if looks_stationary {
            // The original validator leaves its moving-speed smoothing window
            // intact when rejecting a noisy fix. Only an accepted non-moving
            // sample clears that history.
            return SampleDecision::Rejected(RejectionReason::StationaryNoiseDrift);
        }

        let candidate_speed_kmh = sensor_speed_kmh.unwrap_or(implied_speed_kmh);
        let bounded_speed_kmh = candidate_speed_kmh.clamp(0.0, max_speed_kmh);
        let is_moving =
            bounded_speed_kmh >= movement_threshold_kmh || distance_m >= accuracy_floor_m;
        if !is_moving {
            self.recent_speeds_kmh.clear();
            return SampleDecision::Accepted {
                segment_distance_m: 0.0,
                derived_speed_mps: Some(0.0),
                is_moving_sample: false,
            };
        }

        self.push_speed(bounded_speed_kmh);
        let smoothed_speed_kmh =
            self.recent_speeds_kmh.iter().sum::<f64>() / self.recent_speeds_kmh.len() as f64;
        SampleDecision::Accepted {
            segment_distance_m: distance_m,
            derived_speed_mps: Some(smoothed_speed_kmh / 3.6),
            is_moving_sample: true,
        }
    }

    fn push_speed(&mut self, speed_kmh: f64) {
        self.recent_speeds_kmh.push_back(speed_kmh);
        if self.recent_speeds_kmh.len() > 4 {
            self.recent_speeds_kmh.pop_front();
        }
    }
}

impl Default for GpsFilter {
    fn default() -> Self {
        Self::new(FilterConfig::default())
    }
}

fn reliable_sensor_speed_kmh(sample: LocationSample, mode: TransportMode) -> Option<f64> {
    let speed_mps = sample.reported_speed_mps?;
    if !speed_mps.is_finite() || speed_mps < 0.0 {
        return None;
    }
    let speed_kmh = speed_mps * 3.6;
    (speed_kmh <= mode.max_realistic_speed_kmh() * 1.1).then_some(speed_kmh)
}

#[must_use]
pub fn is_valid_coordinate(latitude_deg: f64, longitude_deg: f64) -> bool {
    latitude_deg.is_finite()
        && longitude_deg.is_finite()
        && !(latitude_deg == 0.0 && longitude_deg == 0.0)
        && (-90.0..=90.0).contains(&latitude_deg)
        && (-180.0..=180.0).contains(&longitude_deg)
}

#[must_use]
pub fn haversine_distance_m(
    latitude_a_deg: f64,
    longitude_a_deg: f64,
    latitude_b_deg: f64,
    longitude_b_deg: f64,
) -> f64 {
    let lat_a = degrees_to_radians(latitude_a_deg);
    let lat_b = degrees_to_radians(latitude_b_deg);
    let delta_lat = degrees_to_radians(latitude_b_deg - latitude_a_deg);
    let delta_lon = degrees_to_radians(longitude_b_deg - longitude_a_deg);
    let a = (delta_lat / 2.0).sin().powi(2)
        + lat_a.cos() * lat_b.cos() * (delta_lon / 2.0).sin().powi(2);
    let central_angle = 2.0 * a.sqrt().atan2((1.0 - a).sqrt());
    EARTH_RADIUS_M * central_angle
}

fn degrees_to_radians(degrees: f64) -> f64 {
    degrees * PI / 180.0
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample(lat: f64, lon: f64, timestamp_ms: i64) -> LocationSample {
        let (latitude_deg, longitude_deg) = if lat.abs() < 1.0 && lon.abs() < 1.0 {
            (lat - 7.9, lon + 112.6)
        } else {
            (lat, lon)
        };
        LocationSample {
            latitude_deg,
            longitude_deg,
            timestamp_epoch_ms: timestamp_ms,
            elapsed_realtime_ms: timestamp_ms as u64,
            horizontal_accuracy_m: Some(5.0),
            reported_speed_mps: None,
        }
    }

    #[test]
    fn haversine_returns_zero_for_same_point() {
        assert!(haversine_distance_m(-7.0, 112.0, -7.0, 112.0).abs() < 0.001);
    }

    #[test]
    fn haversine_uses_meters() {
        let distance = haversine_distance_m(0.0, 0.0, 0.0, 1.0);
        assert!((distance - 111_195.0).abs() < 150.0);
    }

    #[test]
    fn rejects_invalid_coordinates() {
        let decision =
            GpsFilter::default().evaluate(None, sample(100.0, 0.0, 1_000), TransportMode::Walking);
        assert_eq!(
            decision,
            SampleDecision::Rejected(RejectionReason::InvalidCoordinate)
        );
    }

    #[test]
    fn accepts_first_valid_sample() {
        let decision =
            GpsFilter::default().evaluate(None, sample(-7.0, 112.0, 1_000), TransportMode::Walking);
        assert_eq!(
            decision,
            SampleDecision::Accepted {
                segment_distance_m: 0.0,
                derived_speed_mps: None,
                is_moving_sample: false
            }
        );
    }

    #[test]
    fn rejects_duplicate_points() {
        let previous = sample(-7.0, 112.0, 1_000);
        let current = sample(-7.0, 112.000_001, 2_000);
        let decision =
            GpsFilter::default().evaluate(Some(previous), current, TransportMode::Walking);
        assert_eq!(
            decision,
            SampleDecision::Rejected(RejectionReason::DuplicatePoint)
        );
    }

    #[test]
    fn first_fix_uses_reliable_sensor_speed_without_adding_distance() {
        let mut first = sample(0.0, 0.0, 1_000);
        first.reported_speed_mps = Some(0.72);
        let mut filter = GpsFilter::default();
        assert_eq!(
            filter.evaluate(None, first, TransportMode::Bicycle),
            SampleDecision::Accepted {
                segment_distance_m: 0.0,
                derived_speed_mps: Some(0.72),
                is_moving_sample: true
            }
        );
    }

    #[test]
    fn sensor_speed_behavior_matches_original_validator_below_accuracy_floor() {
        let previous = sample(0.0, 0.0, 1_000);
        let mut current = sample(0.0, 0.000_02, 6_000);
        current.reported_speed_mps = Some(0.72);
        let mut filter = GpsFilter::default();
        assert!(matches!(
            filter.evaluate(Some(previous), current, TransportMode::Bicycle),
            SampleDecision::Accepted {
                is_moving_sample: true,
                segment_distance_m,
                ..
            } if segment_distance_m > 0.0
        ));
    }

    #[test]
    fn walking_displacement_above_scaled_but_below_full_accuracy_floor_counts_as_movement() {
        let previous = sample(0.0, 0.0, 1_000);
        // Approximately 4 m in 15 seconds is slower than the walking
        // threshold but exceeds the original 3 m effective floor. A full
        // 5 m accuracy floor would incorrectly reject this sample.
        let current = sample(0.0, 0.000_036, 16_000);
        let mut filter = GpsFilter::default();

        assert!(matches!(
            filter.evaluate(Some(previous), current, TransportMode::Walking),
            SampleDecision::Accepted {
                is_moving_sample: true,
                segment_distance_m,
                ..
            } if segment_distance_m > 3.0 && segment_distance_m < 5.0
        ));
    }

    #[test]
    fn low_sensor_speed_stationary_drift_is_rejected() {
        let previous = sample(0.0, 0.0, 1_000);
        let mut current = sample(0.0, 0.000_018, 16_000);
        current.reported_speed_mps = Some(0.1);
        let mut filter = GpsFilter::default();
        assert_eq!(
            filter.evaluate(Some(previous), current, TransportMode::Bicycle),
            SampleDecision::Rejected(RejectionReason::StationaryNoiseDrift)
        );
    }

    #[test]
    fn rejected_stationary_drift_preserves_original_speed_smoothing_window() {
        let first = sample(0.0, 0.0, 1_000);
        let first_movement = sample(0.0, 0.000_05, 2_000);
        let mut stationary_drift = sample(0.0, 0.000_055, 5_000);
        stationary_drift.reported_speed_mps = Some(0.1);
        let next_movement = sample(0.0, 0.000_1, 6_000);
        let mut filter = GpsFilter::default();

        assert!(matches!(
            filter.evaluate(None, first, TransportMode::Walking),
            SampleDecision::Accepted { .. }
        ));
        assert!(matches!(
            filter.evaluate(Some(first), first_movement, TransportMode::Walking),
            SampleDecision::Accepted {
                is_moving_sample: true,
                ..
            }
        ));
        assert_eq!(
            filter.evaluate(
                Some(first_movement),
                stationary_drift,
                TransportMode::Walking
            ),
            SampleDecision::Rejected(RejectionReason::StationaryNoiseDrift)
        );
        assert!(matches!(
            filter.evaluate(Some(first_movement), next_movement, TransportMode::Walking),
            SampleDecision::Accepted {
                derived_speed_mps: Some(speed),
                is_moving_sample: true,
                ..
            } if speed > 2.0 && speed < (18.0 / 3.6)
        ));
    }

    #[test]
    fn rejects_stationary_gps_drift_below_mode_accuracy_floor() {
        let previous = sample(0.0, 0.0, 1_000);
        let current = sample(0.0, 0.000_02, 6_000);
        let mut filter = GpsFilter::default();
        assert_eq!(
            filter.evaluate(Some(previous), current, TransportMode::Walking),
            SampleDecision::Rejected(RejectionReason::StationaryNoiseDrift)
        );
    }

    #[test]
    fn movement_threshold_and_displacement_floor_are_transport_mode_aware() {
        let mut previous = sample(0.0, 0.0, 1_000);
        let mut current = sample(0.0, 0.000_029, 6_000);
        previous.horizontal_accuracy_m = Some(2.0);
        current.horizontal_accuracy_m = Some(2.0);
        let mut walking_filter = GpsFilter::default();
        let mut bicycle_filter = GpsFilter::default();

        assert!(matches!(
            walking_filter.evaluate(Some(previous), current, TransportMode::Walking),
            SampleDecision::Accepted {
                is_moving_sample: true,
                ..
            }
        ));
        assert_eq!(
            bicycle_filter.evaluate(Some(previous), current, TransportMode::Bicycle),
            SampleDecision::Rejected(RejectionReason::StationaryNoiseDrift)
        );
    }

    #[test]
    fn reliable_android_sensor_speed_is_used_when_available() {
        let previous = sample(0.0, 0.0, 1_000);
        let mut current = sample(0.0, 0.000_05, 2_000);
        current.reported_speed_mps = Some(2.0);
        let mut filter = GpsFilter::default();
        assert!(matches!(
            filter.evaluate(Some(previous), current, TransportMode::Walking),
            SampleDecision::Accepted {
                is_moving_sample: true,
                derived_speed_mps: Some(speed),
                ..
            } if speed > 1.0
        ));
    }

    #[test]
    fn mode_specific_limits_allow_fast_train_samples() {
        let previous = sample(0.0, 0.0, 1_000);
        let current = sample(0.0, 0.000_5, 2_000);
        let decision = GpsFilter::default().evaluate(Some(previous), current, TransportMode::Train);
        assert!(matches!(decision, SampleDecision::Accepted { .. }));
    }

    #[test]
    fn rejects_implausible_walking_jump() {
        let previous = sample(0.0, 0.0, 1_000);
        let current = sample(0.0, 0.001, 2_000);
        let decision =
            GpsFilter::default().evaluate(Some(previous), current, TransportMode::Walking);
        assert_eq!(
            decision,
            SampleDecision::Rejected(RejectionReason::ImplausibleMovement)
        );
    }

    #[test]
    fn accepts_wall_clock_adjustment_when_monotonic_time_advances() {
        let previous = sample(0.0, 0.0, 2_000);
        let mut current = sample(0.0, 0.000_05, 1_000);
        current.elapsed_realtime_ms = 3_000;
        let decision =
            GpsFilter::default().evaluate(Some(previous), current, TransportMode::Walking);
        assert!(matches!(decision, SampleDecision::Accepted { .. }));
    }

    #[test]
    fn rejects_out_of_order_monotonic_timestamp() {
        let previous = sample(-7.0, 112.0, 1_000);
        let mut current = sample(-7.000_1, 112.0, 3_000);
        current.elapsed_realtime_ms = 500;
        let decision = GpsFilter::default().evaluate(Some(previous), current, TransportMode::Car);
        assert_eq!(
            decision,
            SampleDecision::Rejected(RejectionReason::InvalidTimestamp)
        );
    }
    #[test]
    fn hiking_uses_original_lower_movement_and_displacement_thresholds() {
        let mut previous = sample(0.0, 0.0, 1_000);
        let mut current = sample(0.0, 0.000_024_3, 6_000);
        previous.horizontal_accuracy_m = Some(2.0);
        current.horizontal_accuracy_m = Some(2.0);
        let mut hiking_filter = GpsFilter::default();
        let mut walking_filter = GpsFilter::default();

        assert!(matches!(
            hiking_filter.evaluate(Some(previous), current, TransportMode::Hiking),
            SampleDecision::Accepted {
                is_moving_sample: true,
                ..
            }
        ));
        assert_eq!(
            walking_filter.evaluate(Some(previous), current, TransportMode::Walking),
            SampleDecision::Rejected(RejectionReason::StationaryNoiseDrift)
        );
    }

    #[test]
    fn hiking_rejects_speed_above_original_eighteen_kilometers_per_hour_limit() {
        let previous = sample(0.0, 0.0, 1_000);
        let current = sample(0.0, 0.000_1, 2_000);
        assert_eq!(
            GpsFilter::default().evaluate(Some(previous), current, TransportMode::Hiking),
            SampleDecision::Rejected(RejectionReason::ImplausibleMovement)
        );
    }
}
