package id.morepp.mtrack.tracking

import kotlin.math.abs

data class MountainAltitudeSample(
    val timestampMs: Long,
    val altitudeMeters: Double?,
    val verticalAccuracyMeters: Float?
)

data class MountainSegmentRange(val startedAtMs: Long, val endedAtMs: Long?)

data class MountainElevationSummary(
    val filteredAltitudeMeters: Double?,
    val minimumAltitudeMeters: Double?,
    val maximumAltitudeMeters: Double?,
    val gainMeters: Double,
    val lossMeters: Double,
    val verticalSpeedMetersPerHour: Double?,
    val validSampleCount: Int = 0
)

object MountainMetrics {
    const val MAX_VERTICAL_ACCURACY_METERS = 20f
    const val NEW_SAMPLE_WEIGHT = 0.35
    const val ELEVATION_DEADBAND_METERS = 2.5
    const val ALGORITHM_VERSION = 1
    const val TEMPERATURE_MAX_AGE_MS = 30 * 60_000L
    const val TEMPERATURE_FUTURE_TOLERANCE_MS = 5 * 60_000L

    fun isTemperatureFresh(
        measuredAtMs: Long,
        nowMs: Long,
        maxAgeMs: Long = TEMPERATURE_MAX_AGE_MS,
        futureToleranceMs: Long = TEMPERATURE_FUTURE_TOLERANCE_MS
    ): Boolean {
        if (measuredAtMs <= 0L || nowMs <= 0L || maxAgeMs < 0L || futureToleranceMs < 0L) return false
        val ageMs = nowMs - measuredAtMs
        return ageMs in -futureToleranceMs..maxAgeMs
    }

    fun samplesWithinHikingSegments(
        samples: List<MountainAltitudeSample>,
        hikingSegments: List<MountainSegmentRange>
    ): List<MountainAltitudeSample> = samples.filter { sample ->
        hikingSegments.any { segment ->
            sample.timestampMs >= segment.startedAtMs &&
                (segment.endedAtMs == null || sample.timestampMs <= segment.endedAtMs)
        }
    }

    /**
     * Keeps raw GPS samples untouched and derives a separate filtered elevation series.
     * The parameters mirror the original Smart GPS Tracker MountainMetrics implementation.
     */
    fun summarize(
        samples: List<MountainAltitudeSample>,
        maxVerticalAccuracyMeters: Float = MAX_VERTICAL_ACCURACY_METERS,
        deadbandMeters: Double = ELEVATION_DEADBAND_METERS
    ): MountainElevationSummary {
        val usable = samples.asSequence()
            .filter { it.timestampMs >= 0L }
            .filter { it.altitudeMeters?.isFinite() == true }
            .filter {
                val accuracy = it.verticalAccuracyMeters
                accuracy == null || (accuracy.isFinite() && accuracy >= 0f && accuracy <= maxVerticalAccuracyMeters)
            }
            .sortedBy { it.timestampMs }
            .distinctBy { it.timestampMs }
            .toList()

        if (usable.isEmpty()) return MountainElevationSummary(null, null, null, 0.0, 0.0, null)

        var filtered = usable.first().altitudeMeters!!
        var anchor = filtered
        var anchorTimestampMs = usable.first().timestampMs
        var gain = 0.0
        var loss = 0.0
        var latestMeaningfulDelta: Double? = null
        var latestMeaningfulSeconds = 0.0
        val filteredValues = mutableListOf(filtered)

        usable.drop(1).forEachIndexed { index, sample ->
            val previousSample = usable[index]
            val rawAltitude = sample.altitudeMeters!!
            filtered += (rawAltitude - filtered) * NEW_SAMPLE_WEIGHT
            val deltaFromAnchor = filtered - anchor

            if (abs(deltaFromAnchor) >= deadbandMeters) {
                if (deltaFromAnchor > 0.0) gain += deltaFromAnchor else loss += -deltaFromAnchor
                latestMeaningfulDelta = deltaFromAnchor
                latestMeaningfulSeconds = ((sample.timestampMs - anchorTimestampMs) / 1_000.0)
                    .coerceAtLeast(0.0)
                anchor = filtered
                anchorTimestampMs = sample.timestampMs
            }
            filteredValues += filtered
        }

        val verticalSpeed = latestMeaningfulDelta
            ?.takeIf { latestMeaningfulSeconds > 0.0 }
            ?.let { it / latestMeaningfulSeconds * 3_600.0 }
            ?.takeIf { it.isFinite() }

        return MountainElevationSummary(
            filteredAltitudeMeters = filtered,
            minimumAltitudeMeters = filteredValues.minOrNull(),
            maximumAltitudeMeters = filteredValues.maxOrNull(),
            gainMeters = gain,
            lossMeters = loss,
            verticalSpeedMetersPerHour = verticalSpeed,
            validSampleCount = usable.size
        )
    }
}
