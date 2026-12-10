package id.morepp.mtrack.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.content.ContentValues
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        database = JourneyDatabase(context)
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
        assertEquals(0, database.journeySegments(journeyId).size)
    }
    @Test
    fun optionalJourneyTitleAndCustomModeArePersisted() {
        val titledId = database.createJourney(mode = 7, name = "Evening Walk", customModeName = "Scooter")
        val blankId = database.createJourney(mode = 1, name = "   ")

        assertEquals("Evening Walk", database.journeyById(titledId)!!.name)
        assertEquals("Scooter", database.journeyById(titledId)!!.customModeName)
        assertEquals("Journey", database.journeyById(blankId)!!.name)
    }

    @Test
    fun historyOrdersJourneysByInsertionWhenWallClockMovesBackward() {
        val firstId = database.createJourney(mode = 0)
        val secondId = database.createJourney(mode = 1)
        database.writableDatabase.execSQL(
            "UPDATE journeys SET started_at = CASE id WHEN ? THEN 3000 WHEN ? THEN 1000 END WHERE id IN (?, ?)",
            arrayOf(firstId, secondId, firstId, secondId)
        )

        val rows = database.recentJourneys()
        assertEquals(secondId, rows.first().id)
        assertEquals(firstId, rows.last().id)
    }

    @Test
    fun multiModeJourneyPersistsEveryTransportSegmentInOrder() {
        val id = database.createJourney(mode = 0)
        database.changeMode(id, 3)
        database.changeMode(id, 4)

        val segments = database.journeySegments(id)
        assertEquals(3, segments.size)
        assertEquals(listOf(0, 3, 4), segments.map { it.mode })
        assertNotNull(segments[0].endedAt)
        assertNotNull(segments[1].endedAt)
        assertEquals(null, segments[2].endedAt)
    }

    @Test
    fun journeySegmentOrderingUsesInsertionOrderWhenWallClockMovesBackward() {
        val id = database.createJourney(mode = 0)
        database.changeMode(id, 3)
        database.changeMode(id, 4)
        database.writableDatabase.execSQL(
            "UPDATE journey_segments SET started_at = CASE mode WHEN 0 THEN 3000 WHEN 3 THEN 2000 ELSE 1000 END WHERE journey_id = ?",
            arrayOf(id)
        )

        val segments = database.journeySegments(id)
        assertEquals(listOf(0, 3, 4), segments.map { it.mode })
    }

    @Test
    fun importedJourneyStoresRouteAndCalculatedDistanceAtomically() {
        val id = database.importJourney(
            "Imported GPX",
            listOf(
                ImportedRoutePoint(-7.95, 112.62, 1_800_000_000_000, 0, 450.0),
                ImportedRoutePoint(-7.951, 112.621, 1_800_000_010_000, 10_000, 452.0)
            )
        )
        val journey = database.journeyById(id)
        val samples = database.exportSamples(id)
        assertNotNull(journey)
        assertEquals("Imported GPX", journey!!.name)
        assertEquals(4, journey.status)
        assertEquals(2, samples.size)
        assertEquals("imported", samples.first().validationStatus)
        assertTrue(journey!!.isImported)
        assertTrue(journey.distanceM > 0.0)
        assertEquals(10_000L, journey.totalMs)
    }

    @Test
    fun rejectedGpsSamplesRemainAuditableButDoNotDrawTheRoute() {
        val id = database.createJourney(mode = 0)
        database.appendLocation(id, -7.95, 112.62, 1_800_000_000_000, 5f, null, null, null)
        database.appendLocation(
            id, -7.90, 112.70, 1_800_000_005_000, 8f, null, null, null,
            validationStatus = "rejected", rejectionReason = "gps_filter_rejected"
        )
        assertEquals(1, database.routePoints(id).size)
        val samples = database.exportSamples(id)
        assertEquals(2, samples.size)
        assertEquals("rejected", samples.last().validationStatus)
        assertEquals("gps_filter_rejected", samples.last().rejectionReason)
        assertEquals(-7.95, database.journeyById(id)!!.endLatitude!!, 0.000001)
    }

    @Test
    fun gpsSampleAndDerivedJourneySnapshotPersistInOneTransaction() {
        val id = database.createJourney(mode = 0)
        val snapshot = longArrayOf(
            1, 12_500, 5_000, 4_000, 1_000, 0, 3_000, 2_500, 2_000, 4_000, 1, 0
        )

        database.appendLocation(
            journeyId = id,
            latitude = -7.95,
            longitude = 112.62,
            timestampMs = 1_800_000_000_000,
            accuracyM = 5f,
            altitudeM = 450.0,
            speedMps = 3f,
            bearingDeg = 90f,
            elapsedRealtimeMs = 42_000L,
            verticalAccuracyM = 4f,
            snapshotValues = snapshot
        )

        val journey = database.journeyById(id)!!
        assertEquals(12.5, journey.distanceM, 0.001)
        assertEquals(5_000L, journey.totalMs)
        assertEquals(2.5, journey.averageSpeedMovingMps!!, 0.001)
        assertEquals(2.0, journey.averageSpeedTotalMps!!, 0.001)
        assertEquals(1, database.routePoints(id).size)
    }

    @Test
    fun routeOrderingUsesMonotonicTimeWhenWallClockMovesBackward() {
        val id = database.createJourney(mode = 0)
        database.appendLocation(
            id, -7.950, 112.620, 2_000L, 5f, null, null, null,
            elapsedRealtimeMs = 1_000L
        )
        database.appendLocation(
            id, -7.951, 112.621, 1_000L, 5f, null, null, null,
            elapsedRealtimeMs = 2_000L
        )

        val route = database.routePoints(id)
        assertEquals(2, route.size)
        assertEquals(-7.950, route.first().latitude, 0.000001)
        assertEquals(-7.951, route.last().latitude, 0.000001)
    }

    @Test
    fun routeAndExportOrderingSurviveElapsedRealtimeResetAfterReboot() {
        val id = database.createJourney(mode = 0)
        database.appendLocation(
            id, -7.950, 112.620, 1_800_000_000_000, 5f, 100.0, null, null,
            elapsedRealtimeMs = 900_000L, verticalAccuracyM = 4f
        )
        // elapsedRealtime resets after a device reboot; row insertion order remains global.
        database.appendLocation(
            id, -7.951, 112.621, 1_800_000_010_000, 5f, 108.0, null, null,
            elapsedRealtimeMs = 2_000L, verticalAccuracyM = 4f
        )
        database.appendLocation(
            id, -7.952, 112.622, 1_800_000_015_000, 5f, 112.0, null, null,
            elapsedRealtimeMs = 7_000L, verticalAccuracyM = 4f
        )

        val route = database.routePoints(id)
        val samples = database.exportSamples(id)
        val latest = database.latestSample(id)

        assertEquals(3, route.size)
        assertEquals(-7.950, route[0].latitude, 0.000001)
        assertEquals(-7.951, route[1].latitude, 0.000001)
        assertEquals(-7.952, route[2].latitude, 0.000001)
        assertEquals(-7.950, samples.first().latitude, 0.000001)
        assertEquals(-7.952, samples.last().latitude, 0.000001)
        assertEquals(-7.952, latest!!.latitude, 0.000001)
        // Elevation gain must compare each new point with the most recently inserted fix.
        assertEquals(6.0, database.journeyById(id)!!.elevationGainM!!, 0.001)
    }

    @Test
    fun routeDeltaReturnsEveryNewAcceptedPointAndAdvancesPastRejectedRows() {
        val id = database.createJourney(mode = 0)
        database.appendLocation(id, -7.950, 112.620, 1_800_000_000_000, 5f, null, null, null, elapsedRealtimeMs = 1_000)
        database.appendLocation(id, -7.951, 112.621, 1_800_000_001_000, 5f, null, null, null, elapsedRealtimeMs = 2_000)
        database.appendLocation(
            id, -7.952, 112.622, 1_800_000_002_000, 5f, null, null, null,
            elapsedRealtimeMs = 3_000, validationStatus = "rejected", rejectionReason = "test"
        )
        val initial = database.routeDelta(id, 0L)
        assertEquals(2, initial.points.size)
        assertTrue(initial.lastSampleId > initial.points.last().sampleId)

        database.appendLocation(
            id, -7.953, 112.623, 1_800_000_003_000, 5f, null, null, null,
            elapsedRealtimeMs = 4_000, routeBreakBefore = true
        )
        database.appendLocation(id, -7.954, 112.624, 1_800_000_004_000, 5f, null, null, null, elapsedRealtimeMs = 5_000)
        database.appendLocation(
            id, -7.955, 112.625, 1_800_000_005_000, 5f, null, null, null,
            elapsedRealtimeMs = 6_000, validationStatus = "rejected", rejectionReason = "test"
        )
        val delta = database.routeDelta(id, initial.lastSampleId)
        assertEquals(2, delta.points.size)
        assertTrue(delta.points.first().breakBefore)
        assertTrue(delta.lastSampleId > delta.points.last().sampleId)
    }

    @Test
    fun manualPauseRouteBreakDoesNotAddDistanceOrElevationAcrossTheGap() {
        val id = database.createJourney(mode = 0)
        database.appendLocation(
            id, -7.950, 112.620, 1_800_000_000_000, 5f, 100.0, null, null,
            elapsedRealtimeMs = 1_000, verticalAccuracyM = 4f
        )
        database.appendLocation(
            id, -7.960, 112.630, 1_800_000_600_000, 5f, null, null, null,
            elapsedRealtimeMs = 2_000, routeBreakBefore = true
        )
        database.appendLocation(
            id, -7.961, 112.631, 1_800_000_610_000, 5f, 182.0, null, null,
            elapsedRealtimeMs = 12_000, verticalAccuracyM = 4f
        )

        val route = database.routePoints(id)
        val samples = database.exportSamples(id)
        assertEquals(3, route.size)
        assertTrue(route[1].breakBefore)
        assertTrue(!route[2].breakBefore)
        assertTrue(samples[1].routeBreakBefore)
        assertEquals(null, database.journeyById(id)!!.elevationGainM)
    }

    @Test
    fun importedJourneyExcludesDistanceBetweenSeparateGpxTrackSegments() {
        val id = database.importJourney(
            "Separated GPX",
            listOf(
                ImportedRoutePoint(-7.950, 112.620, 1_800_000_000_000, 0, null),
                ImportedRoutePoint(-7.960, 112.630, 1_800_000_300_000, 1_000, null, breakBefore = true),
                ImportedRoutePoint(-7.961, 112.631, 1_800_000_310_000, 11_000, null)
            )
        )

        val route = database.routePoints(id)
        assertTrue(route[1].breakBefore)
        assertTrue(database.journeyById(id)!!.distanceM < 200.0)
    }

    @Test
    fun elevationGainUsesOnlyReliableAcceptedAltitudeSamplesAndDeadband() {
        val id = database.createJourney(mode = 0)
        database.appendLocation(
            id, -7.95, 112.62, 1_800_000_000_000, 5f, 100.0, null, null,
            elapsedRealtimeMs = 1_000, verticalAccuracyM = 4f
        )
        database.appendLocation(
            id, -7.951, 112.621, 1_800_000_005_000, 5f, 108.0, null, null,
            elapsedRealtimeMs = 6_000, verticalAccuracyM = 4f
        )
        assertEquals(5.0, database.journeyById(id)!!.elevationGainM!!, 0.001)
    }

    @Test
    fun calorieEstimateIsUnavailableWhenWallClockRollbackMakesSegmentDurationNegative() {
        val id = database.createJourney(mode = 0)
        database.changeMode(id, 3)
        database.writableDatabase.execSQL(
            "UPDATE journey_segments SET started_at=5000, ended_at=4000 WHERE journey_id=? AND mode=0",
            arrayOf(id)
        )
        database.writableDatabase.execSQL(
            "UPDATE journey_segments SET started_at=6000 WHERE journey_id=? AND mode=3",
            arrayOf(id)
        )

        assertEquals(null, database.estimateCaloriesForJourney(id, 0, 60_000L))
    }

    @Test
    fun finishPersistsModeWeightedCalorieEstimateFromMovingTime() {
        val id = database.createJourney(mode = 0)
        val start = System.currentTimeMillis() - 60_000L
        database.writableDatabase.execSQL(
            "UPDATE journey_segments SET started_at=? WHERE journey_id=?",
            arrayOf(start, id)
        )
        database.writableDatabase.execSQL(
            "UPDATE journeys SET started_at=? WHERE id=?",
            arrayOf(start, id)
        )
        database.finishJourney(
            id,
            longArrayOf(1, 0, 60_000, 60_000, 0, 0, -1, 0, 0, -1, 0, 0)
        )
        val estimate = database.journeyById(id)!!.caloriesEstimate
        assertNotNull(estimate)
        assertTrue(estimate!! > 4.0 && estimate < 4.6)
    }

    @Test
    fun deleteAllJourneysRemovesEveryJourneySampleAndSegmentAtomically() {
        val recordedId = database.createJourney(mode = 0)
        database.appendLocation(recordedId, -7.95, 112.62, 1_800_000_000_000, 5f, null, null, null)
        val importedId = database.importJourney(
            "Imported",
            listOf(
                ImportedRoutePoint(-7.95, 112.62, 1_800_000_000_000, 0, null),
                ImportedRoutePoint(-7.951, 112.621, 1_800_000_001_000, 1_000, null)
            )
        )

        database.deleteAllJourneys()

        assertEquals(0, database.recentJourneys().size)
        assertEquals(0, database.routePoints(recordedId).size)
        assertEquals(0, database.exportSamples(importedId).size)
        assertEquals(0, database.journeySegments(recordedId).size)
        assertEquals(0, database.journeySegments(importedId).size)
    }

    @Test
    fun routePreviewDownsamplingPreservesFirstAndLastCoordinates() {
        val points = (0..9).map { index ->
            ImportedRoutePoint(
                latitude = -7.95 + index * 0.001,
                longitude = 112.62 + index * 0.001,
                timestampMs = 1_800_000_000_000 + index * 1_000L,
                elapsedRealtimeMs = index * 1_000L,
                altitudeM = null,
                breakBefore = index == 5
            )
        }
        val id = database.importJourney("Long preview", points)
        val preview = database.routePoints(id, limit = 4)
        assertEquals(4, preview.size)
        assertEquals(points.first().latitude, preview.first().latitude, 0.000001)
        assertEquals(points.last().latitude, preview.last().latitude, 0.000001)
        assertTrue(preview.any { it.breakBefore })
    }

    @Test
    fun versionOneDatabaseMigratesWithoutLosingJourneyOrGpsSamples() {
        database.close()
        context.deleteDatabase("mtrack.db")
        val legacy = object : SQLiteOpenHelper(context, "mtrack.db", null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("""CREATE TABLE journeys (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, mode INTEGER NOT NULL,
                    started_at INTEGER NOT NULL, ended_at INTEGER, status INTEGER NOT NULL,
                    distance_m REAL NOT NULL DEFAULT 0, total_ms INTEGER NOT NULL DEFAULT 0,
                    moving_ms INTEGER NOT NULL DEFAULT 0, stopped_ms INTEGER NOT NULL DEFAULT 0,
                    paused_ms INTEGER NOT NULL DEFAULT 0, max_speed_mps REAL, note TEXT NOT NULL DEFAULT ''
                )""")
                db.execSQL("""CREATE TABLE location_samples (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, journey_id INTEGER NOT NULL,
                    latitude REAL NOT NULL, longitude REAL NOT NULL, timestamp_ms INTEGER NOT NULL,
                    accuracy_m REAL, altitude_m REAL, speed_mps REAL, bearing_deg REAL,
                    FOREIGN KEY(journey_id) REFERENCES journeys(id) ON DELETE CASCADE
                )""")
                db.execSQL("""CREATE TABLE journey_segments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, journey_id INTEGER NOT NULL,
                    mode INTEGER NOT NULL, started_at INTEGER NOT NULL, ended_at INTEGER,
                    FOREIGN KEY(journey_id) REFERENCES journeys(id) ON DELETE CASCADE
                )""")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val oldDb = legacy.writableDatabase
        val journeyId = oldDb.insertOrThrow("journeys", null, ContentValues().apply {
            put("name", "Legacy trip")
            put("mode", 4)
            put("started_at", 1_700_000_000_000L)
            put("status", 4)
            put("distance_m", 3_250.0)
            put("total_ms", 900_000L)
            put("moving_ms", 700_000L)
        })
        oldDb.insertOrThrow("location_samples", null, ContentValues().apply {
            put("journey_id", journeyId)
            put("latitude", -7.95)
            put("longitude", 112.62)
            put("timestamp_ms", 1_700_000_100_000L)
            put("accuracy_m", 5.0)
        })
        legacy.close()

        val upgraded = JourneyDatabase(context)
        database = upgraded
        try {
            val journey = upgraded.journeyById(journeyId)
            val sample = upgraded.latestSample(journeyId)
            assertNotNull(journey)
            assertNotNull(sample)
            assertEquals("Legacy trip", journey!!.name)
            assertEquals(3_250.0, journey.distanceM, 0.001)
            assertEquals(-7.95, sample!!.latitude, 0.000001)
            assertEquals(112.62, sample.longitude, 0.000001)
            assertEquals(0L, sample.elapsedRealtimeMs)
            assertTrue(!sample.routeBreakBefore)
            assertTrue(sample.sampleId > 0L)
            val ambientTableExists = upgraded.readableDatabase.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='ambient_temperature_samples'",
                null
            ).use { it.moveToFirst() }
            assertTrue(ambientTableExists)
            val algorithmColumnExists = upgraded.readableDatabase.rawQuery("PRAGMA table_info(journeys)", null).use { cursor ->
                var found = false
                while (cursor.moveToNext()) if (cursor.getString(1) == "elevation_algorithm_version") found = true
                found
            }
            assertTrue(algorithmColumnExists)
        } finally {
            context.deleteDatabase("mtrack.db")
        }
    }

    @Test
    fun hikingJourneyStoresAlgorithmVersionAndAmbientReadingsWithSource() {
        val id = database.createJourney(mode = 8, name = "Mountain walk")
        database.appendAmbientTemperature(id, 1_800_000_000_000L, 18.5)
        database.appendAmbientTemperature(id, 1_800_000_060_000L, 18.7)
        val reading = database.latestAmbientTemperature(id)
        val algorithmVersion = database.readableDatabase.rawQuery(
            "SELECT elevation_algorithm_version FROM journeys WHERE id=?",
            arrayOf(id.toString())
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else -1 }

        assertEquals(1, algorithmVersion)
        assertEquals(18.5, reading!!.temperatureCelsius, 0.001)
        assertEquals("PHONE_AMBIENT_SENSOR", reading.source)
        assertEquals(1_800_000_000_000L, reading.timestampMs)
        database.deleteJourney(id)
        assertEquals(null, database.latestAmbientTemperature(id))
    }

    @Test
    fun mountainAltitudeQueryUsesOnlyAcceptedSamplesAndRetainsVerticalAccuracy() {
        val id = database.createJourney(mode = 8)
        database.appendLocation(
            id, -7.95, 112.62, 1_800_000_000_000L, 4f, 450.0, null, null,
            elapsedRealtimeMs = 1_000L, verticalAccuracyM = 5f
        )
        database.appendLocation(
            id, -7.951, 112.621, 1_800_000_005_000L, 4f, 999.0, null, null,
            elapsedRealtimeMs = 6_000L, verticalAccuracyM = 80f,
            validationStatus = "rejected", rejectionReason = "gps_filter_rejected"
        )
        val samples = database.mountainAltitudeSamples(id)
        assertEquals(1, samples.size)
        assertEquals(450.0, samples.single().altitudeM, 0.001)
        assertEquals(5f, samples.single().verticalAccuracyM!!)
    }

}
