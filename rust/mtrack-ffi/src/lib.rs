#![allow(unsafe_code)]
#![allow(non_snake_case)]

use jni::objects::JObject;
use jni::sys::{jboolean, jdouble, jint, jlong, jlongArray, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use mtrack_gps_engine::LocationSample;
use mtrack_journey_engine::{
    JourneyConfig, JourneyEngine, JourneyStatus, PauseReason, TransportMode,
};
use std::sync::{Mutex, OnceLock};

static ENGINE: OnceLock<Mutex<Option<JourneyEngine>>> = OnceLock::new();

fn engine() -> &'static Mutex<Option<JourneyEngine>> {
    ENGINE.get_or_init(|| Mutex::new(None))
}

fn mode_from_int(value: jint) -> TransportMode {
    match value {
        0 => TransportMode::Walking,
        1 => TransportMode::Running,
        2 => TransportMode::Bicycle,
        3 => TransportMode::Motorcycle,
        4 => TransportMode::Car,
        5 => TransportMode::Bus,
        6 => TransportMode::Train,
        8 => TransportMode::Hiking,
        _ => TransportMode::Other,
    }
}

fn snapshot_values(engine: &JourneyEngine) -> [jlong; 12] {
    let s = engine.snapshot();
    let status = match s.status {
        JourneyStatus::Tracking => 1,
        JourneyStatus::PausedManual => 2,
        JourneyStatus::PausedAuto => 3,
        JourneyStatus::Stopped => 4,
    };
    [
        status,
        (s.total_distance_m * 1_000.0) as jlong,
        s.total_duration_ms as jlong,
        s.moving_duration_ms as jlong,
        s.stopped_duration_ms as jlong,
        s.paused_duration_ms as jlong,
        s.current_speed_mps.map_or(-1, |v| (v * 1_000.0) as jlong),
        s.average_speed_mps_moving
            .map_or(-1, |v| (v * 1_000.0) as jlong),
        s.average_speed_mps_total
            .map_or(-1, |v| (v * 1_000.0) as jlong),
        s.max_speed_mps.map_or(-1, |v| (v * 1_000.0) as jlong),
        s.accepted_samples as jlong,
        s.rejected_samples as jlong,
    ]
}

fn write_array(env: &mut JNIEnv<'_>, values: &[jlong]) -> jlongArray {
    match env.new_long_array(values.len() as i32) {
        Ok(array) => {
            let _ = env.set_long_array_region(&array, 0, values);
            array.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeStart(
    _env: JNIEnv,
    _this: JObject<'_>,
    mode: jint,
    epoch_ms: jlong,
    elapsed_ms: jlong,
) -> jint {
    if epoch_ms < 0 || elapsed_ms < 0 {
        return -1;
    }
    let Ok(mut guard) = engine().lock() else {
        return -2;
    };
    match JourneyEngine::start(
        JourneyConfig::default(),
        mode_from_int(mode),
        epoch_ms,
        elapsed_ms as u64,
    ) {
        Ok(value) => {
            *guard = Some(value);
            0
        }
        Err(_) => -3,
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeRestore(
    _env: JNIEnv,
    _this: JObject<'_>,
    mode: jint,
    start_epoch_ms: jlong,
    elapsed_ms: jlong,
    distance_mm: jlong,
    total_ms: jlong,
    moving_ms: jlong,
    stopped_ms: jlong,
    paused_ms: jlong,
    max_speed_mmps: jlong,
    last_latitude: jdouble,
    last_longitude: jdouble,
    last_epoch_ms: jlong,
    last_elapsed_ms: jlong,
    accuracy_m: jdouble,
) -> jboolean {
    if start_epoch_ms < 0
        || elapsed_ms < 0
        || distance_mm < 0
        || total_ms < 0
        || moving_ms < 0
        || stopped_ms < 0
        || paused_ms < 0
    {
        return JNI_FALSE;
    }

    let last_sample = if last_epoch_ms >= 0 && last_elapsed_ms >= 0 {
        Some(LocationSample {
            latitude_deg: last_latitude,
            longitude_deg: last_longitude,
            timestamp_epoch_ms: last_epoch_ms,
            elapsed_realtime_ms: last_elapsed_ms as u64,
            horizontal_accuracy_m: (accuracy_m >= 0.0).then_some(accuracy_m),
            reported_speed_mps: None,
        })
    } else {
        None
    };

    let Ok(mut guard) = engine().lock() else {
        return JNI_FALSE;
    };
    match JourneyEngine::restore(
        JourneyConfig::default(),
        mode_from_int(mode),
        start_epoch_ms,
        elapsed_ms as u64,
        distance_mm as f64 / 1_000.0,
        total_ms as u64,
        moving_ms as u64,
        stopped_ms as u64,
        paused_ms as u64,
        (max_speed_mmps >= 0).then_some(max_speed_mmps as f64 / 1_000.0),
        last_sample,
    ) {
        Ok(restored) => {
            *guard = Some(restored);
            JNI_TRUE
        }
        Err(_) => JNI_FALSE,
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeConfigure(
    _env: JNIEnv,
    _this: JObject<'_>,
    auto_pause_enabled: jboolean,
    auto_resume_enabled: jboolean,
    gps_profile_high_accuracy: jboolean,
) -> jboolean {
    let Ok(mut guard) = engine().lock() else {
        return JNI_FALSE;
    };
    let Some(value) = guard.as_mut() else {
        return JNI_FALSE;
    };
    value.set_auto_pause_enabled(auto_pause_enabled == JNI_TRUE);
    value.set_auto_resume_enabled(auto_resume_enabled == JNI_TRUE);
    value.set_gps_profile_high_accuracy(gps_profile_high_accuracy == JNI_TRUE);
    JNI_TRUE
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativePause(
    _env: JNIEnv,
    _this: JObject<'_>,
    epoch_ms: jlong,
    elapsed_ms: jlong,
) -> jboolean {
    let Ok(mut guard) = engine().lock() else {
        return JNI_FALSE;
    };
    let Some(value) = guard.as_mut() else {
        return JNI_FALSE;
    };
    if epoch_ms < 0 || elapsed_ms < 0 {
        return JNI_FALSE;
    }
    if value
        .pause(PauseReason::Manual, epoch_ms, elapsed_ms as u64)
        .is_ok()
    {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeResume(
    _env: JNIEnv,
    _this: JObject<'_>,
    epoch_ms: jlong,
    elapsed_ms: jlong,
) -> jboolean {
    let Ok(mut guard) = engine().lock() else {
        return JNI_FALSE;
    };
    let Some(value) = guard.as_mut() else {
        return JNI_FALSE;
    };
    if epoch_ms < 0 || elapsed_ms < 0 {
        return JNI_FALSE;
    }
    if value.resume(epoch_ms, elapsed_ms as u64).is_ok() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeTick(
    mut env: JNIEnv,
    _this: JObject<'_>,
    elapsed_ms: jlong,
) -> jlongArray {
    let Ok(mut guard) = engine().lock() else {
        return std::ptr::null_mut();
    };
    let Some(value) = guard.as_mut() else {
        return std::ptr::null_mut();
    };
    if elapsed_ms < 0 {
        return std::ptr::null_mut();
    }
    match value.tick(elapsed_ms as u64) {
        Ok(_) => write_array(&mut env, &snapshot_values(value)),
        Err(_) => std::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeStop(
    _env: JNIEnv,
    _this: JObject<'_>,
    epoch_ms: jlong,
    elapsed_ms: jlong,
) -> jboolean {
    let Ok(mut guard) = engine().lock() else {
        return JNI_FALSE;
    };
    let Some(value) = guard.as_mut() else {
        return JNI_FALSE;
    };
    if epoch_ms < 0 || elapsed_ms < 0 {
        return JNI_FALSE;
    }
    if value.stop(epoch_ms, elapsed_ms as u64).is_ok() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeChangeMode(
    _env: JNIEnv,
    _this: JObject<'_>,
    mode: jint,
    epoch_ms: jlong,
    elapsed_ms: jlong,
) -> jboolean {
    let Ok(mut guard) = engine().lock() else {
        return JNI_FALSE;
    };
    let Some(value) = guard.as_mut() else {
        return JNI_FALSE;
    };
    if epoch_ms < 0 || elapsed_ms < 0 {
        return JNI_FALSE;
    }
    if value
        .change_transport_mode(mode_from_int(mode), epoch_ms, elapsed_ms as u64)
        .is_ok()
    {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeIngest(
    mut env: JNIEnv,
    _this: JObject<'_>,
    latitude: jdouble,
    longitude: jdouble,
    epoch_ms: jlong,
    elapsed_ms: jlong,
    accuracy_m: jdouble,
    reported_speed_mps: jdouble,
) -> jlongArray {
    let Ok(mut guard) = engine().lock() else {
        return std::ptr::null_mut();
    };
    let Some(value) = guard.as_mut() else {
        return std::ptr::null_mut();
    };
    if epoch_ms < 0 || elapsed_ms < 0 {
        return std::ptr::null_mut();
    }

    let sample = LocationSample {
        latitude_deg: latitude,
        longitude_deg: longitude,
        timestamp_epoch_ms: epoch_ms,
        elapsed_realtime_ms: elapsed_ms as u64,
        horizontal_accuracy_m: (accuracy_m >= 0.0).then_some(accuracy_m),
        reported_speed_mps: (reported_speed_mps >= 0.0).then_some(reported_speed_mps),
    };
    match value.ingest_location(sample, elapsed_ms as u64) {
        Ok(update) => {
            let mut values = [0_i64; 13];
            values[0] = if matches!(
                update.decision,
                mtrack_gps_engine::SampleDecision::Accepted { .. }
            ) {
                1
            } else {
                0
            };
            values[1..].copy_from_slice(&snapshot_values(value));
            write_array(&mut env, &values)
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeSnapshot(
    mut env: JNIEnv,
    _this: JObject<'_>,
) -> jlongArray {
    let Ok(guard) = engine().lock() else {
        return std::ptr::null_mut();
    };
    let Some(value) = guard.as_ref() else {
        return std::ptr::null_mut();
    };
    write_array(&mut env, &snapshot_values(value))
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_morepp_mtrack_tracking_RustJourneyEngine_nativeReset(
    _env: JNIEnv,
    _this: JObject<'_>,
) {
    if let Ok(mut guard) = engine().lock() {
        *guard = None;
    }
}


#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn stable_hiking_mode_id_maps_to_hiking_without_shifting_other_modes() {
        assert_eq!(mode_from_int(6), TransportMode::Train);
        assert_eq!(mode_from_int(7), TransportMode::Other);
        assert_eq!(mode_from_int(8), TransportMode::Hiking);
        assert_eq!(mode_from_int(99), TransportMode::Other);
    }
}
