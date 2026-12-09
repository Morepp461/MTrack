package id.morepp.mtrack.export

import id.morepp.mtrack.data.JourneyRecord
import id.morepp.mtrack.data.JourneySample
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyExportTest {
    private fun journey(name: String = "Morning ride", isImported: Boolean = false) = JourneyRecord(
        id = 7L,
        name = name,
        mode = 2,
        startedAt = 1_700_000_000_000L,
        endedAt = 1_700_000_900_000L,
        status = 4,
        distanceM = 3_250.5,
        totalMs = 900_000L,
        movingMs = 780_000L,
        stoppedMs = 80_000L,
        pausedMs = 40_000L,
        maxSpeedMps = 12.5,
        note = "test note",
        averageSpeedMovingMps = 4.16,
        averageSpeedTotalMps = 3.61,
        caloriesEstimate = 45.0,
        isImported = isImported
    )

    private fun samples() = listOf(
        JourneySample(
            latitude = -7.95,
            longitude = 112.62,
            timestampMs = 1_700_000_100_000L,
            elapsedRealtimeMs = 50_000L,
            accuracyM = 4.0,
            verticalAccuracyM = 6.0,
            altitudeM = 450.0,
            speedMps = 2.0,
            bearingDeg = 90.0,
            validationStatus = "accepted",
            rejectionReason = null
        )
    )

    @Test
    fun gpxContainsTrackCoordinatesAndTimestampsAndEscapesName() {
        val output = JourneyExport.toGpx(journey("Ride & walk"), samples())
        assertTrue(output.contains("<gpx version=\"1.1\""))
        assertTrue(output.contains("<name>Ride &amp; walk</name>"))
        assertTrue(output.contains("lat=\"-7.95\" lon=\"112.62\""))
        assertTrue(output.contains("<ele>450.0</ele>"))
        assertTrue(output.contains("<time>"))
        assertTrue(output.contains("</trkseg>"))
        assertTrue(output.contains("</trk>"))
    }

    @Test
    fun csvContainsSummaryAndOrderedGpsSampleColumns() {
        val output = JourneyExport.toCsv(journey(), samples())
        assertTrue(output.startsWith("record_type,journey_id,journey_name"))
        assertTrue(output.contains("average_speed_moving_mps"))
        assertTrue(output.contains("calories_estimate"))
        assertTrue(output.contains("elevation_gain_m"))
        assertTrue(output.contains("route_break_before"))
        assertTrue(output.contains("45.0"))
        assertTrue(output.contains("journey,7,Morning ride,2"))
        assertTrue(output.contains("sample,7,Morning ride,2"))
        assertTrue(output.contains("-7.95,112.62"))
        assertTrue(output.contains("accepted"))
        val rows = output.trim().lines()
        assertTrue(rows.all { it.split(",").size == 30 })
    }

    @Test
    fun gpxKeepsPointTimestampsChronologicalAfterWallClockRollback() {
        val first = samples().first().copy(timestampMs = 2_000L, elapsedRealtimeMs = 100_000L)
        val second = samples().first().copy(
            latitude = -7.951,
            timestampMs = 1_000L,
            elapsedRealtimeMs = 101_000L
        )

        val output = JourneyExport.toGpx(journey(), listOf(first, second))
        val firstTime = output.indexOf("<time>1970-01-01T00:00:02Z</time>")
        val secondTime = output.indexOf("<time>1970-01-01T00:00:03Z</time>")
        assertTrue(firstTime >= 0)
        assertTrue(secondTime > firstTime)
    }

    @Test
    fun gpxSplitsTrackSegmentsAcrossManualPauseBoundaries() {
        val first = samples().first()
        val second = samples().first().copy(
            latitude = -7.951,
            timestampMs = first.timestampMs + 1_000,
            elapsedRealtimeMs = first.elapsedRealtimeMs + 1_000,
            routeBreakBefore = true
        )
        val third = samples().first().copy(
            latitude = -7.952,
            timestampMs = first.timestampMs + 2_000,
            elapsedRealtimeMs = first.elapsedRealtimeMs + 2_000
        )

        val output = JourneyExport.toGpx(journey(), listOf(first, second, third))
        assertTrue(output.split("<trkseg>").size - 1 == 2)
        assertTrue(output.contains("route_break_before") == false)
    }

    @Test
    fun gpxMetadataPreservesImportedSource() {
        val output = JourneyExport.toGpx(journey(isImported = true), samples())
        assertTrue(output.contains("<desc>Imported GPX</desc>"))
    }

    @Test
    fun csvIdentifiesImportedGpxSourceInSummaryAndSamples() {
        val output = JourneyExport.toCsv(journey(isImported = true), samples())
        assertTrue(output.contains("journey_source"))
        assertTrue(output.contains("journey,7,Morning ride,2,imported_gpx"))
        assertTrue(output.contains("sample,7,Morning ride,2,imported_gpx"))
    }

    @Test
    fun csvEscapesCommaAndQuotesInJourneyName() {
        val output = JourneyExport.toCsv(journey("Ride, \"sunrise\""), emptyList())
        assertTrue(output.contains("\"Ride, \"\"sunrise\"\"\""))
    }
}
