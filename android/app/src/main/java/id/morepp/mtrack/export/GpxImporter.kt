package id.morepp.mtrack.export

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.time.Instant

data class ImportedGpxPoint(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val elapsedRealtimeMs: Long,
    val altitudeM: Double?,
    val breakBefore: Boolean = false
)

data class ImportedGpx(
    val name: String,
    val points: List<ImportedGpxPoint>
)

object GpxImporter {
    private const val MAX_FILE_BYTES = 10 * 1024 * 1024
    private const val MAX_POINTS = 200_000

    fun parse(input: InputStream): ImportedGpx {
        val bytes = input.use { stream ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8_192)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_FILE_BYTES) { "GPX file is larger than 10 MB" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        require(bytes.isNotEmpty()) { "GPX file is empty" }

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var name = "Imported journey"
        val rawPoints = mutableListOf<RawPoint>()
        var currentPoint: RawPoint? = null
        var currentTag: String? = null
        var inTrackSegment = false
        var firstPointInTrackSegment = false
        var hasSeenTrackPoint = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.lowercase()
                    when (currentTag) {
                        "trkseg" -> {
                            inTrackSegment = true
                            firstPointInTrackSegment = true
                        }
                        "name" -> if (rawPoints.isEmpty() && currentPoint == null) {
                            val value = parser.nextText().trim()
                            if (value.isNotBlank()) name = value.take(80)
                            currentTag = null
                        }
                        "trkpt", "rtept" -> {
                            require(rawPoints.size < MAX_POINTS) { "GPX contains too many route points" }
                            val lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
                                ?: error("Invalid GPX latitude")
                            val lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
                                ?: error("Invalid GPX longitude")
                            require(lat.isFinite() && lat in -90.0..90.0) { "Latitude is out of range" }
                            require(lon.isFinite() && lon in -180.0..180.0) { "Longitude is out of range" }
                            val breakBefore = currentTag == "trkpt" && inTrackSegment && firstPointInTrackSegment && hasSeenTrackPoint
                            currentPoint = RawPoint(lat, lon, breakBefore = breakBefore)
                            if (currentTag == "trkpt" && inTrackSegment) {
                                firstPointInTrackSegment = false
                                hasSeenTrackPoint = true
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val value = parser.text.trim()
                    if (value.isNotEmpty()) {
                        when (currentTag) {
                            "ele" -> currentPoint?.altitude = value.toDoubleOrNull()?.takeIf { it.isFinite() }
                            "time" -> currentPoint?.timestamp = runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name.lowercase()) {
                        "trkseg" -> inTrackSegment = false
                        "trkpt", "rtept" -> currentPoint?.let {
                            rawPoints += it
                            currentPoint = null
                        }
                    }
                    currentTag = null
                }
            }
            event = parser.next()
        }
        require(rawPoints.size >= 2) { "GPX must contain at least two valid route points" }
        val baseTime = rawPoints.firstNotNullOfOrNull { it.timestamp } ?: System.currentTimeMillis()
        val points = rawPoints.mapIndexed { index, point ->
            ImportedGpxPoint(
                latitude = point.latitude,
                longitude = point.longitude,
                timestampMs = point.timestamp ?: baseTime + index * 1_000L,
                elapsedRealtimeMs = index * 1_000L,
                altitudeM = point.altitude,
                breakBefore = point.breakBefore
            )
        }
        require(points.zipWithNext().all { (a, b) -> b.timestampMs >= a.timestampMs }) {
            "GPX timestamps must be chronological"
        }
        return ImportedGpx(name, points)
    }

    private data class RawPoint(
        val latitude: Double,
        val longitude: Double,
        var timestamp: Long? = null,
        var altitude: Double? = null,
        val breakBefore: Boolean = false
    )
}
