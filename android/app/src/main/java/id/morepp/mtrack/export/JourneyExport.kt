package id.morepp.mtrack.export

import id.morepp.mtrack.data.JourneyRecord
import id.morepp.mtrack.data.JourneySample
import java.time.Instant

object JourneyExport {
    fun toGpx(journey: JourneyRecord, samples: List<JourneySample>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<gpx version="1.1" creator="MTrack" xmlns="http://www.topografix.com/GPX/1/1">""")
        val sourceDescription = if (journey.isImported) "Imported GPX" else "Recorded by MTrack GPS"
        appendLine("  <metadata><name>${xml(journey.name)}</name><time>${Instant.ofEpochMilli(journey.startedAt)}</time><desc>${xml(sourceDescription)}</desc></metadata>")
        appendLine("  <trk><name>${xml(journey.name)}</name><trkseg>")
        var previousTimestampMs: Long? = null
        var previousElapsedRealtimeMs: Long? = null
        samples.filter { it.validationStatus == "accepted" || it.validationStatus == "imported" }.forEach { sample ->
            val timestampMs = previousTimestampMs?.let { previous ->
                val elapsedDelta = previousElapsedRealtimeMs?.let { sample.elapsedRealtimeMs - it }
                    ?.takeIf { it > 0L } ?: 1L
                maxOf(sample.timestampMs, previous + elapsedDelta)
            } ?: sample.timestampMs
            append("    <trkpt lat=\"").append(sample.latitude).append("\" lon=\"").append(sample.longitude).append("\">")
            sample.altitudeM?.let { append("<ele>").append(it).append("</ele>") }
            append("<time>").append(Instant.ofEpochMilli(timestampMs)).append("</time>")
            appendLine("</trkpt>")
            previousTimestampMs = timestampMs
            previousElapsedRealtimeMs = sample.elapsedRealtimeMs
        }
        appendLine("  </trkseg></trk>")
        appendLine("</gpx>")
    }

    fun toCsv(journey: JourneyRecord, samples: List<JourneySample>): String = buildString {
        val headers = listOf(
            "record_type", "journey_id", "journey_name", "transport_mode", "journey_source", "started_at", "ended_at",
            "total_distance_m", "total_duration_ms", "moving_time_ms", "stopped_time_ms", "paused_time_ms",
            "average_speed_moving_mps", "average_speed_total_mps", "maximum_speed_mps", "elevation_gain_m", "calories_estimate",
            "sample_index", "latitude", "longitude", "timestamp_iso8601", "elapsed_realtime_ms",
            "horizontal_accuracy_m", "vertical_accuracy_m", "altitude_m", "speed_mps", "bearing_deg",
            "validation_status", "rejection_reason"
        )
        appendLine(headers.joinToString(",") { csv(it) })
        val summary = listOf(
            "journey", journey.id.toString(), journey.name, journey.mode.toString(),
            if (journey.isImported) "imported_gpx" else "mtrack_gps",
            Instant.ofEpochMilli(journey.startedAt).toString(),
            journey.endedAt?.let { Instant.ofEpochMilli(it).toString() } ?: "",
            journey.distanceM.toString(), journey.totalMs.toString(), journey.movingMs.toString(),
            journey.stoppedMs.toString(), journey.pausedMs.toString(),
            journey.averageSpeedMovingMps?.toString() ?: "",
            journey.averageSpeedTotalMps?.toString() ?: "",
            journey.maxSpeedMps?.toString() ?: "", journey.elevationGainM?.toString() ?: "", journey.caloriesEstimate?.toString() ?: ""
        ) + List(12) { "" }
        appendLine(summary.joinToString(",") { csv(it) })
        samples.forEachIndexed { index, sample ->
            val row = listOf(
                "sample", journey.id.toString(), journey.name, journey.mode.toString(),
                if (journey.isImported) "imported_gpx" else "mtrack_gps",
                "", "", "", "", "", "", "", "", "", "", "", "",
                index.toString(), sample.latitude.toString(), sample.longitude.toString(),
                Instant.ofEpochMilli(sample.timestampMs).toString(), sample.elapsedRealtimeMs.toString(),
                sample.accuracyM?.toString() ?: "", sample.verticalAccuracyM?.toString() ?: "",
                sample.altitudeM?.toString() ?: "", sample.speedMps?.toString() ?: "",
                sample.bearingDeg?.toString() ?: "", sample.validationStatus, sample.rejectionReason ?: ""
            )
            appendLine(row.joinToString(",") { csv(it) })
        }
    }

    private fun csv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value

    private fun xml(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")
}
