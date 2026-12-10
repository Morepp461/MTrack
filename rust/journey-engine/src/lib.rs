//! Deterministic journey state machine for MTrack.
//!
//! All elapsed-time inputs are monotonic milliseconds. Epoch milliseconds are
//! retained only as user-visible event timestamps.

use mtrack_gps_engine::{
    GpsFilter, LocationSample, SampleDecision, TransportMode as GpsTransportMode,
};

const CURRENT_SPEED_STALE_AFTER_MS: u64 = 12_000;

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

impl From<TransportMode> for GpsTransportMode {
    fn from(value: TransportMode) -> Self {
        match value {
            TransportMode::Walking => Self::Walking,
            TransportMode::Running => Self::Running,
            TransportMode::Bicycle => Self::Bicycle,
            TransportMode::Motorcycle => Self::Motorcycle,
            TransportMode::Car => Self::Car,
            TransportMode::Bus => Self::Bus,
            TransportMode::Train => Self::Train,
            TransportMode::Other => Self::Other,
            TransportMode::Hiking => Self::Hiking,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum JourneyStatus {
    Tracking,
    PausedManual,
    PausedAuto,
    Stopped,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PauseReason {
    Manual,
    Auto,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum JourneyError {
    InvalidTimestamp,
    InvalidState,
    InvalidConfiguration,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct JourneyConfig {
    pub auto_pause_enabled: bool,
    pub auto_resume_enabled: bool,
    pub auto_pause_threshold_ms: u64,
    pub auto_pause_required_samples: u32,
    pub auto_resume_confirmation_samples: u32,
}

impl Default for JourneyConfig {
    fn default() -> Self {
        Self {
            auto_pause_enabled: true,
            auto_resume_enabled: true,
            auto_pause_threshold_ms: 20_000,
            auto_pause_required_samples: 3,
            auto_resume_confirmation_samples: 2,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct JourneySnapshot {
    pub status: JourneyStatus,
    pub transport_mode: TransportMode,
    pub total_distance_m: f64,
    pub total_duration_ms: u64,
    pub moving_duration_ms: u64,
    pub stopped_duration_ms: u64,
    pub paused_duration_ms: u64,
    pub current_speed_mps: Option<f64>,
    pub average_speed_mps_moving: Option<f64>,
    pub average_speed_mps_total: Option<f64>,
    pub max_speed_mps: Option<f64>,
    pub accepted_samples: u64,
    pub rejected_samples: u64,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct JourneySegment {
    pub mode: TransportMode,
    pub started_at_epoch_ms: i64,
    pub ended_at_epoch_ms: Option<i64>,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct LocationUpdate {
    pub decision: SampleDecision,
    pub snapshot: JourneySnapshot,
}

#[derive(Debug, Clone)]
pub struct JourneyEngine {
    config: JourneyConfig,
    filter: GpsFilter,
    status: JourneyStatus,
    mode: TransportMode,
    last_elapsed_realtime_ms: u64,
    last_sample: Option<LocationSample>,
    current_speed_mps: Option<f64>,
    total_distance_m: f64,
    total_duration_ms: u64,
    moving_duration_ms: u64,
    stopped_duration_ms: u64,
    paused_duration_ms: u64,
    max_speed_mps: Option<f64>,
    stationary_since_elapsed_ms: Option<u64>,
    last_stationary_sample_elapsed_ms: Option<u64>,
    stationary_sample_count: u32,
    moving_confirmation_count: u32,
    is_moving: bool,
    accepted_samples: u64,
    rejected_samples: u64,
    segments: Vec<JourneySegment>,
}

impl JourneyEngine {
    pub fn start(
        config: JourneyConfig,
        mode: TransportMode,
        start_epoch_ms: i64,
        elapsed_realtime_ms: u64,
    ) -> Result<Self, JourneyError> {
        if start_epoch_ms < 0
            || config.auto_pause_threshold_ms == 0
            || config.auto_pause_required_samples == 0
            || config.auto_resume_confirmation_samples == 0
        {
            return Err(JourneyError::InvalidConfiguration);
        }

        Ok(Self {
            config,
            filter: GpsFilter::default(),
            status: JourneyStatus::Tracking,
            mode,
            last_elapsed_realtime_ms: elapsed_realtime_ms,
            last_sample: None,
            current_speed_mps: None,
            total_distance_m: 0.0,
            total_duration_ms: 0,
            moving_duration_ms: 0,
            stopped_duration_ms: 0,
            paused_duration_ms: 0,
            max_speed_mps: None,
            stationary_since_elapsed_ms: None,
            last_stationary_sample_elapsed_ms: None,
            stationary_sample_count: 0,
            moving_confirmation_count: 0,
            is_moving: false,
            accepted_samples: 0,
            rejected_samples: 0,
            segments: vec![JourneySegment {
                mode,
                started_at_epoch_ms: start_epoch_ms,
                ended_at_epoch_ms: None,
            }],
        })
    }

    /// Restore a persisted journey after process death or device restart.
    /// The restored engine starts paused so downtime is never misreported as movement.
    #[allow(clippy::too_many_arguments)]
    pub fn restore(
        config: JourneyConfig,
        mode: TransportMode,
        start_epoch_ms: i64,
        elapsed_realtime_ms: u64,
        total_distance_m: f64,
        total_duration_ms: u64,
        moving_duration_ms: u64,
        stopped_duration_ms: u64,
        paused_duration_ms: u64,
        max_speed_mps: Option<f64>,
        last_sample: Option<LocationSample>,
    ) -> Result<Self, JourneyError> {
        if start_epoch_ms < 0
            || config.auto_pause_threshold_ms == 0
            || config.auto_pause_required_samples == 0
            || config.auto_resume_confirmation_samples == 0
            || !total_distance_m.is_finite()
            || total_distance_m < 0.0
            || moving_duration_ms
                .saturating_add(stopped_duration_ms)
                .saturating_add(paused_duration_ms)
                > total_duration_ms
            || max_speed_mps.is_some_and(|speed| !speed.is_finite() || speed < 0.0)
        {
            return Err(JourneyError::InvalidConfiguration);
        }

        if let Some(sample) = last_sample {
            if sample.elapsed_realtime_ms > elapsed_realtime_ms
                || !sample.latitude_deg.is_finite()
                || !sample.longitude_deg.is_finite()
                || !(-90.0..=90.0).contains(&sample.latitude_deg)
                || !(-180.0..=180.0).contains(&sample.longitude_deg)
            {
                return Err(JourneyError::InvalidConfiguration);
            }
        }

        Ok(Self {
            config,
            filter: GpsFilter::default(),
            status: JourneyStatus::Tracking,
            mode,
            last_elapsed_realtime_ms: elapsed_realtime_ms,
            last_sample,
            current_speed_mps: None,
            total_distance_m,
            total_duration_ms,
            moving_duration_ms,
            stopped_duration_ms,
            paused_duration_ms,
            max_speed_mps,
            stationary_since_elapsed_ms: None,
            last_stationary_sample_elapsed_ms: None,
            stationary_sample_count: 0,
            moving_confirmation_count: 0,
            is_moving: false,
            accepted_samples: 0,
            rejected_samples: 0,
            segments: vec![JourneySegment {
                mode,
                started_at_epoch_ms: start_epoch_ms,
                ended_at_epoch_ms: None,
            }],
        })
    }

    pub fn set_auto_pause_enabled(&mut self, enabled: bool) {
        self.config.auto_pause_enabled = enabled;
    }

    pub fn set_auto_resume_enabled(&mut self, enabled: bool) {
        self.config.auto_resume_enabled = enabled;
    }

    pub fn set_gps_profile_high_accuracy(&mut self, enabled: bool) {
        self.filter
            .set_max_horizontal_accuracy_m(if enabled { 35.0 } else { 55.0 });
    }

    fn advance_clock(&mut self, elapsed_realtime_ms: u64) -> Result<(), JourneyError> {
        let delta = elapsed_realtime_ms
            .checked_sub(self.last_elapsed_realtime_ms)
            .ok_or(JourneyError::InvalidTimestamp)?;
        self.last_elapsed_realtime_ms = elapsed_realtime_ms;
        self.total_duration_ms = self.total_duration_ms.saturating_add(delta);
        match self.status {
            JourneyStatus::Tracking => {
                if self.is_moving {
                    self.moving_duration_ms = self.moving_duration_ms.saturating_add(delta);
                } else {
                    self.stopped_duration_ms = self.stopped_duration_ms.saturating_add(delta);
                }
            }
            JourneyStatus::PausedManual => {
                self.paused_duration_ms = self.paused_duration_ms.saturating_add(delta);
            }
            JourneyStatus::PausedAuto => {
                // The original tracker treats auto-paused time as stopped time.
                self.stopped_duration_ms = self.stopped_duration_ms.saturating_add(delta);
            }
            JourneyStatus::Stopped => return Err(JourneyError::InvalidState),
        }
        Ok(())
    }

    pub fn pause(
        &mut self,
        reason: PauseReason,
        epoch_ms: i64,
        elapsed_realtime_ms: u64,
    ) -> Result<JourneySnapshot, JourneyError> {
        if self.status != JourneyStatus::Tracking || epoch_ms < 0 {
            return Err(JourneyError::InvalidState);
        }
        self.advance_clock(elapsed_realtime_ms)?;
        self.status = match reason {
            PauseReason::Manual => JourneyStatus::PausedManual,
            PauseReason::Auto => JourneyStatus::PausedAuto,
        };
        self.current_speed_mps = None;
        self.is_moving = false;
        self.reset_stationary_evidence();
        self.moving_confirmation_count = 0;
        Ok(self.snapshot())
    }

    pub fn resume(
        &mut self,
        epoch_ms: i64,
        elapsed_realtime_ms: u64,
    ) -> Result<JourneySnapshot, JourneyError> {
        if !matches!(
            self.status,
            JourneyStatus::PausedManual | JourneyStatus::PausedAuto
        ) || epoch_ms < 0
        {
            return Err(JourneyError::InvalidState);
        }
        self.advance_clock(elapsed_realtime_ms)?;
        self.status = JourneyStatus::Tracking;
        // Never connect GPS points across a manual pause or an interrupted session.
        self.last_sample = None;
        self.filter.reset_speed_history();
        self.is_moving = false;
        self.reset_stationary_evidence();
        self.moving_confirmation_count = 0;
        Ok(self.snapshot())
    }

    pub fn change_transport_mode(
        &mut self,
        mode: TransportMode,
        epoch_ms: i64,
        elapsed_realtime_ms: u64,
    ) -> Result<JourneySnapshot, JourneyError> {
        if self.status == JourneyStatus::Stopped || epoch_ms < 0 {
            return Err(JourneyError::InvalidState);
        }
        self.advance_clock(elapsed_realtime_ms)?;
        if let Some(active) = self.segments.last_mut() {
            active.ended_at_epoch_ms = Some(epoch_ms);
        }
        self.mode = mode;
        self.segments.push(JourneySegment {
            mode,
            started_at_epoch_ms: epoch_ms,
            ended_at_epoch_ms: None,
        });
        self.last_sample = None;
        self.filter.reset_speed_history();
        self.current_speed_mps = None;
        self.is_moving = false;
        self.reset_stationary_evidence();
        self.moving_confirmation_count = 0;
        Ok(self.snapshot())
    }

    pub fn ingest_location(
        &mut self,
        sample: LocationSample,
        elapsed_realtime_ms: u64,
    ) -> Result<LocationUpdate, JourneyError> {
        if self.status == JourneyStatus::Stopped {
            return Err(JourneyError::InvalidState);
        }
        self.advance_clock(elapsed_realtime_ms)?;

        // A queued location callback can arrive after the user manually pauses.
        // Keep accounting paused time, but never let that callback alter the route.
        if self.status == JourneyStatus::PausedManual {
            self.rejected_samples = self.rejected_samples.saturating_add(1);
            self.current_speed_mps = None;
            return Ok(LocationUpdate {
                decision: SampleDecision::Rejected(
                    mtrack_gps_engine::RejectionReason::JourneyPaused,
                ),
                snapshot: self.snapshot(),
            });
        }

        let decision = self
            .filter
            .evaluate(self.last_sample, sample, self.mode.into());
        match decision {
            SampleDecision::Accepted {
                segment_distance_m,
                derived_speed_mps,
                is_moving_sample,
            } => {
                self.accepted_samples = self.accepted_samples.saturating_add(1);
                self.last_sample = Some(sample);
                self.current_speed_mps = derived_speed_mps;

                if is_moving_sample {
                    self.reset_stationary_evidence();

                    if self.status == JourneyStatus::PausedAuto {
                        self.moving_confirmation_count =
                            self.moving_confirmation_count.saturating_add(1);
                        if self.config.auto_resume_enabled
                            && self.moving_confirmation_count
                                >= self.config.auto_resume_confirmation_samples
                        {
                            self.status = JourneyStatus::Tracking;
                            self.is_moving = true;
                            self.moving_confirmation_count = 0;
                            self.total_distance_m += segment_distance_m;
                            if let Some(speed) = derived_speed_mps {
                                self.max_speed_mps =
                                    Some(self.max_speed_mps.map_or(speed, |v| v.max(speed)));
                            }
                        }
                    } else {
                        self.is_moving = true;
                        self.moving_confirmation_count = 0;
                        self.total_distance_m += segment_distance_m;
                        if let Some(speed) = derived_speed_mps {
                            self.max_speed_mps =
                                Some(self.max_speed_mps.map_or(speed, |v| v.max(speed)));
                        }
                    }
                } else {
                    self.is_moving = false;
                    self.moving_confirmation_count = 0;
                    if self.status == JourneyStatus::Tracking {
                        self.record_stationary_sample(elapsed_realtime_ms);
                    }
                }
            }
            SampleDecision::Rejected(reason) => {
                self.rejected_samples = self.rejected_samples.saturating_add(1);
                self.current_speed_mps = match reason {
                    mtrack_gps_engine::RejectionReason::StationaryNoiseDrift => Some(0.0),
                    _ => None,
                };
                self.moving_confirmation_count = 0;
                if self.status == JourneyStatus::Tracking {
                    if reason == mtrack_gps_engine::RejectionReason::StationaryNoiseDrift {
                        self.is_moving = false;
                        self.record_stationary_sample(elapsed_realtime_ms);
                    } else {
                        // Invalid, duplicate, low-accuracy, and implausible fixes
                        // are not evidence that the user is stationary.
                        self.reset_stationary_evidence();
                    }
                }
            }
        }

        self.maybe_auto_pause(elapsed_realtime_ms);

        Ok(LocationUpdate {
            decision,
            snapshot: self.snapshot(),
        })
    }

    fn reset_stationary_evidence(&mut self) {
        self.stationary_since_elapsed_ms = None;
        self.last_stationary_sample_elapsed_ms = None;
        self.stationary_sample_count = 0;
    }

    fn record_stationary_sample(&mut self, elapsed_realtime_ms: u64) {
        if self.stationary_since_elapsed_ms.is_none() {
            self.stationary_since_elapsed_ms = Some(elapsed_realtime_ms);
        }
        self.last_stationary_sample_elapsed_ms = Some(elapsed_realtime_ms);
        self.stationary_sample_count = self.stationary_sample_count.saturating_add(1);
    }

    fn maybe_auto_pause(&mut self, elapsed_realtime_ms: u64) {
        let recent_stationary_evidence =
            self.last_stationary_sample_elapsed_ms.is_some_and(|last| {
                elapsed_realtime_ms.saturating_sub(last) <= self.config.auto_pause_threshold_ms
            });
        if self.status == JourneyStatus::Tracking
            && self.config.auto_pause_enabled
            && self.stationary_sample_count >= self.config.auto_pause_required_samples
            && recent_stationary_evidence
            && self.stationary_since_elapsed_ms.is_some_and(|since| {
                elapsed_realtime_ms.saturating_sub(since) >= self.config.auto_pause_threshold_ms
            })
        {
            self.status = JourneyStatus::PausedAuto;
            self.is_moving = false;
            self.current_speed_mps = None;
            self.moving_confirmation_count = 0;
            // Match the original coordinator: reset the GPS validator when
            // auto-pause begins so post-pause distance starts from a new anchor.
            self.last_sample = None;
            self.filter.reset_speed_history();
            self.reset_stationary_evidence();
        }
    }

    pub fn tick(&mut self, elapsed_realtime_ms: u64) -> Result<JourneySnapshot, JourneyError> {
        if self.status == JourneyStatus::Stopped {
            return Err(JourneyError::InvalidState);
        }
        self.advance_clock(elapsed_realtime_ms)?;
        if self.status == JourneyStatus::Tracking
            && self.last_sample.is_none_or(|sample| {
                elapsed_realtime_ms.saturating_sub(sample.elapsed_realtime_ms)
                    > CURRENT_SPEED_STALE_AFTER_MS
            })
        {
            self.current_speed_mps = None;
            self.is_moving = false;
        }
        self.maybe_auto_pause(elapsed_realtime_ms);
        Ok(self.snapshot())
    }

    pub fn stop(
        &mut self,
        epoch_ms: i64,
        elapsed_realtime_ms: u64,
    ) -> Result<JourneySnapshot, JourneyError> {
        if self.status == JourneyStatus::Stopped || epoch_ms < 0 {
            return Err(JourneyError::InvalidState);
        }
        self.advance_clock(elapsed_realtime_ms)?;
        if let Some(active) = self.segments.last_mut() {
            active.ended_at_epoch_ms = Some(epoch_ms);
        }
        self.status = JourneyStatus::Stopped;
        self.current_speed_mps = None;
        self.is_moving = false;
        Ok(self.snapshot())
    }

    #[must_use]
    pub fn snapshot(&self) -> JourneySnapshot {
        JourneySnapshot {
            status: self.status,
            transport_mode: self.mode,
            total_distance_m: self.total_distance_m,
            total_duration_ms: self.total_duration_ms,
            moving_duration_ms: self.moving_duration_ms,
            stopped_duration_ms: self.stopped_duration_ms,
            paused_duration_ms: self.paused_duration_ms,
            current_speed_mps: self.current_speed_mps,
            average_speed_mps_moving: (self.moving_duration_ms > 0)
                .then_some(self.total_distance_m / (self.moving_duration_ms as f64 / 1_000.0)),
            average_speed_mps_total: (self.total_duration_ms > 0)
                .then_some(self.total_distance_m / (self.total_duration_ms as f64 / 1_000.0)),
            max_speed_mps: self.max_speed_mps,
            accepted_samples: self.accepted_samples,
            rejected_samples: self.rejected_samples,
        }
    }

    #[must_use]
    pub fn segments(&self) -> &[JourneySegment] {
        &self.segments
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn config() -> JourneyConfig {
        JourneyConfig {
            auto_pause_enabled: false,
            auto_resume_enabled: true,
            auto_pause_threshold_ms: 5_000,
            auto_pause_required_samples: 3,
            auto_resume_confirmation_samples: 2,
        }
    }

    fn location(lat: f64, lon: f64, time: i64) -> LocationSample {
        let (latitude_deg, longitude_deg) = if lat.abs() < 1.0 && lon.abs() < 1.0 {
            (lat - 7.9, lon + 112.6)
        } else {
            (lat, lon)
        };
        LocationSample {
            latitude_deg,
            longitude_deg,
            timestamp_epoch_ms: time,
            elapsed_realtime_ms: time as u64,
            horizontal_accuracy_m: Some(4.0),
            reported_speed_mps: None,
        }
    }

    #[test]
    fn accounts_paused_time_separately_from_total() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Walking, 10_000, 100).unwrap();
        engine.pause(PauseReason::Manual, 15_000, 5_100).unwrap();
        engine.resume(25_000, 15_100).unwrap();
        let summary = engine.stop(35_000, 25_100).unwrap();
        assert_eq!(summary.total_duration_ms, 25_000);
        assert_eq!(summary.paused_duration_ms, 10_000);
        assert_eq!(
            summary.moving_duration_ms + summary.stopped_duration_ms + summary.paused_duration_ms,
            25_000
        );
    }

    #[test]
    fn restores_persisted_metrics_as_tracking_without_counting_downtime_or_bridging_route_gap() {
        let restored = JourneyEngine::restore(
            config(),
            TransportMode::Car,
            10_000,
            50_000,
            1_250.0,
            30_000,
            20_000,
            5_000,
            5_000,
            Some(18.0),
            None,
        )
        .unwrap();

        let snapshot = restored.snapshot();
        assert_eq!(snapshot.status, JourneyStatus::Tracking);
        assert_eq!(snapshot.total_distance_m, 1_250.0);
        assert_eq!(snapshot.total_duration_ms, 30_000);
        assert_eq!(snapshot.moving_duration_ms, 20_000);
        assert_eq!(snapshot.stopped_duration_ms, 5_000);
        assert_eq!(snapshot.paused_duration_ms, 5_000);

        let mut restored = restored;
        let first_fix = restored
            .ingest_location(location(1.0, 1.0, 50_500), 50_500)
            .unwrap();
        assert_eq!(first_fix.snapshot.total_distance_m, 1_250.0);
        assert_eq!(first_fix.snapshot.status, JourneyStatus::Tracking);
    }

    #[test]
    fn manual_resume_does_not_add_distance_across_the_pause_gap() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 10_100), 200)
            .unwrap();
        engine.pause(PauseReason::Manual, 11_000, 1_100).unwrap();
        engine.resume(3_600_000, 3_600_100).unwrap();
        let resumed = engine
            .ingest_location(location(1.0, 1.0, 3_601_000), 3_601_000)
            .unwrap();
        assert_eq!(resumed.snapshot.total_distance_m, 0.0);
    }

    #[test]
    fn auto_pause_and_resume_require_configured_stationary_and_movement_confirmation() {
        let mut auto_config = config();
        auto_config.auto_pause_enabled = true;
        auto_config.auto_pause_threshold_ms = 3_000;
        auto_config.auto_pause_required_samples = 3;
        auto_config.auto_resume_confirmation_samples = 2;
        let mut engine =
            JourneyEngine::start(auto_config, TransportMode::Walking, 10_000, 100).unwrap();

        engine
            .ingest_location(location(0.0, 0.0, 11_000), 1_000)
            .unwrap();
        engine
            .ingest_location(location(0.000_009, 0.0, 14_000), 4_000)
            .unwrap();
        let paused = engine
            .ingest_location(location(0.000_018, 0.0, 17_000), 7_000)
            .unwrap();
        assert_eq!(paused.snapshot.status, JourneyStatus::PausedAuto);

        let first_post_pause_fix = engine
            .ingest_location(location(0.000_060, 0.0, 18_000), 8_000)
            .unwrap();
        assert_eq!(
            first_post_pause_fix.snapshot.status,
            JourneyStatus::PausedAuto
        );
        assert_eq!(first_post_pause_fix.snapshot.total_distance_m, 0.0);

        let first_movement = engine
            .ingest_location(location(0.000_110, 0.0, 19_000), 9_000)
            .unwrap();
        assert_eq!(first_movement.snapshot.status, JourneyStatus::PausedAuto);

        let resumed = engine
            .ingest_location(location(0.000_160, 0.0, 20_000), 10_000)
            .unwrap();
        assert_eq!(resumed.snapshot.status, JourneyStatus::Tracking);
        assert!(resumed.snapshot.total_distance_m > 4.0);
        assert!(resumed.snapshot.total_distance_m < 10.0);
    }

    #[test]
    fn stationary_one_second_ticks_never_increment_moving_time_or_distance() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 1_000), 1_000)
            .unwrap();

        let snapshot = engine.tick(6_000).unwrap();

        assert_eq!(snapshot.total_duration_ms, 5_900);
        assert_eq!(snapshot.stopped_duration_ms, 5_900);
        assert_eq!(snapshot.moving_duration_ms, 0);
        assert_eq!(snapshot.total_distance_m, 0.0);
        assert_eq!(snapshot.max_speed_mps, None);
    }

    #[test]
    fn auto_pause_tick_requires_three_recent_stationary_samples() {
        let mut auto_config = config();
        auto_config.auto_pause_enabled = true;
        auto_config.auto_pause_threshold_ms = 20_000;
        auto_config.auto_pause_required_samples = 3;
        let mut engine =
            JourneyEngine::start(auto_config, TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 11_000), 1_000)
            .unwrap();
        engine
            .ingest_location(location(0.000_009, 0.0, 15_000), 5_000)
            .unwrap();
        engine
            .ingest_location(location(0.000_018, 0.0, 21_000), 11_000)
            .unwrap();

        let paused = engine.tick(21_000).unwrap();
        assert_eq!(paused.status, JourneyStatus::PausedAuto);
    }

    #[test]
    fn auto_pause_tick_does_not_pause_after_only_one_stationary_sample() {
        let mut auto_config = config();
        auto_config.auto_pause_enabled = true;
        auto_config.auto_pause_threshold_ms = 20_000;
        auto_config.auto_pause_required_samples = 3;
        let mut engine =
            JourneyEngine::start(auto_config, TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 11_000), 1_000)
            .unwrap();

        let snapshot = engine.tick(21_000).unwrap();
        assert_eq!(snapshot.status, JourneyStatus::Tracking);
    }

    #[test]
    fn stale_stationary_evidence_does_not_trigger_auto_pause() {
        let mut auto_config = config();
        auto_config.auto_pause_enabled = true;
        auto_config.auto_pause_threshold_ms = 20_000;
        auto_config.auto_pause_required_samples = 3;
        let mut engine =
            JourneyEngine::start(auto_config, TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 11_000), 1_000)
            .unwrap();
        engine
            .ingest_location(location(0.000_009, 0.0, 15_000), 5_000)
            .unwrap();
        engine
            .ingest_location(location(0.000_018, 0.0, 21_000), 11_000)
            .unwrap();

        let snapshot = engine.tick(40_000).unwrap();
        assert_eq!(snapshot.status, JourneyStatus::Tracking);
    }

    #[test]
    fn auto_paused_time_is_counted_as_stopped_not_manual_pause() {
        let mut auto_config = config();
        auto_config.auto_pause_enabled = true;
        auto_config.auto_pause_threshold_ms = 1_000;
        auto_config.auto_pause_required_samples = 1;
        let mut engine =
            JourneyEngine::start(auto_config, TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 11_000), 1_000)
            .unwrap();
        engine.tick(2_000).unwrap();
        let paused = engine.tick(7_000).unwrap();

        assert_eq!(paused.status, JourneyStatus::PausedAuto);
        assert_eq!(paused.paused_duration_ms, 0);
        assert!(paused.stopped_duration_ms >= 6_000);
    }

    #[test]
    fn duplicate_points_reset_auto_pause_stationary_confirmation() {
        let mut auto_config = config();
        auto_config.auto_pause_enabled = true;
        auto_config.auto_pause_threshold_ms = 10_000;
        auto_config.auto_pause_required_samples = 3;
        let mut engine =
            JourneyEngine::start(auto_config, TransportMode::Walking, 10_000, 100).unwrap();

        engine
            .ingest_location(location(0.0, 0.0, 11_000), 1_000)
            .unwrap();
        let duplicate = engine
            .ingest_location(location(0.0, 0.0, 11_500), 1_500)
            .unwrap();
        assert_eq!(
            duplicate.decision,
            SampleDecision::Rejected(mtrack_gps_engine::RejectionReason::DuplicatePoint)
        );

        let snapshot = engine.tick(12_000).unwrap();
        assert_eq!(snapshot.status, JourneyStatus::Tracking);
    }

    #[test]
    fn queued_location_after_manual_pause_cannot_change_distance_or_speed() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 10_100), 200)
            .unwrap();
        engine.pause(PauseReason::Manual, 11_000, 1_100).unwrap();

        let update = engine
            .ingest_location(location(0.0, 0.001, 12_000), 2_100)
            .unwrap();

        assert_eq!(
            update.decision,
            SampleDecision::Rejected(mtrack_gps_engine::RejectionReason::JourneyPaused)
        );
        assert_eq!(update.snapshot.total_distance_m, 0.0);
        assert_eq!(update.snapshot.current_speed_mps, None);
        assert_eq!(update.snapshot.status, JourneyStatus::PausedManual);
    }

    #[test]
    fn runtime_auto_pause_toggle_disables_stationary_pause() {
        let mut auto_config = config();
        auto_config.auto_pause_enabled = true;
        auto_config.auto_pause_threshold_ms = 2_000;
        auto_config.auto_pause_required_samples = 3;
        let mut engine =
            JourneyEngine::start(auto_config, TransportMode::Walking, 10_000, 100).unwrap();
        engine.set_auto_pause_enabled(false);
        engine
            .ingest_location(location(0.0, 0.0, 11_000), 1_000)
            .unwrap();
        engine
            .ingest_location(location(0.000_004, 0.0, 12_000), 2_000)
            .unwrap();
        let update = engine
            .ingest_location(location(0.000_008, 0.0, 14_000), 4_000)
            .unwrap();
        assert_eq!(update.snapshot.status, JourneyStatus::Tracking);
    }

    #[test]
    fn rejects_invalid_monotonic_clock() {
        let mut engine = JourneyEngine::start(config(), TransportMode::Car, 10_000, 100).unwrap();
        assert_eq!(
            engine.pause(PauseReason::Manual, 11_000, 99),
            Err(JourneyError::InvalidTimestamp)
        );
    }

    #[test]
    fn records_multi_mode_segments() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .change_transport_mode(TransportMode::Bus, 20_000, 10_100)
            .unwrap();
        assert_eq!(engine.segments().len(), 2);
        assert_eq!(engine.segments()[0].ended_at_epoch_ms, Some(20_000));
        assert_eq!(engine.segments()[1].mode, TransportMode::Bus);
    }

    #[test]
    fn current_speed_becomes_unavailable_after_gps_fixes_go_stale() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 1_000), 1_000)
            .unwrap();
        let moving = engine
            .ingest_location(location(0.0, 0.000_05, 2_000), 2_000)
            .unwrap();
        assert!(moving.snapshot.current_speed_mps.unwrap_or(0.0) > 0.0);

        let stale = engine.tick(32_001).unwrap();
        assert_eq!(stale.current_speed_mps, None);
    }

    #[test]
    fn first_gps_fix_initializes_moving_state_from_reliable_sensor_speed() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Bicycle, 10_000, 100).unwrap();
        let mut first = location(0.0, 0.0, 11_000);
        first.reported_speed_mps = Some(0.72);
        let update = engine.ingest_location(first, 1_000).unwrap();

        assert!(matches!(
            update.decision,
            SampleDecision::Accepted {
                segment_distance_m: 0.0,
                is_moving_sample: true,
                ..
            }
        ));
        assert_eq!(update.snapshot.moving_duration_ms, 0);
        assert_eq!(update.snapshot.current_speed_mps, Some(0.72));
    }

    #[test]
    fn reliable_sensor_speed_matches_original_validator_when_displacement_exceeds_floor() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Bicycle, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 11_000), 1_000)
            .unwrap();

        let mut movement = location(0.0, 0.000_09, 26_000);
        movement.reported_speed_mps = Some(0.72);
        let update = engine.ingest_location(movement, 16_000).unwrap();

        assert!(matches!(
            update.decision,
            SampleDecision::Accepted {
                is_moving_sample: true,
                segment_distance_m,
                ..
            } if segment_distance_m > 9.0
        ));
        assert!(update.snapshot.total_distance_m > 9.0);
        assert_eq!(update.snapshot.max_speed_mps, Some(0.72));
        assert_eq!(update.snapshot.current_speed_mps, Some(0.72));

        let after_one_second = engine.tick(17_000).unwrap();
        assert_eq!(after_one_second.moving_duration_ms, 1_000);
    }

    #[test]
    fn low_speed_gps_drift_does_not_change_distance_or_movement_statistics() {
        let mut engine = JourneyEngine::start(
            JourneyConfig::default(),
            TransportMode::Bicycle,
            10_000,
            100,
        )
        .unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 1_000), 1_000)
            .unwrap();

        // About 0.67 m/s (2.4 km/h), but less than the bicycle accuracy floor.
        let update = engine
            .ingest_location(location(0.0, 0.000_03, 6_000), 6_000)
            .unwrap();

        assert_eq!(
            update.decision,
            SampleDecision::Rejected(mtrack_gps_engine::RejectionReason::StationaryNoiseDrift)
        );
        assert_eq!(update.snapshot.accepted_samples, 1);
        assert_eq!(update.snapshot.rejected_samples, 1);
        assert_eq!(update.snapshot.total_distance_m, 0.0);
        assert_eq!(update.snapshot.max_speed_mps, None);
        assert_eq!(update.snapshot.moving_duration_ms, 0);
        assert!(update.snapshot.stopped_duration_ms >= 5_000);
        assert_eq!(update.snapshot.current_speed_mps, Some(0.0));
    }

    #[test]
    fn rejected_sample_does_not_increase_distance() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .ingest_location(location(0.0, 0.0, 10_100), 200)
            .unwrap();
        let update = engine
            .ingest_location(location(0.0, 0.000_001, 11_100), 1_200)
            .unwrap();
        assert_eq!(update.snapshot.total_distance_m, 0.0);
        assert_eq!(update.snapshot.rejected_samples, 1);
    }
    #[test]
    fn hiking_mode_is_retained_in_journey_and_mode_segments() {
        let mut engine =
            JourneyEngine::start(config(), TransportMode::Walking, 10_000, 100).unwrap();
        engine
            .change_transport_mode(TransportMode::Hiking, 20_000, 10_100)
            .unwrap();
        assert_eq!(engine.snapshot().transport_mode, TransportMode::Hiking);
        assert_eq!(
            engine.segments().last().unwrap().mode,
            TransportMode::Hiking
        );
    }
}
