package id.morepp.mtrack.tracking

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import id.morepp.mtrack.widget.MTrackWidgetProvider
import id.morepp.mtrack.widget.MTrackSmallWidgetProvider

data class TrackingUiState(
    val journeyId: Long = -1, val status: Int = 0, val distanceM: Double = 0.0,
    val totalMs: Long = 0, val movingMs: Long = 0, val stoppedMs: Long = 0,
    val pausedMs: Long = 0, val currentSpeedMps: Double? = null,
    val averageSpeedMovingMps: Double? = null, val averageSpeedTotalMps: Double? = null,
    val maxSpeedMps: Double? = null,
    val mode: Int = RustJourneyEngine.MODE_WALKING,
    val gpsStatus: Int = 0
) {
    // Backward-compatible alias for widgets and notifications that show moving average.
    val averageSpeedMps: Double? get() = averageSpeedMovingMps
}

object TrackingState {
    private const val PREFS = "mtrack_tracking"

    fun read(context: Context): TrackingUiState {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return TrackingUiState(
            journeyId = p.getLong("journey_id", -1), status = p.getInt("status", 0),
            distanceM = p.getLong("distance_mm", 0) / 1_000.0,
            totalMs = p.getLong("total_ms", 0), movingMs = p.getLong("moving_ms", 0),
            stoppedMs = p.getLong("stopped_ms", 0), pausedMs = p.getLong("paused_ms", 0),
            currentSpeedMps = p.getLong("current_speed_mmps", -1).takeIf { it >= 0 }?.div(1_000.0),
            averageSpeedMovingMps = p.getLong(
                "average_speed_moving_mmps", p.getLong("average_speed_mmps", -1)
            ).takeIf { it >= 0 }?.div(1_000.0),
            averageSpeedTotalMps = p.getLong("average_speed_total_mmps", -1)
                .takeIf { it >= 0 }?.div(1_000.0),
            maxSpeedMps = p.getLong("max_speed_mmps", -1).takeIf { it >= 0 }?.div(1_000.0),
            mode = p.getInt("mode", RustJourneyEngine.MODE_WALKING),
            gpsStatus = p.getInt("gps_status", 0)
        )
    }

    fun write(context: Context, journeyId: Long, mode: Int, values: LongArray) {
        if (values.size < 12) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("journey_id", journeyId).putInt("mode", mode)
            .putInt("status", values[0].toInt()).putLong("distance_mm", values[1])
            .putLong("total_ms", values[2]).putLong("moving_ms", values[3])
            .putLong("stopped_ms", values[4]).putLong("paused_ms", values[5])
            .putLong("current_speed_mmps", values[6])
            .putLong("average_speed_mmps", values[7]) // retained for existing widget/notification readers
            .putLong("average_speed_moving_mmps", values[7])
            .putLong("average_speed_total_mmps", values[8])
            .putLong("max_speed_mmps", values[9])
            .putLong("heartbeat_elapsed_ms", SystemClock.elapsedRealtime())
            .putInt("boot_count", currentBootCount(context))
            .apply()
        MTrackWidgetProvider.updateAll(context)
        MTrackSmallWidgetProvider.updateAll(context)
    }

    fun setGpsStatus(context: Context, status: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("gps_status", status.coerceIn(0, 3)).apply()
    }

    fun markInterrupted(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("status", 2)
            .putLong("heartbeat_elapsed_ms", 0L)
            .apply()
    }

    fun isInterrupted(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong("journey_id", -1) <= 0 || prefs.getInt("status", 0) !in 1..3) return false
        if (!sameBoot(context)) return true
        val heartbeat = prefs.getLong("heartbeat_elapsed_ms", -1)
        val now = SystemClock.elapsedRealtime()
        return heartbeat <= 0 || now < heartbeat || now - heartbeat > INTERRUPTED_AFTER_MS
    }

    fun sameBoot(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedBoot = prefs.getInt("boot_count", -1)
        val currentBoot = currentBootCount(context)
        if (storedBoot >= 0 && currentBoot >= 0) return storedBoot == currentBoot
        val heartbeat = prefs.getLong("heartbeat_elapsed_ms", -1)
        return heartbeat >= 0 && SystemClock.elapsedRealtime() >= heartbeat
    }

    fun clearActive(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("journey_id", -1).putInt("status", 0)
            .putLong("distance_mm", 0).putLong("total_ms", 0)
            .putLong("moving_ms", 0).putLong("stopped_ms", 0).putLong("paused_ms", 0)
            .putLong("current_speed_mmps", -1).putLong("average_speed_mmps", -1)
            .putLong("average_speed_moving_mmps", -1).putLong("average_speed_total_mmps", -1)
            .putLong("max_speed_mmps", -1).putInt("gps_status", 0).remove("heartbeat_elapsed_ms")
            .remove("boot_count").apply()
        MTrackWidgetProvider.updateAll(context)
        MTrackSmallWidgetProvider.updateAll(context)
    }

    private fun currentBootCount(context: Context): Int =
        runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT) }
            .getOrDefault(-1)

    private const val INTERRUPTED_AFTER_MS = 90_000L
}
