package id.morepp.mtrack.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class JourneyRecord(
    val id: Long, val name: String, val mode: Int, val startedAt: Long,
    val endedAt: Long?, val status: Int, val distanceM: Double,
    val totalMs: Long, val movingMs: Long, val stoppedMs: Long,
    val pausedMs: Long, val maxSpeedMps: Double?, val note: String,
    val averageSpeedMovingMps: Double? = null, val averageSpeedTotalMps: Double? = null,
    val startLatitude: Double? = null, val startLongitude: Double? = null,
    val endLatitude: Double? = null, val endLongitude: Double? = null,
    val elevationGainM: Double? = null, val caloriesEstimate: Double? = null,
    val isImported: Boolean = false, val customModeName: String? = null
)

data class RoutePoint(val latitude: Double, val longitude: Double, val breakBefore: Boolean = false, val sampleId: Long = -1L)

data class RouteDelta(val points: List<RoutePoint>, val lastSampleId: Long)

data class JourneySegmentRecord(val mode: Int, val startedAt: Long, val endedAt: Long?, val customModeName: String? = null, val segmentType: String = "ACTIVE")

data class ImportedRoutePoint(val latitude: Double, val longitude: Double, val timestampMs: Long, val elapsedRealtimeMs: Long, val altitudeM: Double?, val breakBefore: Boolean = false)

fun downsampleRoutePoints(points: List<RoutePoint>, limit: Int = 2_000): List<RoutePoint> {
    val safeLimit = limit.coerceAtLeast(2)
    if (points.size <= safeLimit) return points
    val lastIndex = points.lastIndex
    val required = points.indices.filter { it == 0 || it == lastIndex || points[it].breakBefore }
    val keptRequired = if (required.size <= safeLimit) {
        required
    } else {
        List(safeLimit) { index ->
            required[(index * required.lastIndex / (safeLimit - 1.0)).toInt().coerceIn(0, required.lastIndex)]
        }.distinct()
    }
    val remaining = (safeLimit - keptRequired.size).coerceAtLeast(0)
    val candidates = points.indices.filterNot { it in keptRequired }
    val extras = if (remaining == 0 || candidates.isEmpty()) emptyList() else {
        List(remaining) { index ->
            candidates[(index * candidates.lastIndex / (remaining - 1.0).coerceAtLeast(1.0)).toInt().coerceIn(0, candidates.lastIndex)]
        }
    }
    return (keptRequired + extras).distinct().sorted().take(safeLimit).map(points::get)
}

data class MountainAltitudeRecord(val timestampMs: Long, val altitudeM: Double, val verticalAccuracyM: Float?)

data class AmbientTemperatureRecord(val timestampMs: Long, val temperatureCelsius: Double, val source: String)

data class JourneySample(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val elapsedRealtimeMs: Long,
    val accuracyM: Double?,
    val verticalAccuracyM: Double?,
    val altitudeM: Double?,
    val speedMps: Double?,
    val bearingDeg: Double?,
    val validationStatus: String,
    val rejectionReason: String?,
    val routeBreakBefore: Boolean = false,
    val sampleId: Long = -1L
)

class JourneyDatabase internal constructor(context: Context) :
    SQLiteOpenHelper(context, "mtrack.db", null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE journeys (
            id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, mode INTEGER NOT NULL,
            started_at INTEGER NOT NULL, ended_at INTEGER, status INTEGER NOT NULL,
            distance_m REAL NOT NULL DEFAULT 0, total_ms INTEGER NOT NULL DEFAULT 0,
            moving_ms INTEGER NOT NULL DEFAULT 0, stopped_ms INTEGER NOT NULL DEFAULT 0,
            paused_ms INTEGER NOT NULL DEFAULT 0, max_speed_mps REAL, note TEXT NOT NULL DEFAULT '', custom_mode_name TEXT,
            average_speed_moving_mps REAL, average_speed_total_mps REAL, start_latitude REAL, start_longitude REAL,
            end_latitude REAL, end_longitude REAL, elevation_gain_m REAL, calories_estimate REAL, elevation_algorithm_version INTEGER
        )""".trimIndent())
        db.execSQL("""CREATE TABLE location_samples (
            id INTEGER PRIMARY KEY AUTOINCREMENT, journey_id INTEGER NOT NULL,
            latitude REAL NOT NULL, longitude REAL NOT NULL, timestamp_ms INTEGER NOT NULL,
            accuracy_m REAL, altitude_m REAL, speed_mps REAL, bearing_deg REAL,
            elapsed_realtime_ms INTEGER NOT NULL DEFAULT 0, vertical_accuracy_m REAL,
            validation_status TEXT NOT NULL DEFAULT 'accepted', rejection_reason TEXT,
            route_break_before INTEGER NOT NULL DEFAULT 0,
            FOREIGN KEY(journey_id) REFERENCES journeys(id) ON DELETE CASCADE
        )""".trimIndent())
        db.execSQL("CREATE INDEX idx_samples_journey_time ON location_samples(journey_id, timestamp_ms)")
        db.execSQL("CREATE INDEX idx_samples_journey_elapsed ON location_samples(journey_id, elapsed_realtime_ms)")
        db.execSQL("CREATE INDEX idx_samples_journey_id ON location_samples(journey_id, id)")
        db.execSQL("""CREATE TABLE ambient_temperature_samples (
            id INTEGER PRIMARY KEY AUTOINCREMENT, journey_id INTEGER NOT NULL, timestamp_ms INTEGER NOT NULL,
            temperature_celsius REAL NOT NULL, source TEXT NOT NULL, source_device TEXT, accuracy_celsius REAL,
            FOREIGN KEY(journey_id) REFERENCES journeys(id) ON DELETE CASCADE
        )""".trimIndent())
        db.execSQL("CREATE INDEX idx_ambient_journey_time ON ambient_temperature_samples(journey_id, timestamp_ms)")
        db.execSQL("""CREATE TABLE journey_segments (
            id INTEGER PRIMARY KEY AUTOINCREMENT, journey_id INTEGER NOT NULL,
            mode INTEGER NOT NULL, started_at INTEGER NOT NULL, ended_at INTEGER, custom_mode_name TEXT, segment_type TEXT NOT NULL DEFAULT 'ACTIVE',
            FOREIGN KEY(journey_id) REFERENCES journeys(id) ON DELETE CASCADE
        )""".trimIndent())
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive migrations only. Never discard recorded journeys during upgrades.
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE location_samples ADD COLUMN elapsed_realtime_ms INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE location_samples ADD COLUMN vertical_accuracy_m REAL")
            db.execSQL("ALTER TABLE location_samples ADD COLUMN validation_status TEXT NOT NULL DEFAULT 'accepted'")
            db.execSQL("ALTER TABLE location_samples ADD COLUMN rejection_reason TEXT")
            db.execSQL("ALTER TABLE journeys ADD COLUMN average_speed_mps REAL")
            db.execSQL("ALTER TABLE journeys ADD COLUMN start_latitude REAL")
            db.execSQL("ALTER TABLE journeys ADD COLUMN start_longitude REAL")
            db.execSQL("ALTER TABLE journeys ADD COLUMN end_latitude REAL")
            db.execSQL("ALTER TABLE journeys ADD COLUMN end_longitude REAL")
            db.execSQL("ALTER TABLE journeys ADD COLUMN elevation_gain_m REAL")
            db.execSQL("ALTER TABLE journeys ADD COLUMN calories_estimate REAL")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_samples_journey_elapsed ON location_samples(journey_id, elapsed_realtime_ms)")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE journeys ADD COLUMN average_speed_moving_mps REAL")
            db.execSQL("ALTER TABLE journeys ADD COLUMN average_speed_total_mps REAL")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE location_samples ADD COLUMN route_break_before INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 5) {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_samples_journey_id ON location_samples(journey_id, id)")
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE journeys ADD COLUMN custom_mode_name TEXT")
            db.execSQL("ALTER TABLE journey_segments ADD COLUMN custom_mode_name TEXT")
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE journey_segments ADD COLUMN segment_type TEXT NOT NULL DEFAULT 'ACTIVE'")
        }
        if (oldVersion < 8) {
            db.execSQL("ALTER TABLE journeys ADD COLUMN elevation_algorithm_version INTEGER")
            db.execSQL("""CREATE TABLE ambient_temperature_samples (
            id INTEGER PRIMARY KEY AUTOINCREMENT, journey_id INTEGER NOT NULL, timestamp_ms INTEGER NOT NULL,
            temperature_celsius REAL NOT NULL, source TEXT NOT NULL, source_device TEXT, accuracy_celsius REAL,
            FOREIGN KEY(journey_id) REFERENCES journeys(id) ON DELETE CASCADE
        )""".trimIndent())
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_ambient_journey_time ON ambient_temperature_samples(journey_id, timestamp_ms)")
        }
    }

    fun createJourney(mode: Int, name: String = "Journey", customModeName: String? = null): Long {
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val id = db.insertOrThrow("journeys", null, ContentValues().apply {
                put("name", name.trim().take(80).ifBlank { "Journey" }); put("mode", mode); put("started_at", now); put("status", 1); put("custom_mode_name", customModeName?.trim()?.take(50)?.takeIf { mode == 7 && it.isNotBlank() }); if (mode == 8) put("elevation_algorithm_version", 1)
            })
            db.insertOrThrow("journey_segments", null, ContentValues().apply {
                put("journey_id", id); put("mode", mode); put("started_at", now); put("custom_mode_name", customModeName?.trim()?.take(50)?.takeIf { mode == 7 && it.isNotBlank() }); put("segment_type", "ACTIVE")
            })
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun importJourney(name: String, points: List<ImportedRoutePoint>): Long {
        require(points.size >= 2) { "At least two route points are required" }
        val startedAt = points.first().timestampMs
        val endedAt = points.last().timestampMs.coerceAtLeast(startedAt)
        var distanceM = 0.0
        var elevationGainM = 0.0
        var hasElevationPairs = false
        points.zipWithNext().forEach { (a, b) ->
            if (b.breakBefore) return@forEach
            val earthRadius = 6_371_000.0
            val lat1 = Math.toRadians(a.latitude)
            val lat2 = Math.toRadians(b.latitude)
            val deltaLat = Math.toRadians(b.latitude - a.latitude)
            val deltaLon = Math.toRadians(b.longitude - a.longitude)
            val h = kotlin.math.sin(deltaLat / 2).let { it * it } +
                kotlin.math.cos(lat1) * kotlin.math.cos(lat2) *
                kotlin.math.sin(deltaLon / 2).let { it * it }
            distanceM += 2 * earthRadius * kotlin.math.asin(kotlin.math.sqrt(h.coerceIn(0.0, 1.0)))
            if (a.altitudeM != null && b.altitudeM != null) {
                hasElevationPairs = true
                val ascent = b.altitudeM - a.altitudeM
                if (ascent > 3.0) elevationGainM += ascent - 3.0
            }
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val id = db.insertOrThrow("journeys", null, ContentValues().apply {
                put("name", name.trim().take(80).ifBlank { "Imported journey" })
                put("mode", 7); put("started_at", startedAt); put("ended_at", endedAt); put("status", 4)
                put("distance_m", distanceM); put("total_ms", endedAt - startedAt)
                if (hasElevationPairs) put("elevation_gain_m", elevationGainM)
                put("start_latitude", points.first().latitude); put("start_longitude", points.first().longitude)
                put("end_latitude", points.last().latitude); put("end_longitude", points.last().longitude)
            })
            db.insertOrThrow("journey_segments", null, ContentValues().apply {
                put("journey_id", id); put("mode", 7); put("started_at", startedAt); put("ended_at", endedAt); put("segment_type", "ACTIVE")
            })
            points.forEach { point ->
                db.insertOrThrow("location_samples", null, ContentValues().apply {
                    put("journey_id", id); put("latitude", point.latitude); put("longitude", point.longitude)
                    put("timestamp_ms", point.timestampMs); put("elapsed_realtime_ms", point.elapsedRealtimeMs)
                    put("altitude_m", point.altitudeM); put("validation_status", "imported")
                    put("route_break_before", if (point.breakBefore) 1 else 0)
                })
            }
            db.setTransactionSuccessful()
            return id
        } finally { db.endTransaction() }
    }
    fun changeMode(
        journeyId: Long,
        mode: Int,
        customModeName: String? = null,
        segmentType: String = "ACTIVE",
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL(
                "UPDATE journey_segments SET ended_at = ? WHERE journey_id = ? AND ended_at IS NULL",
                arrayOf(timestampMs, journeyId)
            )
            db.insertOrThrow("journey_segments", null, ContentValues().apply {
                put("journey_id", journeyId)
                put("mode", mode)
                put("started_at", timestampMs)
                put("custom_mode_name", customModeName?.trim()?.take(50)?.takeIf { mode == 7 && it.isNotBlank() })
                put("segment_type", segmentType)
            })
            db.update(
                "journeys",
                ContentValues().apply {
                    put("mode", mode)
                    put("custom_mode_name", customModeName?.trim()?.take(50)?.takeIf { mode == 7 && it.isNotBlank() })
                    if (mode == 8) put("elevation_algorithm_version", 1)
                },
                "id = ?",
                arrayOf(journeyId.toString())
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun switchSegment(
        journeyId: Long,
        segmentType: String,
        mode: Int,
        customModeName: String? = null,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL(
                "UPDATE journey_segments SET ended_at = ? WHERE journey_id = ? AND ended_at IS NULL",
                arrayOf(timestampMs, journeyId)
            )
            db.insertOrThrow("journey_segments", null, ContentValues().apply {
                put("journey_id", journeyId)
                put("mode", mode)
                put("started_at", timestampMs)
                put("custom_mode_name", customModeName?.trim()?.take(50)?.takeIf { mode == 7 && it.isNotBlank() })
                put("segment_type", segmentType)
            })
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun appendLocation(
        journeyId: Long, latitude: Double, longitude: Double, timestampMs: Long,
        accuracyM: Float?, altitudeM: Double?, speedMps: Float?, bearingDeg: Float?,
        elapsedRealtimeMs: Long = 0L, verticalAccuracyM: Float? = null,
        validationStatus: String = "accepted", rejectionReason: String? = null,
        snapshotValues: LongArray? = null, routeBreakBefore: Boolean = false
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val previousAltitude = if (
                validationStatus == "accepted" && !routeBreakBefore && altitudeM != null &&
                verticalAccuracyM != null && verticalAccuracyM <= 15f
            ) {
                db.rawQuery(
                    """SELECT altitude_m,vertical_accuracy_m FROM location_samples
                       WHERE journey_id=? AND validation_status='accepted' AND altitude_m IS NOT NULL
                         AND id > COALESCE((
                           SELECT MAX(id) FROM location_samples WHERE journey_id=? AND route_break_before=1
                         ), 0)
                       ORDER BY id DESC LIMIT 1""".trimIndent(),
                    arrayOf(journeyId.toString(), journeyId.toString())
                ).use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(1) && cursor.getFloat(1) <= 15f) cursor.getDouble(0) else null
                }
            } else null
            db.insertOrThrow("location_samples", null, ContentValues().apply {
                put("journey_id", journeyId); put("latitude", latitude); put("longitude", longitude)
                put("timestamp_ms", timestampMs)
                if (accuracyM != null) put("accuracy_m", accuracyM)
                if (altitudeM != null) put("altitude_m", altitudeM)
                if (speedMps != null) put("speed_mps", speedMps)
                if (bearingDeg != null) put("bearing_deg", bearingDeg)
                put("elapsed_realtime_ms", elapsedRealtimeMs)
                if (verticalAccuracyM != null) put("vertical_accuracy_m", verticalAccuracyM)
                put("validation_status", validationStatus)
                if (rejectionReason != null) put("rejection_reason", rejectionReason)
                put("route_break_before", if (routeBreakBefore) 1 else 0)
            })
            if (validationStatus == "accepted" || validationStatus == "imported") {
                db.execSQL(
                    """UPDATE journeys SET
                        start_latitude = COALESCE(start_latitude, ?),
                        start_longitude = COALESCE(start_longitude, ?),
                        end_latitude = ?, end_longitude = ?
                       WHERE id = ?""".trimIndent(),
                    arrayOf<Any>(latitude, longitude, latitude, longitude, journeyId)
                )
            }
            if (previousAltitude != null && altitudeM != null) {
                val ascent = (altitudeM - previousAltitude - 3.0).coerceAtLeast(0.0)
                db.execSQL(
                    "UPDATE journeys SET elevation_gain_m = COALESCE(elevation_gain_m, 0) + ? WHERE id = ?",
                    arrayOf<Any>(ascent, journeyId)
                )
            }
            // Keep the GPS sample and its derived journey totals in one transaction.
            snapshotValues?.let { updateSnapshotRow(db, journeyId, it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateSnapshot(journeyId: Long, values: LongArray) {
        updateSnapshotRow(writableDatabase, journeyId, values)
    }

    private fun updateSnapshotRow(db: SQLiteDatabase, journeyId: Long, values: LongArray) {
        if (values.size < 12) return
        db.update("journeys", ContentValues().apply {
            put("status", values[0].toInt()); put("distance_m", values[1] / 1_000.0)
            put("total_ms", values[2]); put("moving_ms", values[3])
            put("stopped_ms", values[4]); put("paused_ms", values[5])
            if (values[7] >= 0) put("average_speed_moving_mps", values[7] / 1_000.0)
            if (values[8] >= 0) put("average_speed_total_mps", values[8] / 1_000.0)
            if (values[9] >= 0) put("max_speed_mps", values[9] / 1_000.0)
        }, "id = ?", arrayOf(journeyId.toString()))
    }

    fun finishJourney(journeyId: Long, values: LongArray?) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val content = ContentValues().apply {
                put("ended_at", now); put("status", 4)
                if (values != null && values.size >= 12) {
                    put("distance_m", values[1] / 1_000.0); put("total_ms", values[2])
                    put("moving_ms", values[3]); put("stopped_ms", values[4]); put("paused_ms", values[5])
                    if (values[7] >= 0) put("average_speed_moving_mps", values[7] / 1_000.0)
                    if (values[8] >= 0) put("average_speed_total_mps", values[8] / 1_000.0)
                    if (values[9] >= 0) put("max_speed_mps", values[9] / 1_000.0)
                }
            }
            db.update("journeys", content, "id = ?", arrayOf(journeyId.toString()))
            db.execSQL(
                "UPDATE journey_segments SET ended_at = ? WHERE journey_id = ? AND ended_at IS NULL",
                arrayOf(now, journeyId)
            )
            val finished = journeyById(journeyId)
            if (finished != null) {
                estimateCaloriesForJourney(journeyId, finished.mode, finished.movingMs)?.let { estimate ->
                    db.update(
                        "journeys",
                        ContentValues().apply { put("calories_estimate", estimate) },
                        "id = ?",
                        arrayOf(journeyId.toString())
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun recentJourneys(limit: Int = 100): List<JourneyRecord> {
        val rows = mutableListOf<JourneyRecord>()
        readableDatabase.rawQuery(
            "SELECT id,name,mode,started_at,ended_at,status,distance_m,total_ms,moving_ms,stopped_ms,paused_ms,max_speed_mps,note,average_speed_moving_mps,average_speed_total_mps,start_latitude,start_longitude,end_latitude,end_longitude,elevation_gain_m,calories_estimate,EXISTS(SELECT 1 FROM location_samples WHERE location_samples.journey_id=journeys.id AND validation_status='imported'),custom_mode_name FROM journeys ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) rows += JourneyRecord(
                c.getLong(0), c.getString(1), c.getInt(2), c.getLong(3),
                if (c.isNull(4)) null else c.getLong(4), c.getInt(5), c.getDouble(6),
                c.getLong(7), c.getLong(8), c.getLong(9), c.getLong(10),
                if (c.isNull(11)) null else c.getDouble(11), c.getString(12),
                if (c.isNull(13)) null else c.getDouble(13),
                if (c.isNull(14)) null else c.getDouble(14),
                if (c.isNull(15)) null else c.getDouble(15),
                if (c.isNull(16)) null else c.getDouble(16),
                if (c.isNull(17)) null else c.getDouble(17),
                if (c.isNull(18)) null else c.getDouble(18),
                if (c.isNull(19)) null else c.getDouble(19),
                if (c.isNull(20)) null else c.getDouble(20),
                c.getInt(21) == 1,
                if (c.isNull(22)) null else c.getString(22)
            )
        }
        return rows
    }

    fun journeyById(journeyId: Long): JourneyRecord? =
        recentJourneys(1_000).firstOrNull { it.id == journeyId }

    fun activeJourney(): JourneyRecord? =
        recentJourneys(1_000).firstOrNull { it.endedAt == null && it.status in 1..3 }

    fun journeySegments(journeyId: Long): List<JourneySegmentRecord> {
        val result = mutableListOf<JourneySegmentRecord>()
        readableDatabase.rawQuery(
            "SELECT mode,started_at,ended_at,custom_mode_name,segment_type FROM journey_segments WHERE journey_id=? ORDER BY id ASC",
            arrayOf(journeyId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result += JourneySegmentRecord(
                mode = cursor.getInt(0),
                startedAt = cursor.getLong(1),
                endedAt = if (cursor.isNull(2)) null else cursor.getLong(2),
                customModeName = if (cursor.isNull(3)) null else cursor.getString(3),
                segmentType = cursor.getString(4)
            )
        }
        return result
    }

    fun estimateCaloriesForJourney(journeyId: Long, fallbackMode: Int, movingDurationMs: Long): Double? {
        if (movingDurationMs <= 0) return null
        val activeSegments = journeySegments(journeyId).filter { it.segmentType == "ACTIVE" }
        if (activeSegments.isEmpty()) return caloriesForMode(fallbackMode, movingDurationMs)
        var weightedMet = 0.0
        var totalSegmentDuration = 0L
        for (segment in activeSegments) {
            val met = metForMode(segment.mode) ?: return null
            val duration = (segment.endedAt ?: System.currentTimeMillis()) - segment.startedAt
            // Wall-clock rollback makes per-mode duration unknowable. Do not fabricate
            // a weighted calorie estimate from only the segments that remain positive.
            if (duration < 0L) return null
            if (duration == 0L) continue
            weightedMet += met * duration
            totalSegmentDuration += duration
        }
        if (totalSegmentDuration <= 0L) return null
        val averageMet = weightedMet / totalSegmentDuration
        return caloriesForMet(averageMet, movingDurationMs)
    }

    private fun caloriesForMode(mode: Int, movingDurationMs: Long): Double? =
        metForMode(mode)?.let { caloriesForMet(it, movingDurationMs) }

    private fun metForMode(mode: Int): Double? = when (mode) {
        0 -> 3.5 // Walking
        1 -> 8.0 // Running
        2 -> 6.8 // Bicycle
        3 -> 2.5 // Motorcycle
        4, 5, 6 -> 1.3 // Car, bus, train
        8 -> 6.0 // Hiking
        else -> null
    }

    private fun caloriesForMet(met: Double, movingDurationMs: Long): Double? {
        if (movingDurationMs <= 0) return null
        // Generic 70 kg reference mass; not a personalized or medical measurement.
        return (met * 3.5 * 70.0 / 200.0 * (movingDurationMs / 60_000.0))
            .takeIf { it.isFinite() && it > 0.0 }
    }

    fun mountainAltitudeSamples(journeyId: Long, limit: Int = 5_000): List<MountainAltitudeRecord> {
        val samples = mutableListOf<MountainAltitudeRecord>()
        readableDatabase.rawQuery(
            """SELECT timestamp_ms, altitude_m, vertical_accuracy_m FROM location_samples
               WHERE journey_id=? AND validation_status='accepted' AND altitude_m IS NOT NULL
               ORDER BY id DESC LIMIT ?""".trimIndent(),
            arrayOf(journeyId.toString(), limit.coerceIn(1, 10_000).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                samples += MountainAltitudeRecord(
                    timestampMs = cursor.getLong(0),
                    altitudeM = cursor.getDouble(1),
                    verticalAccuracyM = if (cursor.isNull(2)) null else cursor.getFloat(2)
                )
            }
        }
        return samples.asReversed()
    }

    fun appendAmbientTemperature(
        journeyId: Long,
        timestampMs: Long,
        temperatureCelsius: Double,
        source: String = "PHONE_AMBIENT_SENSOR"
    ) {
        if (!temperatureCelsius.isFinite() || temperatureCelsius !in -80.0..80.0 || timestampMs <= 0L) return
        val db = writableDatabase
        val previous = db.rawQuery(
            "SELECT timestamp_ms, temperature_celsius FROM ambient_temperature_samples WHERE journey_id=? ORDER BY id DESC LIMIT 1",
            arrayOf(journeyId.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) to cursor.getDouble(1) else null
        }
        if (previous != null && timestampMs - previous.first < 5 * 60_000L &&
            kotlin.math.abs(temperatureCelsius - previous.second) < 1.0
        ) return
        db.insertOrThrow("ambient_temperature_samples", null, ContentValues().apply {
            put("journey_id", journeyId)
            put("timestamp_ms", timestampMs)
            put("temperature_celsius", temperatureCelsius)
            put("source", source)
        })
    }

    fun latestAmbientTemperature(journeyId: Long): AmbientTemperatureRecord? =
        readableDatabase.rawQuery(
            "SELECT timestamp_ms, temperature_celsius, source FROM ambient_temperature_samples WHERE journey_id=? ORDER BY id DESC LIMIT 1",
            arrayOf(journeyId.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else AmbientTemperatureRecord(
                timestampMs = cursor.getLong(0),
                temperatureCelsius = cursor.getDouble(1),
                source = cursor.getString(2)
            )
        }

    fun mountainAltitudeSamples(journeyId: Long, limit: Int = 5_000): List<MountainAltitudeRecord> {
        val samples = mutableListOf<MountainAltitudeRecord>()
        readableDatabase.rawQuery(
            """SELECT timestamp_ms, altitude_m, vertical_accuracy_m FROM location_samples
               WHERE journey_id=? AND validation_status='accepted' AND altitude_m IS NOT NULL
               ORDER BY id DESC LIMIT ?""".trimIndent(),
            arrayOf(journeyId.toString(), limit.coerceIn(1, 10_000).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                samples += MountainAltitudeRecord(
                    timestampMs = cursor.getLong(0),
                    altitudeM = cursor.getDouble(1),
                    verticalAccuracyM = if (cursor.isNull(2)) null else cursor.getFloat(2)
                )
            }
        }
        return samples.asReversed()
    }

    fun appendAmbientTemperature(
        journeyId: Long,
        timestampMs: Long,
        temperatureCelsius: Double,
        source: String = "PHONE_AMBIENT_SENSOR"
    ) {
        if (!temperatureCelsius.isFinite() || temperatureCelsius !in -80.0..80.0 || timestampMs <= 0L) return
        val db = writableDatabase
        val previous = db.rawQuery(
            "SELECT timestamp_ms, temperature_celsius FROM ambient_temperature_samples WHERE journey_id=? ORDER BY id DESC LIMIT 1",
            arrayOf(journeyId.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) to cursor.getDouble(1) else null
        }
        if (previous != null && timestampMs - previous.first in 0 until 5 * 60_000L &&
            kotlin.math.abs(temperatureCelsius - previous.second) < 1.0
        ) return
        db.insertOrThrow("ambient_temperature_samples", null, ContentValues().apply {
            put("journey_id", journeyId)
            put("timestamp_ms", timestampMs)
            put("temperature_celsius", temperatureCelsius)
            put("source", source)
        })
    }

    fun latestAmbientTemperature(journeyId: Long): AmbientTemperatureRecord? =
        readableDatabase.rawQuery(
            "SELECT timestamp_ms, temperature_celsius, source FROM ambient_temperature_samples WHERE journey_id=? ORDER BY id DESC LIMIT 1",
            arrayOf(journeyId.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else AmbientTemperatureRecord(
                timestampMs = cursor.getLong(0),
                temperatureCelsius = cursor.getDouble(1),
                source = cursor.getString(2)
            )
        }

    fun latestSample(journeyId: Long): JourneySample? {
        readableDatabase.rawQuery(
            """SELECT latitude,longitude,timestamp_ms,elapsed_realtime_ms,accuracy_m,
                vertical_accuracy_m,altitude_m,speed_mps,bearing_deg,validation_status,rejection_reason,route_break_before,id
               FROM location_samples WHERE journey_id=? AND validation_status IN ('accepted','imported') ORDER BY id DESC LIMIT 1""".trimIndent(),
            arrayOf(journeyId.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return JourneySample(
                latitude = cursor.getDouble(0),
                longitude = cursor.getDouble(1),
                timestampMs = cursor.getLong(2),
                elapsedRealtimeMs = cursor.getLong(3),
                accuracyM = if (cursor.isNull(4)) null else cursor.getDouble(4),
                verticalAccuracyM = if (cursor.isNull(5)) null else cursor.getDouble(5),
                altitudeM = if (cursor.isNull(6)) null else cursor.getDouble(6),
                speedMps = if (cursor.isNull(7)) null else cursor.getDouble(7),
                bearingDeg = if (cursor.isNull(8)) null else cursor.getDouble(8),
                validationStatus = cursor.getString(9),
                rejectionReason = if (cursor.isNull(10)) null else cursor.getString(10),
                routeBreakBefore = cursor.getInt(11) == 1,
                sampleId = cursor.getLong(12)
            )
        }
    }

    fun routePoints(journeyId: Long, limit: Int = 2_000): List<RoutePoint> {
        val all = mutableListOf<RoutePoint>()
        readableDatabase.rawQuery(
            "SELECT latitude,longitude,route_break_before,id FROM location_samples WHERE journey_id=? AND validation_status IN ('accepted','imported') ORDER BY id ASC",
            arrayOf(journeyId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) all += RoutePoint(cursor.getDouble(0), cursor.getDouble(1), cursor.getInt(2) == 1, cursor.getLong(3))
        }
        return downsampleRoutePoints(all, limit)
    }

    fun routeDelta(journeyId: Long, afterSampleId: Long): RouteDelta {
        val db = readableDatabase
        db.beginTransactionNonExclusive()
        try {
            val lastSampleId = db.rawQuery(
                "SELECT COALESCE(MAX(id), 0) FROM location_samples WHERE journey_id=?",
                arrayOf(journeyId.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
            val points = mutableListOf<RoutePoint>()
            db.rawQuery(
                """SELECT latitude,longitude,route_break_before,id FROM location_samples
                   WHERE journey_id=? AND id>? AND validation_status IN ('accepted','imported')
                   ORDER BY id ASC""".trimIndent(),
                arrayOf(journeyId.toString(), afterSampleId.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) points += RoutePoint(
                    cursor.getDouble(0), cursor.getDouble(1), cursor.getInt(2) == 1, cursor.getLong(3)
                )
            }
            db.setTransactionSuccessful()
            return RouteDelta(points, lastSampleId)
        } finally {
            db.endTransaction()
        }
    }

    fun exportSamples(journeyId: Long): List<JourneySample> {
        val samples = mutableListOf<JourneySample>()
        readableDatabase.rawQuery(
            """SELECT latitude,longitude,timestamp_ms,elapsed_realtime_ms,accuracy_m,
                vertical_accuracy_m,altitude_m,speed_mps,bearing_deg,validation_status,rejection_reason,route_break_before,id
               FROM location_samples WHERE journey_id=? ORDER BY id ASC""".trimIndent(),
            arrayOf(journeyId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) samples += JourneySample(
                latitude = cursor.getDouble(0),
                longitude = cursor.getDouble(1),
                timestampMs = cursor.getLong(2),
                elapsedRealtimeMs = cursor.getLong(3),
                accuracyM = if (cursor.isNull(4)) null else cursor.getDouble(4),
                verticalAccuracyM = if (cursor.isNull(5)) null else cursor.getDouble(5),
                altitudeM = if (cursor.isNull(6)) null else cursor.getDouble(6),
                speedMps = if (cursor.isNull(7)) null else cursor.getDouble(7),
                bearingDeg = if (cursor.isNull(8)) null else cursor.getDouble(8),
                validationStatus = cursor.getString(9),
                rejectionReason = if (cursor.isNull(10)) null else cursor.getString(10),
                routeBreakBefore = cursor.getInt(11) == 1,
                sampleId = cursor.getLong(12)
            )
        }
        return samples
    }

    fun renameJourney(journeyId: Long, name: String) {
        writableDatabase.update("journeys", ContentValues().apply { put("name", name.trim().take(80)) },
            "id = ?", arrayOf(journeyId.toString()))
    }

    fun updateNote(journeyId: Long, note: String) {
        writableDatabase.update("journeys", ContentValues().apply { put("note", note.take(2_000)) },
            "id = ?", arrayOf(journeyId.toString()))
    }

    fun deleteAllJourneys() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("location_samples", null, null)
            db.delete("journey_segments", null, null)
            db.delete("journeys", null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteJourney(journeyId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("location_samples", "journey_id=?", arrayOf(journeyId.toString()))
            db.delete("journey_segments", "journey_id=?", arrayOf(journeyId.toString()))
            db.delete("journeys", "id=?", arrayOf(journeyId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val DATABASE_VERSION = 8
        @Volatile private var instance: JourneyDatabase? = null
        fun get(context: Context): JourneyDatabase = instance ?: synchronized(this) {
            instance ?: JourneyDatabase(context.applicationContext).also { instance = it }
        }
    }
}
