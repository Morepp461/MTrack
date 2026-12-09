package id.morepp.mtrack.tracking

/**
 * Formats elapsed journey time for spoken announcements.
 *
 * This intentionally differs from the compact HH:MM:SS formatter used by the UI:
 * speech engines must receive explicit duration units so they do not interpret
 * the value as a time of day.
 */
internal object ElapsedDurationSpeechFormatter {
    fun format(elapsedMs: Long, english: Boolean = false): String {
        val totalSeconds = elapsedMs.coerceAtLeast(0L) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L

        return if (english) {
            "$hours ${if (hours == 1L) "hour" else "hours"}, " +
                "$minutes ${if (minutes == 1L) "minute" else "minutes"}, " +
                "$seconds ${if (seconds == 1L) "second" else "seconds"}"
        } else {
            "$hours jam, $minutes menit, $seconds detik"
        }
    }
}
