package id.morepp.mtrack.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationIntervalTest {
    @Test
    fun supportsOriginalNotificationIntervals() {
        listOf(1, 5, 10, 30, 60).forEach { interval ->
            assertEquals(interval, normalizeNotificationIntervalMinutes(interval))
        }
    }

    @Test
    fun fallsBackToOneMinuteForUnsupportedValues() {
        listOf(-1, 0, 2, 15, 120).forEach { interval ->
            assertEquals(1, normalizeNotificationIntervalMinutes(interval))
        }
    }

    @Test
    fun notificationBucketUsesJourneyDurationAndSelectedInterval() {
        assertEquals(0L, notificationIntervalBucket(59_999L, 1))
        assertEquals(1L, notificationIntervalBucket(60_000L, 1))
        assertEquals(0L, notificationIntervalBucket(299_999L, 5))
        assertEquals(1L, notificationIntervalBucket(300_000L, 5))
        assertEquals(2L, notificationIntervalBucket(600_000L, 5))
    }

    @Test
    fun nonPositiveJourneyDurationHasNoNotificationBucket() {
        assertEquals(0L, notificationIntervalBucket(0L, 1))
        assertEquals(0L, notificationIntervalBucket(-1L, 5))
    }
}
