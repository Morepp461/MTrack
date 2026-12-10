package id.morepp.mtrack.tracking

private val supportedNotificationIntervals = setOf(1, 5, 10, 30, 60)

internal fun normalizeNotificationIntervalMinutes(value: Int): Int =
    value.takeIf { it in supportedNotificationIntervals } ?: 1

internal fun notificationIntervalBucket(totalDurationMs: Long, intervalMinutes: Int): Long {
    if (totalDurationMs <= 0L) return 0L
    val intervalMs = normalizeNotificationIntervalMinutes(intervalMinutes) * 60_000L
    return totalDurationMs / intervalMs
}
