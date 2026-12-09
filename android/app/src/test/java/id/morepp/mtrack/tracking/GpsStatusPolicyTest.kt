package id.morepp.mtrack.tracking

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
}
