package id.morepp.mtrack.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsStatusPolicyTest {
    @Test
    fun originalAccuracyThresholdIsInclusiveAtTwentyFiveMeters() {
        assertTrue(isGpsAccuracyGood(25f))
        assertFalse(isGpsAccuracyGood(25.01f))
    }

    @Test
    fun originalWeakStatusThresholdIsStrictlyAfterTwentyFiveSeconds() {
        assertFalse(isGpsFixStale(25_000L))
        assertTrue(isGpsFixStale(25_001L))
    }

    @Test
    fun noFixRemainsAcquiringUntilFirstLocationArrives() {
        assertEquals(
            GPS_STATUS_ACQUIRING,
            gpsStatusForTick(
                gpsEnabled = true,
                lastFixElapsedMs = 0L,
                nowElapsedMs = 120_000L,
                previousStatus = GPS_STATUS_ACQUIRING
            )
        )
    }

    @Test
    fun disabledProviderIsUnavailableAndFreshFixKeepsPreviousStatus() {
        assertEquals(
            GPS_STATUS_UNAVAILABLE,
            gpsStatusForTick(false, 10_000L, 10_000L, GPS_STATUS_GOOD)
        )
        assertEquals(
            GPS_STATUS_GOOD,
            gpsStatusForTick(true, 10_000L, 35_000L, GPS_STATUS_GOOD)
        )
        assertEquals(
            GPS_STATUS_WEAK,
            gpsStatusForTick(true, 10_000L, 35_001L, GPS_STATUS_GOOD)
        )
    }
}
