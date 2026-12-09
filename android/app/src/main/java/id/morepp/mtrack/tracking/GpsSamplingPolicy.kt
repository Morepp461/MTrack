package id.morepp.mtrack.tracking

/**
 * Adaptive LocationManager cadence. A zero-distance filter is intentionally retained
 * because duplicate stationary fixes are evidence used by the auto-pause engine.
 */
internal object GpsSamplingPolicy {
    private const val HIGH_ACCURACY = "high_accuracy"

    fun intervalMs(profile: String, status: Int, speedMps: Double?): Long {
        val highAccuracy = profile == HIGH_ACCURACY
        val speed = speedMps?.takeIf { it.isFinite() && it >= 0.0 }

        // Auto-paused journeys keep a tighter cadence so three movement confirmations
        // can resume promptly without requiring a high-frequency cadence all the time.
        if (status == 3) return if (highAccuracy) 1_500L else 3_000L

        return when {
            speed == null -> if (highAccuracy) 2_000L else 5_000L
            speed >= 2.5 -> if (highAccuracy) 1_000L else 2_000L
            speed >= 1.0 -> if (highAccuracy) 1_500L else 4_000L
            else -> if (highAccuracy) 3_000L else 7_000L
        }
    }
}
