package id.morepp.mtrack.tracking

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrackingStateInstrumentedTest {
    @Test
    fun liveStatePersistsMovingAndTotalAverageSpeedSeparately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TrackingState.write(
            context,
            journeyId = 43L,
            mode = 0,
            values = longArrayOf(1, 1_000, 10_000, 8_000, 2_000, 0, 3_000, 2_500, 2_000, 4_000, 2, 0)
        )

        val state = TrackingState.read(context)
        assertEquals(2.5, state.averageSpeedMovingMps!!, 0.001)
        assertEquals(2.0, state.averageSpeedTotalMps!!, 0.001)
        assertEquals(state.averageSpeedMovingMps, state.averageSpeedMps)
        TrackingState.clearActive(context)
    }

    @Test
    fun staleServiceHeartbeatTriggersInterruptedJourneyRecovery() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TrackingState.write(
            context,
            journeyId = 44L,
            mode = 0,
            values = longArrayOf(1, 0, 10_000, 10_000, 0, 0, -1, -1, -1, -1, 0, 0)
        )
        context.getSharedPreferences("mtrack_tracking", Context.MODE_PRIVATE).edit()
            .putLong("heartbeat_elapsed_ms", android.os.SystemClock.elapsedRealtime() - 91_000L)
            .apply()

        assertTrue(TrackingState.isInterrupted(context))
        TrackingState.clearActive(context)
    }

    @Test
    fun explicitInterruptionMarkerTriggersRecoveryImmediately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TrackingState.write(
            context,
            journeyId = 42L,
            mode = 0,
            values = longArrayOf(1, 0, 0, 0, 0, 0, -1, -1, -1, -1, 0, 0)
        )
        TrackingState.markInterrupted(context)
        assertTrue(TrackingState.isInterrupted(context))
        TrackingState.clearActive(context)
    }
}
