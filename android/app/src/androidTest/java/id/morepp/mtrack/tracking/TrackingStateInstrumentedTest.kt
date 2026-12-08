package id.morepp.mtrack.tracking

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrackingStateInstrumentedTest {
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
