package id.morepp.mtrack.tracking

class RustJourneyEngine {
    external fun nativeStart(mode: Int, epochMs: Long, elapsedRealtimeMs: Long): Int
    external fun nativeRestore(
        mode: Int,
        startEpochMs: Long,
        elapsedRealtimeMs: Long,
        distanceMm: Long,
        totalMs: Long,
        movingMs: Long,
        stoppedMs: Long,
        pausedMs: Long,
        maxSpeedMmps: Long,
        lastLatitude: Double,
        lastLongitude: Double,
        lastEpochMs: Long,
        lastElapsedRealtimeMs: Long,
        accuracyM: Double
    ): Boolean
    external fun nativeConfigure(autoPauseEnabled: Boolean, autoResumeEnabled: Boolean, highAccuracyProfile: Boolean): Boolean
    external fun nativePause(epochMs: Long, elapsedRealtimeMs: Long): Boolean
    external fun nativeResume(epochMs: Long, elapsedRealtimeMs: Long): Boolean
    external fun nativeStop(epochMs: Long, elapsedRealtimeMs: Long): Boolean
    external fun nativeTick(elapsedRealtimeMs: Long): LongArray?
    external fun nativeChangeMode(mode: Int, epochMs: Long, elapsedRealtimeMs: Long): Boolean
    external fun nativeIngest(
        latitude: Double,
        longitude: Double,
        epochMs: Long,
        elapsedRealtimeMs: Long,
        accuracyM: Double,
        reportedSpeedMps: Double
    ): LongArray?
    external fun nativeSnapshot(): LongArray?
    external fun nativeReset()

    companion object {
        init {
            System.loadLibrary("mtrack_ffi")
        }

        const val MODE_WALKING = 0
        const val MODE_RUNNING = 1
        const val MODE_BICYCLE = 2
        const val MODE_MOTORCYCLE = 3
        const val MODE_CAR = 4
        const val MODE_BUS = 5
        const val MODE_TRAIN = 6
        const val MODE_OTHER = 7
        const val MODE_HIKING = 8
    }
}
