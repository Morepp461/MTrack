//! Deterministic GPS validation and geodesic primitives for MTrack.
//!
//! This crate deliberately contains no Android APIs and no I/O. Android location
//! objects must be converted into LocationSample by the Kotlin platform layer.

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
}

impl TransportMode {
    /// Conservative plausibility ceiling in m/s, not a target or expected speed.
    /// Values are mode-specific so rail and road journeys are not judged by pedestrian limits.
    fn plausibility_ceiling_mps(self) -> f64 {
        match self {
            Self::Walking => 4.5,
            Self::Running => 12.0,
            Self::Bicycle => 35.0,
            Self::Motorcycle | Self::Car => 100.0,
            Self::Bus => 65.0,
            Self::Train | Self::Other => 140.0,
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
    ImplausibleMovement,
    JourneyPaused,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum SampleDecision {
    Accepted {
        segment_distance_m: f64,
        derived_speed_mps: Option<f64>,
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
            max_horizontal_accuracy_m: 50.0,
            duplicate_distance_m: 1.0,
            minimum_time_delta_ms: 250,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct GpsFilter {
    config: FilterConfig,
}

impl GpsFilter {
    #[must_use]
    pub const fn new(config: FilterConfig) -> Self {
        Self { config }
    }

    /// Validate a sample against the previously accepted sample.
    /// The first valid sample is accepted with zero distance and no derived speed.
    #[must_use]
    pub fn evaluate(
        &self,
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
        if let Some(accuracy) = current.horizontal_accuracy_m {
            if !accuracy.is_finite() || accuracy < 0.0 {
                return SampleDecision::Rejected(RejectionReason::InvalidAccuracy);
            }
            if accuracy > self.config.max_horizontal_accuracy_m {
                return SampleDecision::Rejected(RejectionReason::AccuracyTooLow);
            }
        }

        let Some(previous) = previous else {
            return SampleDecision::Accepted {
                segment_distance_m: 0.0,
                derived_speed_mps: None,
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

        let distance = haversine_distance_m(
            previous.latitude_deg,
            previous.longitude_deg,
            current.latitude_deg,
            current.longitude_deg,
        );
        if distance < self.config.duplicate_distance_m {
            return SampleDecision::Rejected(RejectionReason::DuplicatePoint);
        }

        let speed = distance / (delta_ms as f64 / 1_000.0);
        if !speed.is_finite() || speed > mode.plausibility_ceiling_mps() {
            return SampleDecision::Rejected(RejectionReason::ImplausibleMovement);
        }

        SampleDecision::Accepted {
            segment_distance_m: distance,
            derived_speed_mps: Some(speed),
        }
    }
}

impl Default for GpsFilter {
    fn default() -> Self {
        Self::new(FilterConfig::default())
    }
}

#[must_use]
pub fn is_valid_coordinate(latitude_deg: f64, longitude_deg: f64) -> bool {
    latitude_deg.is_finite()
        && longitude_deg.is_finite()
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
        LocationSample {
            latitude_deg: lat,
            longitude_deg: lon,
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
            GpsFilter::default().evaluate(None, sample(91.0, 0.0, 1_000), TransportMode::Walking);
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
                derived_speed_mps: None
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
        let mut current = sample(0.0, 0.000_01, 1_000);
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
}
