package id.morepp.mtrack.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MountainMetricsTest {
    @Test
    fun rejectsPoorVerticalAccuracyAndPreservesRawAltitudeInput() {
        val samples = listOf(
            MountainAltitudeSample(1_000, 100.0, 3f),
            MountainAltitudeSample(2_000, 160.0, 20.1f),
            MountainAltitudeSample(3_000, 105.0, 3f)
        )
        val result = MountainMetrics.summarize(samples)
        assertEquals(100.0 + (105.0 - 100.0) * 0.35, result.filteredAltitudeMeters!!, 0.001)
        assertEquals(0.0, result.gainMeters, 0.001)
        assertEquals(0.0, result.lossMeters, 0.001)
        assertEquals(160.0, samples[1].altitudeMeters!!, 0.001)
    }

    @Test
    fun acceptsAccuracyAtTwentyMetersBoundary() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(1_000, 100.0, 20f),
            MountainAltitudeSample(2_000, 110.0, 20f)
        ))
        assertEquals(103.5, result.filteredAltitudeMeters!!, 0.001)
    }

    @Test
    fun unavailableWhenNoUsableAltitudeExists() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(1_000, null, null),
            MountainAltitudeSample(2_000, Double.NaN, 2f),
            MountainAltitudeSample(3_000, 100.0, 20.1f),
            MountainAltitudeSample(-1, 110.0, 1f)
        ))
        assertNull(result.filteredAltitudeMeters)
        assertNull(result.minimumAltitudeMeters)
        assertNull(result.maximumAltitudeMeters)
        assertNull(result.verticalSpeedMetersPerHour)
        assertEquals(0.0, result.gainMeters, 0.0)
        assertEquals(0, result.validSampleCount)
    }

    @Test
    fun sortsSamplesByTimestampAndIgnoresDuplicateTimestamps() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(3_000, 110.0, 2f),
            MountainAltitudeSample(1_000, 100.0, 2f),
            MountainAltitudeSample(1_000, 900.0, 2f),
            MountainAltitudeSample(2_000, 105.0, 2f)
        ))
        assertEquals(104.6375, result.filteredAltitudeMeters!!, 0.001)
    }

    @Test
    fun deadbandPreventsStationaryNoiseFromAccumulatingElevation() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(1_000, 100.0, 2f),
            MountainAltitudeSample(2_000, 101.0, 2f),
            MountainAltitudeSample(3_000, 99.0, 2f),
            MountainAltitudeSample(4_000, 101.0, 2f),
            MountainAltitudeSample(5_000, 100.0, 2f)
        ))
        assertEquals(0.0, result.gainMeters, 0.001)
        assertEquals(0.0, result.lossMeters, 0.001)
    }

    @Test
    fun accumulatesAscentAndDescentOnlyAfterFilteredDeadbandCrossing() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(1_000, 100.0, 2f),
            MountainAltitudeSample(2_000, 120.0, 2f),
            MountainAltitudeSample(3_000, 80.0, 2f)
        ))
        assertEquals(7.0, result.gainMeters, 0.001)
        assertEquals(9.45, result.lossMeters, 0.001)
        assertEquals(3, result.validSampleCount)
    }

    @Test
    fun verticalSpeedUsesTheFullIntervalSinceTheLastElevationAnchor() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(1_000, 100.0, 2f),
            MountainAltitudeSample(2_000, 101.0, 2f),
            MountainAltitudeSample(3_000, 103.0, 2f),
            MountainAltitudeSample(4_000, 108.0, 2f)
        ))
        // The filtered elevation crosses the 2.5 m deadband at t=4s.
        // Its reference point is t=1s, not the immediately preceding sample.
        assertEquals(3.632375 / 3.0 * 3_600.0, result.verticalSpeedMetersPerHour!!, 0.01)
    }

    @Test
    fun verticalSpeedIsUnavailableUntilAValidMeaningfulChangeExists() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(1_000, 100.0, 2f),
            MountainAltitudeSample(2_000, 101.0, 2f)
        ))
        assertNull(result.verticalSpeedMetersPerHour)
    }

    @Test
    fun calculatesVerticalSpeedFromLatestMeaningfulFilteredChange() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(1_000, 100.0, 2f),
            MountainAltitudeSample(2_000, 120.0, 2f)
        ))
        assertEquals(7.0 * 3_600.0, result.verticalSpeedMetersPerHour!!, 0.01)
    }

    @Test
    fun rejectsInvalidVerticalAccuracyValues() {
        val result = MountainMetrics.summarize(listOf(
            MountainAltitudeSample(1_000, 100.0, Float.NaN),
            MountainAltitudeSample(2_000, 101.0, -1f)
        ))
        assertNull(result.filteredAltitudeMeters)
    }
    @Test
    fun onlySamplesInsideActiveHikingSegmentsContributeToMountainSummary() {
        val samples = listOf(
            MountainAltitudeSample(1_000, 100.0, 2f),
            MountainAltitudeSample(2_000, 120.0, 2f),
            MountainAltitudeSample(3_000, 150.0, 2f),
            MountainAltitudeSample(4_000, 130.0, 2f)
        )
        val hiking = MountainMetrics.samplesWithinHikingSegments(
            samples,
            listOf(
                MountainSegmentRange(2_000, 2_500),
                MountainSegmentRange(4_000, null)
            )
        )
        assertEquals(listOf(2_000L, 4_000L), hiking.map { it.timestampMs })
    }

    @Test
    fun noHikingSegmentsProduceNoMountainSamples() {
        val samples = listOf(MountainAltitudeSample(1_000, 100.0, 2f))
        assertEquals(emptyList<MountainAltitudeSample>(), MountainMetrics.samplesWithinHikingSegments(samples, emptyList()))
    }

    @Test
    fun ambientTemperatureFreshnessHonorsAgeAndClockSkewLimits() {
        val now = 1_800_000_000_000L
        assertEquals(true, MountainMetrics.isTemperatureFresh(now - 30 * 60_000L, now))
        assertEquals(true, MountainMetrics.isTemperatureFresh(now + 5 * 60_000L, now))
        assertEquals(false, MountainMetrics.isTemperatureFresh(now - 30 * 60_000L - 1L, now))
        assertEquals(false, MountainMetrics.isTemperatureFresh(now + 5 * 60_000L + 1L, now))
        assertEquals(false, MountainMetrics.isTemperatureFresh(0L, now))
    }

}
