package id.morepp.mtrack.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class ElapsedDurationSpeechFormatterTest {
    @Test
    fun indonesianSpeechUsesExplicitHoursMinutesAndSeconds() {
        assertEquals("0 jam, 0 menit, 0 detik", ElapsedDurationSpeechFormatter.format(0L))
        assertEquals("0 jam, 0 menit, 1 detik", ElapsedDurationSpeechFormatter.format(1_000L))
        assertEquals("0 jam, 1 menit, 30 detik", ElapsedDurationSpeechFormatter.format(90_000L))
        assertEquals("0 jam, 59 menit, 59 detik", ElapsedDurationSpeechFormatter.format(3_599_000L))
        assertEquals("1 jam, 0 menit, 0 detik", ElapsedDurationSpeechFormatter.format(3_600_000L))
        assertEquals("25 jam, 1 menit, 1 detik", ElapsedDurationSpeechFormatter.format(90_061_000L))
    }

    @Test
    fun englishSpeechUsesSingularAndPluralUnits() {
        assertEquals(
            "0 hours, 1 minute, 1 second",
            ElapsedDurationSpeechFormatter.format(61_000L, english = true)
        )
        assertEquals(
            "1 hour, 0 minutes, 0 seconds",
            ElapsedDurationSpeechFormatter.format(3_600_000L, english = true)
        )
    }

    @Test
    fun negativeElapsedTimeIsClampedToZero() {
        assertEquals("0 jam, 0 menit, 0 detik", ElapsedDurationSpeechFormatter.format(-1L))
    }
}
