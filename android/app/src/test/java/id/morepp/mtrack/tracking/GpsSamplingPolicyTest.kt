package id.morepp.mtrack.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class GpsSamplingPolicyTest {
    @Test
    fun balancedProfileAdaptsToMovementSpeed() {
        assertEquals(5_000L, GpsSamplingPolicy.intervalMs("balanced", 1, null))
        assertEquals(7_000L, GpsSamplingPolicy.intervalMs("balanced", 1, 0.3))
        assertEquals(4_000L, GpsSamplingPolicy.intervalMs("balanced", 1, 1.4))
        assertEquals(2_000L, GpsSamplingPolicy.intervalMs("balanced", 1, 3.2))
    }

    @Test
    fun highAccuracyProfileUsesShorterCadence() {
        assertEquals(2_000L, GpsSamplingPolicy.intervalMs("high_accuracy", 1, null))
        assertEquals(3_000L, GpsSamplingPolicy.intervalMs("high_accuracy", 1, 0.2))
        assertEquals(1_500L, GpsSamplingPolicy.intervalMs("high_accuracy", 1, 1.4))
        assertEquals(1_000L, GpsSamplingPolicy.intervalMs("high_accuracy", 1, 3.2))
    }

    @Test
    fun autoPausedJourneyKeepsMovementDetectionResponsive() {
        assertEquals(3_000L, GpsSamplingPolicy.intervalMs("balanced", 3, null))
        assertEquals(1_500L, GpsSamplingPolicy.intervalMs("high_accuracy", 3, null))
    }

    @Test
    fun invalidSpeedUsesConservativeStationaryCadence() {
        assertEquals(7_000L, GpsSamplingPolicy.intervalMs("balanced", 1, Double.NaN))
        assertEquals(3_000L, GpsSamplingPolicy.intervalMs("high_accuracy", 1, Double.POSITIVE_INFINITY))
    }
}
