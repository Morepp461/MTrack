package id.morepp.mtrack.export

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class JourneyImportExportInstrumentedTest {
    @Test
    fun importsNamespacedGpxTrackAndPreservesCoordinatesAndTimes() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><name>Malang route</name><trkseg>
                <trkpt lat="-7.9500" lon="112.6200"><ele>450.5</ele><time>2026-12-01T10:00:00Z</time></trkpt>
                <trkpt lat="-7.9510" lon="112.6210"><ele>452.0</ele><time>2026-12-01T10:00:10Z</time></trkpt>
              </trkseg></trk>
            </gpx>
        """.trimIndent()
        val imported = GpxImporter.parse(ByteArrayInputStream(xml.toByteArray()))
        assertEquals("Malang route", imported.name)
        assertEquals(2, imported.points.size)
        assertEquals(-7.95, imported.points.first().latitude, 0.000001)
        assertEquals(112.621, imported.points.last().longitude, 0.000001)
        assertEquals(452.0, imported.points.last().altitudeM!!, 0.001)
        assertEquals(10_000L, imported.points.last().timestampMs - imported.points.first().timestampMs)
    }

    @Test
    fun preservesMultipleGpxTrackSegmentsAsRouteBreaks() {
        val xml = """
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><name>Segmented route</name>
                <trkseg>
                  <trkpt lat="-7.9500" lon="112.6200"><time>2026-12-01T10:00:00Z</time></trkpt>
                </trkseg>
                <trkseg>
                  <trkpt lat="-7.9600" lon="112.6300"><time>2026-12-01T10:05:00Z</time></trkpt>
                  <trkpt lat="-7.9610" lon="112.6310"><time>2026-12-01T10:05:10Z</time></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val imported = GpxImporter.parse(ByteArrayInputStream(xml.toByteArray()))
        assertEquals(3, imported.points.size)
        assertTrue(!imported.points[0].breakBefore)
        assertTrue(imported.points[1].breakBefore)
        assertTrue(!imported.points[2].breakBefore)
    }

    @Test
    fun rejectsGpxWithInvalidCoordinates() {
        val xml = """<gpx><trk><trkseg>
            <trkpt lat="95" lon="112"><time>2026-12-01T10:00:00Z</time></trkpt>
            <trkpt lat="-7" lon="112"><time>2026-12-01T10:00:01Z</time></trkpt>
        </trkseg></trk></gpx>"""
        val failure = runCatching { GpxImporter.parse(ByteArrayInputStream(xml.toByteArray())) }
        assertTrue(failure.isFailure)
    }

    @Test
    fun createsPdfAndShareImageFromJourneyData() {
        val journey = id.morepp.mtrack.data.JourneyRecord(
            id = 1, name = "Test route", mode = 0, startedAt = 1_800_000_000_000,
            endedAt = 1_800_000_060_000, status = 4, distanceM = 1_200.0,
            totalMs = 60_000, movingMs = 55_000, stoppedMs = 5_000, pausedMs = 0,
            maxSpeedMps = 5.0, note = ""
        )
        val samples = listOf(
            id.morepp.mtrack.data.JourneySample(-7.95, 112.62, 1_800_000_000_000, 0, 4.0, null, 450.0, 2.0, null, "accepted", null),
            id.morepp.mtrack.data.JourneySample(-7.951, 112.621, 1_800_000_010_000, 10_000, 4.0, null, 452.0, 3.0, null, "accepted", null)
        )
        val pdf = ByteArrayOutputStream()
        JourneyReportExporter.writePdf(pdf, journey, samples)
        assertTrue(pdf.toByteArray().take(4).toByteArray().decodeToString().startsWith("%PDF"))

        val image = JourneyReportExporter.createShareImage(journey, samples)
        assertEquals(1080, image.width)
        assertEquals(1350, image.height)
        image.recycle()
    }
}
