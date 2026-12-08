package id.morepp.mtrack.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class JourneyRecord(
    val id: Long, val name: String, val mode: Int, val startedAt: Long,
    val endedAt: Long?, val status: Int, val distanceM: Double,
    val totalMs: Long, val movingMs: Long, val stoppedMs: Long,
    val pausedMs: Long, val maxSpeedMps: Double?, val note: String
)

data class RoutePoint(val latitude: Double, val longitude: Double)

class JourneyDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context, "mtrack.db", null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE journeys (
            id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, mode INTEGER NOT NULL,
            started_at INTEGER NOT NULL, ended_at INTEGER, status INTEGER NOT NULL,
            distance_m REAL NOT NULL DEFAULT 0, total_ms INTEGER NOT NULL DEFAULT 0,
            moving_ms INTEGER NOT NULL DEFAULT 0, stopped_ms INTEGER NOT NULL DEFAULT 0,
            paused_ms INTEGER NOT NULL DEFAULT 0, max_speed_mps REAL, note TEXT NOT NULL DEFAULT ''
        )""".trimIndent())
        db.execSQL("""CREATE TABLE location_samples (
            id INTEGER PRIMARY KEY AUTOINCREMENT, journey_id INTEGER NOT NULL,
            latitude REAL NOT NULL, longitude REAL NOT NULL, timestamp_ms INTEGER NOT NULL,
            accuracy_m REAL, altitude_m REAL, speed_mps REAL, bearing_deg REAL,
            FOREIGN KEY(journey_id) REFERENCES journeys(id) ON DELETE CASCADE
        )""".trimIndent())
        db.execSQL("CREATE INDEX idx_samples_journey_time ON location_samples(journey_id, timestamp_ms)")
        db.execSQL("""CREATE TABLE journey_segments (
            id INTEGER PRIMARY KEY AUTOINCREMENT, journey_id INTEGER NOT NULL,
            mode INTEGER NOT NULL, started_at INTEGER NOT NULL, ended_at INTEGER,
            FOREIGN KEY(journey_id) REFERENCES journeys(id) ON DELETE CASCADE
        )""".trimIndent())
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive migrations only. Never discard recorded journeys during upgrades.
    }

    fun createJourney(mode: Int): Long {
        val now = System.currentTimeMillis()
        val id = writableDatabase.insertOrThrow("journeys", null, ContentValues().apply {
            put("name", "Journey"); put("mode", mode); put("started_at", now); put("status", 1)
        })
        writableDatabase.insertOrThrow("journey_segments", null, ContentValues().apply {
            put("journey_id", id); put("mode", mode); put("started_at", now)
        })
        return id
    }

    fun changeMode(journeyId: Long, mode: Int) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.execSQL("UPDATE journey_segments SET ended_at = ? WHERE journey_id = ? AND ended_at IS NULL", arrayOf(now, journeyId))
            db.insertOrThrow("journey_segments", null, ContentValues().apply {
                put("journey_id", journeyId); put("mode", mode); put("started_at", now)
            })
            db.update("journeys", ContentValues().apply { put("mode", mode) }, "id = ?", arrayOf(journeyId.toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun appendLocation(
        journeyId: Long, latitude: Double, longitude: Double, timestampMs: Long,
        accuracyM: Float?, altitudeM: Double?, speedMps: Float?, bearingDeg: Float?
    ) {
        writableDatabase.insert("location_samples", null, ContentValues().apply {
            put("journey_id", journeyId); put("latitude", latitude); put("longitude", longitude)
            put("timestamp_ms", timestampMs)
            if (accuracyM != null) put("accuracy_m", accuracyM)
            if (altitudeM != null) put("altitude_m", altitudeM)
            if (speedMps != null) put("speed_mps", speedMps)
            if (bearingDeg != null) put("bearing_deg", bearingDeg)
        })
    }

    fun updateSnapshot(journeyId: Long, values: LongArray) {
        if (values.size < 12) return
        writableDatabase.update("journeys", ContentValues().apply {
            put("status", values[0].toInt()); put("distance_m", values[1] / 1_000.0)
            put("total_ms", values[2]); put("moving_ms", values[3])
            put("stopped_ms", values[4]); put("paused_ms", values[5])
            if (values[9] >= 0) put("max_speed_mps", values[9] / 1_000.0)
        }, "id = ?", arrayOf(journeyId.toString()))
    }

    fun finishJourney(journeyId: Long, values: LongArray?) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val content = ContentValues().apply {
            put("ended_at", now); put("status", 4)
            if (values != null && values.size >= 12) {
                put("distance_m", values[1] / 1_000.0); put("total_ms", values[2])
                put("moving_ms", values[3]); put("stopped_ms", values[4]); put("paused_ms", values[5])
                if (values[9] >= 0) put("max_speed_mps", values[9] / 1_000.0)
            }
        }
        db.update("journeys", content, "id = ?", arrayOf(journeyId.toString()))
        db.execSQL("UPDATE journey_segments SET ended_at = ? WHERE journey_id = ? AND ended_at IS NULL", arrayOf(now, journeyId))
    }

    fun recentJourneys(limit: Int = 100): List<JourneyRecord> {
        val rows = mutableListOf<JourneyRecord>()
        readableDatabase.rawQuery(
            "SELECT id,name,mode,started_at,ended_at,status,distance_m,total_ms,moving_ms,stopped_ms,paused_ms,max_speed_mps,note FROM journeys ORDER BY started_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) rows += JourneyRecord(
                c.getLong(0), c.getString(1), c.getInt(2), c.getLong(3),
                if (c.isNull(4)) null else c.getLong(4), c.getInt(5), c.getDouble(6),
                c.getLong(7), c.getLong(8), c.getLong(9), c.getLong(10),
                if (c.isNull(11)) null else c.getDouble(11), c.getString(12)
            )
        }
        return rows
    }

    fun routePoints(journeyId: Long, limit: Int = 2_000): List<RoutePoint> {
        val points = mutableListOf<RoutePoint>()
        readableDatabase.rawQuery(
            "SELECT latitude,longitude FROM location_samples WHERE journey_id=? ORDER BY timestamp_ms ASC LIMIT ?",
            arrayOf(journeyId.toString(), limit.toString())
        ).use { c -> while (c.moveToNext()) points += RoutePoint(c.getDouble(0), c.getDouble(1)) }
        return points
    }

    fun renameJourney(journeyId: Long, name: String) {
        writableDatabase.update("journeys", ContentValues().apply { put("name", name.trim().take(80)) },
            "id = ?", arrayOf(journeyId.toString()))
    }

    fun updateNote(journeyId: Long, note: String) {
        writableDatabase.update("journeys", ContentValues().apply { put("note", note.take(2_000)) },
            "id = ?", arrayOf(journeyId.toString()))
    }

    fun deleteJourney(journeyId: Long) {
        writableDatabase.delete("location_samples", "journey_id=?", arrayOf(journeyId.toString()))
        writableDatabase.delete("journey_segments", "journey_id=?", arrayOf(journeyId.toString()))
        writableDatabase.delete("journeys", "id=?", arrayOf(journeyId.toString()))
    }

    companion object {
        private const val DATABASE_VERSION = 1
        @Volatile private var instance: JourneyDatabase? = null
        fun get(context: Context): JourneyDatabase = instance ?: synchronized(this) {
            instance ?: JourneyDatabase(context.applicationContext).also { instance = it }
        }
    }
}
