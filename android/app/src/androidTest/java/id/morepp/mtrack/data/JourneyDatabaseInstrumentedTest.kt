package id.morepp.mtrack.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JourneyDatabaseInstrumentedTest {
    private lateinit var context: Context
    private lateinit var database: JourneyDatabase

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("mtrack.db")
        database = JourneyDatabase.get(context)
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase("mtrack.db")
    }

    @Test
    fun freshDatabasePersistsJourneyAndMonotonicLocationMetadata() {
        val journeyId = database.createJourney(mode = 0)

        database.appendLocation(
            journeyId = journeyId,
            latitude = -7.95,
            longitude = 112.62,
            timestampMs = 1_800_000_000_000,
            accuracyM = 4.5f,
            altitudeM = 450.0,
            speedMps = 2.0f,
            bearingDeg = 90.0f,
            elapsedRealtimeMs = 42_000L,
            verticalAccuracyM = 6.0f
        )

        val journey = database.recentJourneys().single()
        val route = database.routePoints(journeyId)

        assertEquals(journeyId, journey.id)
        assertEquals(-7.95, journey.startLatitude!!, 0.000001)
        assertEquals(112.62, journey.endLongitude!!, 0.000001)
        assertEquals(1, route.size)
        assertEquals(-7.95, route.single().latitude, 0.000001)

        database.deleteJourney(journeyId)
        assertEquals(0, database.recentJourneys().size)
        assertEquals(0, database.routePoints(journeyId).size)
    }
}
