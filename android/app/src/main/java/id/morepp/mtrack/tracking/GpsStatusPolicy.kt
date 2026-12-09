package id.morepp.mtrack.tracking

internal const val LEGACY_GPS_GOOD_ACCURACY_METERS = 25f
internal const val LEGACY_GPS_WEAK_AFTER_MS = 25_000L

internal fun isGpsFixStale(ageMs: Long): Boolean = ageMs > LEGACY_GPS_WEAK_AFTER_MS

internal fun isGpsAccuracyGood(accuracyMeters: Float): Boolean =
    accuracyMeters <= LEGACY_GPS_GOOD_ACCURACY_METERS
