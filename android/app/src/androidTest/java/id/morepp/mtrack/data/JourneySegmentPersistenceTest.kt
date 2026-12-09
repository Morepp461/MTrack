package id.morepp.mtrack.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JourneySegmentPersistenceTest {
    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun recordsActiveManualPauseAutoPauseAndResumeSegments() {
        context.deleteDatabase("mtrack.db")
        val database = JourneyDatabase(context)
        try {
            val journeyId = database.createJourney(mode = 0)
            database.switchSegment(journeyId, "PAUSED_MANUAL", mode = 0)
            database.switchSegment(journeyId, "ACTIVE", mode = 0)
            database.switchSegment(journeyId, "PAUSED_AUTO", mode = 0)
            database.switchSegment(journeyId, "ACTIVE", mode = 0)

            assertEquals(
                listOf("ACTIVE", "PAUSED_MANUAL", "ACTIVE", "PAUSED_AUTO", "ACTIVE"),
                database.journeySegments(journeyId).map { it.segmentType }
            )
        } finally {
            database.close()
            context.deleteDatabase("mtrack.db")
        }
    }

    @Test
    fun customTransportLabelIsRetainedAcrossPauseAndResumeSegments() {
        context.deleteDatabase("mtrack.db")
        val database = JourneyDatabase(context)
        try {
            val journeyId = database.createJourney(mode = 7, customModeName = "Scooter")
            database.switchSegment(
                journeyId,
                "PAUSED_MANUAL",
                mode = 7,
                customModeName = "Scooter"
            )
            database.switchSegment(
                journeyId,
                "ACTIVE",
                mode = 7,
                customModeName = "Scooter"
            )

            assertEquals(
                listOf("Scooter", "Scooter", "Scooter"),
                database.journeySegments(journeyId).map { it.customModeName }
            )
            assertEquals(
                listOf("ACTIVE", "PAUSED_MANUAL", "ACTIVE"),
                database.journeySegments(journeyId).map { it.segmentType }
            )
        } finally {
            database.close()
            context.deleteDatabase("mtrack.db")
        }
    }

    @Test
    fun versionSixDatabaseMigrationPreservesExistingSegmentsAsActive() {
        context.deleteDatabase("mtrack.db")
        val legacy = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("mtrack.db").absolutePath, null)
        legacy.execSQL(
            """CREATE TABLE journey_segments (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                journey_id INTEGER NOT NULL,
                mode INTEGER NOT NULL,
                started_at INTEGER NOT NULL,
                ended_at INTEGER,
                custom_mode_name TEXT
            )""".trimIndent()
        )
        legacy.execSQL(
            "INSERT INTO journey_segments(journey_id,mode,started_at) VALUES(7,0,1000)"
        )
        legacy.version = 6
        legacy.close()

        val database = JourneyDatabase(context)
        try {
            val segment = database.journeySegments(7).single()
            assertEquals("ACTIVE", segment.segmentType)
            assertEquals(0, segment.mode)
            assertEquals(1_000L, segment.startedAt)
        } finally {
            database.close()
            context.deleteDatabase("mtrack.db")
        }
    }
}
