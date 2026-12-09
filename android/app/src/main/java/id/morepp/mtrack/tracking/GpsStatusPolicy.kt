package id.morepp.mtrack.tracking

internal const val LEGACY_GPS_GOOD_ACCURACY_METERS = 25f
internal const val LEGACY_GPS_WEAK_AFTER_MS = 25_000L

internal fun isGpsFixStale(ageMs: Long): Boolean = ageMs > LEGACY_GPS_WEAK_AFTER_MS

internal fun isGpsAccuracyGood(accuracyMeters: Float): Boolean =
    accuracyMeters <= LEGACY_GPS_GOOD_ACCURACY_METERS

internal const val GPS_STATUS_ACQUIRING = 0
internal const val GPS_STATUS_GOOD = 1
internal const val GPS_STATUS_WEAK = 2
internal const val GPS_STATUS_UNAVAILABLE = 3

internal fun gpsStatusForTick(
    gpsEnabled: Boolean,
    lastFixElapsedMs: Long,
    nowElapsedMs: Long,
    previousStatus: Int
): Int = when {
    !gpsEnabled -> GPS_STATUS_UNAVAILABLE
    lastFixElapsedMs <= 0L -> GPS_STATUS_ACQUIRING
    isGpsFixStale(nowElapsedMs - lastFixElapsedMs) -> GPS_STATUS_WEAK
    else -> previousStatus
}
