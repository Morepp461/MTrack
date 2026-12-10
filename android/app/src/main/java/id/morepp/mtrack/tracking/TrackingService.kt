package id.morepp.mtrack.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import id.morepp.mtrack.MainActivity
import id.morepp.mtrack.data.JourneyDatabase
import java.util.Locale

class TrackingService : Service(), LocationListener {
    private lateinit var locationManager: LocationManager
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var database: JourneyDatabase
    private lateinit var sensorManager: SensorManager
    private var ambientSensorRegistered = false
    private val engine = RustJourneyEngine()
    private lateinit var workerThread: HandlerThread
    private lateinit var handler: Handler
    private var journeyId = -1L
    private var mode = RustJourneyEngine.MODE_WALKING
    private var activeCustomModeName: String? = null
    private var tracking = false
    private var usingFusedProvider = false
    private var fusedCallback: LocationCallback? = null
    private var notificationIntervalMinutes = 1
    private var lastNotificationBucket = 0L
    private var routeBreakBeforeNextSample = false
    private var lastGpsFixElapsedMs = 0L
    private var lastTtsAnnouncementElapsedMs = SystemClock.elapsedRealtime()
    private var tts: TextToSpeech? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val ambientTemperatureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!tracking || mode != RustJourneyEngine.MODE_HIKING ||
                engine.nativeSnapshot()?.getOrNull(0) != 1L ||
                event.sensor.type != Sensor.TYPE_AMBIENT_TEMPERATURE
            ) return
            val temperature = event.values.firstOrNull()?.toDouble() ?: return
            val receivedAtMs = System.currentTimeMillis()
            val sensorAgeMs = ((SystemClock.elapsedRealtimeNanos() - event.timestamp).coerceAtLeast(0L)) / 1_000_000L
            val measuredAtMs = receivedAtMs - sensorAgeMs
            runCatching {
                database.appendAmbientTemperature(journeyId, measuredAtMs, temperature)
            }.onFailure { Log.w(TAG, "Unable to persist ambient temperature sample", it) }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun updateAmbientTemperatureSensor() {
        val journeyIsActivelyMoving = engine.nativeSnapshot()?.getOrNull(0) == 1L
        if (!tracking || mode != RustJourneyEngine.MODE_HIKING || !journeyIsActivelyMoving) {
            if (ambientSensorRegistered) sensorManager.unregisterListener(ambientTemperatureListener)
            ambientSensorRegistered = false
            return
        }
        if (ambientSensorRegistered) return
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) ?: return
        ambientSensorRegistered = sensorManager.registerListener(
            ambientTemperatureListener, sensor, SensorManager.SENSOR_DELAY_NORMAL, handler
        )
    }

    private var lastTtsEvaluationElapsedMs = 0L
    private var requestedIntervalMs = 0L
    private var lastSamplingAdjustmentElapsedMs = 0L

    private val trackingTick = object : Runnable {
        override fun run() {
            if (tracking) {
                val nowElapsed = SystemClock.elapsedRealtime()
                val previousState = TrackingState.read(this@TrackingService)
                val gpsEnabled = isAnyLocationProviderEnabled()
                val nextGpsStatus = gpsStatusForTick(
                    gpsEnabled = gpsEnabled,
                    lastFixElapsedMs = lastGpsFixElapsedMs,
                    nowElapsedMs = nowElapsed,
                    previousStatus = previousState.gpsStatus
                )
                if (nextGpsStatus != previousState.gpsStatus) {
                    TrackingState.setGpsStatus(this@TrackingService, nextGpsStatus)
                }

                // Tick the Rust clock frequently so stale speed clears at its 12-second
                // deadline, independently from notification refresh frequency.
                val values = engine.nativeTick(nowElapsed)
                if (values != null) {
                    val currentJourneyStatus = values.getOrNull(0)?.toInt() ?: previousState.status
                    val journeyStatusChanged = currentJourneyStatus != previousState.status
                    if (previousState.status == 1 && currentJourneyStatus == 3) {
                        routeBreakBeforeNextSample = true
                        try {
                            database.switchSegment(
                                journeyId, "PAUSED_AUTO", mode, activeCustomModeName, System.currentTimeMillis()
                            )
                        } catch (error: Exception) {
                            Log.e(TAG, "Unable to persist auto-pause segment", error)
                            stopForStorageFailure()
                            return
                        }
                    }
                    if (!persistSnapshot(values)) return
                    if (journeyStatusChanged) updateAmbientTemperatureSensor()
                    requestLocationUpdates()

                    if (journeyStatusChanged) {
                        updateNotification(values, gpsUnavailable = nextGpsStatus == GPS_UNAVAILABLE)
                        if (currentJourneyStatus == 3) speakPauseAnnouncement(true)
                    }

                    val totalDurationMs = values.getOrNull(2)?.coerceAtLeast(0L) ?: 0L
                    val notificationBucket = notificationIntervalBucket(totalDurationMs, notificationIntervalMinutes)
                    if (notificationBucket > lastNotificationBucket && notificationBucket >= 1L) {
                        lastNotificationBucket = notificationBucket
                        updateNotification(values, gpsUnavailable = nextGpsStatus == GPS_UNAVAILABLE)
                    }

                    if (nowElapsed - lastTtsEvaluationElapsedMs >= MINUTE_MS) {
                        speakUpdate(values)
                        lastTtsEvaluationElapsedMs = nowElapsed
                    }
                }
                handler.postDelayed(this, TRACKING_TICK_MS)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        workerThread = HandlerThread("MTrackTrackingService").apply { start() }
        handler = Handler(workerThread.looper)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        database = JourneyDatabase.get(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        initializeTts()
        activeService = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val command = intent?.let { Intent(it) } ?: return START_NOT_STICKY
        // Serialize commands with GPS callbacks and keep SQLite/Rust work off the main thread.
        handler.post {
            when (command.action) {
                ACTION_START -> startJourney(command.getIntExtra(EXTRA_MODE, RustJourneyEngine.MODE_WALKING), command.getStringExtra(EXTRA_TITLE).orEmpty(), command.getStringExtra(EXTRA_CUSTOM_MODE).orEmpty())
                ACTION_RECOVER -> recoverJourney(command.getLongExtra(EXTRA_JOURNEY_ID, -1L))
                ACTION_UPDATE_SETTINGS -> updateTrackingSettings()
                ACTION_PAUSE -> pauseJourney()
                ACTION_RESUME -> resumeJourney()
                ACTION_STOP -> stopJourney()
                ACTION_CHANGE_MODE -> changeMode(command.getIntExtra(EXTRA_MODE, mode), command.getStringExtra(EXTRA_CUSTOM_MODE).orEmpty())
            }
        }
        return START_NOT_STICKY
    }

    private fun startJourney(selectedMode: Int, journeyTitle: String, customModeName: String) {
        if (!hasLocationPermission()) {
            stopSelf()
            return
        }
        if (tracking) return

        mode = selectedMode.coerceIn(0, 8)
        activeCustomModeName = customModeName.trim().takeIf { mode == RustJourneyEngine.MODE_OTHER && it.isNotEmpty() }
        startAsForeground(buildNotification(null))
        val result = engine.nativeStart(mode, System.currentTimeMillis(), SystemClock.elapsedRealtime())
        if (result != 0) {
            engine.nativeReset()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        updateTrackingSettings()
        journeyId = try {
            database.createJourney(mode, journeyTitle, customModeName)
        } catch (error: Exception) {
            Log.e(TAG, "Unable to create journey", error)
            val message = if (preferredLocale().language == "en") "Storage unavailable. Free space and try again." else "Penyimpanan tidak tersedia. Kosongkan ruang lalu coba lagi."
            updateNotification(null, warningText = message)
            engine.nativeReset()
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
            return
        }
        routeBreakBeforeNextSample = false
        tracking = true
        updateAmbientTemperatureSensor()
        lastGpsFixElapsedMs = 0L
        lastTtsEvaluationElapsedMs = SystemClock.elapsedRealtime()
        lastTtsAnnouncementElapsedMs = 0L
        TrackingState.setGpsStatus(this, GPS_ACQUIRING)
        engine.nativeSnapshot()?.let {
            if (!persistSnapshot(it)) return
            updateAmbientTemperatureSensor()
            requestLocationUpdates(force = true)
            updateNotification(it)
        } ?: requestLocationUpdates(force = true)
        handler.removeCallbacks(trackingTick)
        handler.postDelayed(trackingTick, TRACKING_TICK_MS)
    }

    private fun recoverJourney(id: Long) {
        if (tracking) return
        if (!hasLocationPermission() || id <= 0) {
            stopSelf()
            return
        }
        val journey = database.journeyById(id)
        if (journey == null || journey.endedAt != null || journey.status !in 1..3) {
            TrackingState.clearActive(this)
            stopSelf()
            return
        }

        startAsForeground(buildNotification(null))
        mode = journey.mode.coerceIn(0, 8)
        activeCustomModeName = journey.customModeName?.takeIf { mode == RustJourneyEngine.MODE_OTHER }
        val restored = engine.nativeRestore(
            mode = mode,
            startEpochMs = journey.startedAt,
            elapsedRealtimeMs = SystemClock.elapsedRealtime(),
            distanceMm = (journey.distanceM * 1_000.0).toLong(),
            totalMs = journey.totalMs,
            movingMs = journey.movingMs,
            stoppedMs = journey.stoppedMs,
            pausedMs = journey.pausedMs,
            maxSpeedMmps = journey.maxSpeedMps?.let { (it * 1_000.0).toLong() } ?: -1L,
            lastLatitude = 0.0,
            lastLongitude = 0.0,
            lastEpochMs = -1L,
            lastElapsedRealtimeMs = -1L,
            accuracyM = -1.0
        )
        if (!restored) {
            engine.nativeReset()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        updateTrackingSettings()
        journeyId = id
        routeBreakBeforeNextSample = true
        tracking = true
        updateAmbientTemperatureSensor()
        lastGpsFixElapsedMs = 0L
        lastTtsEvaluationElapsedMs = SystemClock.elapsedRealtime()
        TrackingState.setGpsStatus(this, GPS_ACQUIRING)
        try {
            database.switchSegment(journeyId, "ACTIVE", mode, activeCustomModeName, System.currentTimeMillis())
        } catch (error: Exception) {
            Log.e(TAG, "Unable to persist recovery segment", error)
            stopForStorageFailure()
            return
        }
        engine.nativeSnapshot()?.let {
            if (!persistSnapshot(it)) return
            updateNotification(it)
        }
        requestLocationUpdates(force = true)
        handler.removeCallbacks(trackingTick)
        handler.postDelayed(trackingTick, TRACKING_TICK_MS)
    }

    private fun pauseJourney() {
        if (!tracking) return
        val pauseEpochMs = System.currentTimeMillis()
        engine.nativePause(pauseEpochMs, SystemClock.elapsedRealtime())
        val snapshot = engine.nativeSnapshot()
        if (snapshot?.getOrNull(0) == 2L) {
            routeBreakBeforeNextSample = true
            try {
                database.switchSegment(journeyId, "PAUSED_MANUAL", mode, activeCustomModeName, pauseEpochMs)
            } catch (error: Exception) {
                Log.e(TAG, "Unable to persist manual-pause segment", error)
                stopForStorageFailure()
                return
            }
        }
        if (snapshot?.getOrNull(0) != 3L) {
            stopLocationUpdates()
            requestedIntervalMs = 0L
            lastSamplingAdjustmentElapsedMs = 0L
        }
        snapshot?.let {
            if (!persistSnapshot(it)) return
            updateAmbientTemperatureSensor()
            if (it[0] == 3L) requestLocationUpdates()
            updateNotification(it)
            if (it[0] == 2L || it[0] == 3L) speakPauseAnnouncement(true)
        }
    }

    private fun resumeJourney() {
        if (!tracking) return
        val resumeEpochMs = System.currentTimeMillis()
        if (!engine.nativeResume(resumeEpochMs, SystemClock.elapsedRealtime())) return
        routeBreakBeforeNextSample = true
        try {
            database.switchSegment(journeyId, "ACTIVE", mode, activeCustomModeName, resumeEpochMs)
        } catch (error: Exception) {
            Log.e(TAG, "Unable to persist resume segment", error)
            stopForStorageFailure()
            return
        }
        engine.nativeSnapshot()?.let {
            if (!persistSnapshot(it)) return
            requestLocationUpdates(force = true)
            updateNotification(it)
            if (it[0] == 1L) speakPauseAnnouncement(false)
        }
    }

    private fun changeMode(nextMode: Int, customModeName: String) {
        if (!tracking) return
        val normalized = nextMode.coerceIn(0, 8)
        if (normalized == mode) return
        val modeChangeEpochMs = System.currentTimeMillis()
        if (engine.nativeChangeMode(normalized, modeChangeEpochMs, SystemClock.elapsedRealtime())) {
            mode = normalized
            updateAmbientTemperatureSensor()
            try {
                val status = engine.nativeSnapshot()?.getOrNull(0)
                val segmentType = when (status) {
                    2L -> "PAUSED_MANUAL"
                    3L -> "PAUSED_AUTO"
                    else -> "ACTIVE"
                }
                database.changeMode(journeyId, mode, customModeName, segmentType, modeChangeEpochMs)
                activeCustomModeName = customModeName.trim().takeIf { mode == RustJourneyEngine.MODE_OTHER && it.isNotEmpty() }
                routeBreakBeforeNextSample = true
            } catch (error: Exception) {
                Log.e(TAG, "Unable to persist transport mode change", error)
                stopForStorageFailure()
                return
            }
            engine.nativeSnapshot()?.let { if (!persistSnapshot(it)) return }
        }
    }

    private fun stopJourney() {
        if (!tracking) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        stopLocationUpdates()
        requestedIntervalMs = 0L
        lastSamplingAdjustmentElapsedMs = 0L
        engine.nativeStop(System.currentTimeMillis(), SystemClock.elapsedRealtime())
        val values = engine.nativeSnapshot()
        if (values != null) {
            try {
                database.finishJourney(journeyId, values)
            } catch (error: Exception) {
                Log.e(TAG, "Unable to finish journey in database", error)
                stopForStorageFailure()
                return
            }
        }
        tracking = false
        handler.removeCallbacks(trackingTick)
        updateAmbientTemperatureSensor()
        releaseTtsFocus()
        tts?.stop()
        engine.nativeReset()
        TrackingState.clearActive(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateTrackingSettings() {
        createNotificationChannel()
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        notificationIntervalMinutes = normalizeNotificationIntervalMinutes(
            prefs.getInt("notification_interval_minutes", 1)
        )
        engine.nativeConfigure(
            prefs.getBoolean("auto_pause_enabled", true),
            prefs.getBoolean("auto_resume_enabled", true),
            prefs.getString("gps_profile", "balanced") == "high_accuracy"
        )
        if (tracking && TrackingState.read(this).status != 2) {
            requestLocationUpdates(force = true)
        }
        engine.nativeSnapshot()?.let {
            lastNotificationBucket = notificationIntervalBucket(it.getOrNull(2)?.coerceAtLeast(0L) ?: 0L, notificationIntervalMinutes)
            updateNotification(it)
        }
    }

    private fun stopForStorageFailure() {
        tracking = false
        handler.removeCallbacks(trackingTick)
        updateAmbientTemperatureSensor()
        stopLocationUpdates()
        requestedIntervalMs = 0L
        lastSamplingAdjustmentElapsedMs = 0L
        TrackingState.markInterrupted(this)
        releaseTtsFocus()
        tts?.stop()
        engine.nativeReset()
        val message = if (preferredLocale().language == "en") {
            "Storage write failed. Tracking stopped. Open MTrack to recover or finish this journey."
        } else {
            "Penyimpanan gagal. Tracking dihentikan. Buka MTrack untuk memulihkan atau mengakhiri perjalanan."
        }
        updateNotification(null, warningText = message)
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private fun isAnyLocationProviderEnabled(): Boolean =
        runCatching {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)

    private fun stopLocationUpdates() {
        fusedCallback?.let { callback ->
            runCatching { fusedLocationClient.removeLocationUpdates(callback) }
        }
        fusedCallback = null
        usingFusedProvider = false
        runCatching { locationManager.removeUpdates(this) }
    }

    private fun requestLegacyGpsUpdates(intervalMs: Long) {
        if (!tracking || !locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            requestedIntervalMs = 0L
            TrackingState.setGpsStatus(this, if (isAnyLocationProviderEnabled()) GPS_ACQUIRING else GPS_UNAVAILABLE)
            return
        }
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                intervalMs,
                0f,
                this,
                handler.looper
            )
            requestedIntervalMs = intervalMs
            lastSamplingAdjustmentElapsedMs = SystemClock.elapsedRealtime()
        } catch (_: SecurityException) {
            requestedIntervalMs = 0L
            TrackingState.setGpsStatus(this, GPS_UNAVAILABLE)
            updateNotification(null, gpsUnavailable = true)
        }
    }

    private fun requestLocationUpdates(force: Boolean = false) {
        if (!hasLocationPermission()) {
            stopLocationUpdates()
            requestedIntervalMs = 0L
            TrackingState.setGpsStatus(this, GPS_UNAVAILABLE)
            updateNotification(null, gpsUnavailable = true)
            return
        }
        if (!isAnyLocationProviderEnabled()) {
            stopLocationUpdates()
            requestedIntervalMs = 0L
            TrackingState.setGpsStatus(this, GPS_UNAVAILABLE)
            updateNotification(null, gpsUnavailable = true)
            return
        }

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val profile = prefs.getString("gps_profile", "balanced") ?: "balanced"
        val state = TrackingState.read(this)
        if (state.status == 2) {
            stopLocationUpdates()
            requestedIntervalMs = 0L
            lastSamplingAdjustmentElapsedMs = 0L
            return
        }
        val interval = GpsSamplingPolicy.intervalMs(profile, state.status, state.currentSpeedMps)
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && interval == requestedIntervalMs) return

        // Avoid repeatedly replacing the provider request when speed jitters near
        // a threshold. Auto-paused state bypasses the cooldown to keep resume quick.
        val samplingCooldownActive = lastSamplingAdjustmentElapsedMs > 0L &&
            nowElapsed - lastSamplingAdjustmentElapsedMs < SAMPLING_ADJUSTMENT_COOLDOWN_MS
        if (!force && state.status != 3 && samplingCooldownActive) return

        stopLocationUpdates()
        val priority = if (profile == "high_accuracy") {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = LocationRequest.Builder(priority, interval)
            .setMinUpdateIntervalMillis((interval / 2).coerceAtLeast(1_000L))
            .setMinUpdateDistanceMeters(0f)
            .setWaitForAccurateLocation(false)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach(::processLocation)
            }
        }
        fusedCallback = callback
        usingFusedProvider = true
        requestedIntervalMs = interval
        lastSamplingAdjustmentElapsedMs = nowElapsed
        try {
            fusedLocationClient.requestLocationUpdates(request, callback, handler.looper)
                .addOnFailureListener {
                    handler.post {
                        if (fusedCallback === callback && tracking) {
                            fusedCallback = null
                            usingFusedProvider = false
                            requestedIntervalMs = 0L
                            requestLegacyGpsUpdates(interval)
                        }
                    }
                }
        } catch (_: SecurityException) {
            fusedCallback = null
            usingFusedProvider = false
            requestedIntervalMs = 0L
            requestLegacyGpsUpdates(interval)
        }
    }

    override fun onLocationChanged(location: Location) {
        if (usingFusedProvider) return
        processLocation(location)
    }

    private fun processLocation(location: Location) {
        if (!tracking) return
        lastGpsFixElapsedMs = SystemClock.elapsedRealtime()
        val gpsStatus = if (location.hasAccuracy() && isGpsAccuracyGood(location.accuracy)) GPS_GOOD else GPS_WEAK
        TrackingState.setGpsStatus(this, gpsStatus)
        val previousStatus = TrackingState.read(this).status
        val values = engine.nativeIngest(
            location.latitude,
            location.longitude,
            location.time,
            location.elapsedRealtimeNanos / 1_000_000L,
            if (location.hasAccuracy()) location.accuracy.toDouble() else -1.0,
            if (location.hasSpeed()) location.speed.toDouble() else -1.0
        ) ?: return

        val snapshot = values.copyOfRange(1, values.size)
        val nextStatus = snapshot.getOrNull(0)?.toInt() ?: previousStatus
        val accepted = values[0] == 1L
        val recordRouteFix = accepted && (previousStatus == 1 || nextStatus == 1)
        if ((previousStatus == 1 && nextStatus == 3) || (previousStatus == 3 && nextStatus == 1)) {
            routeBreakBeforeNextSample = true
            val segmentType = if (nextStatus == 3) "PAUSED_AUTO" else "ACTIVE"
            try {
                database.switchSegment(journeyId, segmentType, mode, activeCustomModeName, location.time)
                updateAmbientTemperatureSensor()
            } catch (error: Exception) {
                Log.e(TAG, "Unable to persist automatic pause/resume segment", error)
                stopForStorageFailure()
                return
            }
        }
        val validCoordinates = location.latitude.isFinite() && location.longitude.isFinite() &&
            location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0
        if (validCoordinates && (!accepted || recordRouteFix)) {
            try {
                database.appendLocation(
                    journeyId, location.latitude, location.longitude, location.time,
                    if (location.hasAccuracy()) location.accuracy else null,
                    if (location.hasAltitude()) location.altitude else null,
                    if (snapshot[6] >= 0L) (snapshot[6].toDouble() / 1_000.0).toFloat() else null,
                    if (location.hasBearing()) location.bearing else null,
                    location.elapsedRealtimeNanos / 1_000_000L,
                    if (Build.VERSION.SDK_INT >= 26 && location.hasVerticalAccuracy()) location.verticalAccuracyMeters else null,
                    validationStatus = if (recordRouteFix) "accepted" else "rejected",
                    rejectionReason = if (recordRouteFix) null else "gps_filter_rejected",
                    snapshotValues = snapshot,
                    routeBreakBefore = recordRouteFix && routeBreakBeforeNextSample
                )
                if (recordRouteFix) routeBreakBeforeNextSample = false
            } catch (error: Exception) {
                Log.e(TAG, "Unable to persist GPS sample and journey snapshot; stopping tracking safely", error)
                stopForStorageFailure()
                return
            }
        }
        val snapshotSavedWithLocation = validCoordinates && (!accepted || recordRouteFix)
        if (!persistSnapshot(snapshot, updateDatabase = !snapshotSavedWithLocation)) return
        requestLocationUpdates()
        if (snapshot[0].toInt() != previousStatus) {
            updateNotification(snapshot)
            if (snapshot[0] == 3L) speakPauseAnnouncement(true)
            if (snapshot[0] == 1L && previousStatus == 3) speakPauseAnnouncement(false)
        }
    }

    override fun onProviderDisabled(provider: String) {
        requestedIntervalMs = 0L
        routeBreakBeforeNextSample = true
        if (tracking && journeyId > 0L) {
            try {
                database.switchSegment(journeyId, "ACTIVE", mode, activeCustomModeName, System.currentTimeMillis())
            } catch (error: Exception) {
                Log.e(TAG, "Unable to persist provider-change segment", error)
                stopForStorageFailure()
                return
            }
        }
        if (isAnyLocationProviderEnabled()) {
            TrackingState.setGpsStatus(this, GPS_ACQUIRING)
            requestLocationUpdates(force = true)
        } else {
            TrackingState.setGpsStatus(this, GPS_UNAVAILABLE)
            updateNotification(null, gpsUnavailable = true)
        }
    }

    override fun onProviderEnabled(provider: String) {
        TrackingState.setGpsStatus(this, GPS_ACQUIRING)
        lastGpsFixElapsedMs = 0L
        routeBreakBeforeNextSample = true
        if (tracking && journeyId > 0L) {
            try {
                database.switchSegment(journeyId, "ACTIVE", mode, activeCustomModeName, System.currentTimeMillis())
            } catch (error: Exception) {
                Log.e(TAG, "Unable to persist provider-change segment", error)
                stopForStorageFailure()
                return
            }
        }
        requestLocationUpdates(force = true)
    }

    @Suppress("DEPRECATION")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit

    private fun persistSnapshot(values: LongArray, updateDatabase: Boolean = true): Boolean {
        if (journeyId <= 0) return false
        return try {
            if (updateDatabase) database.updateSnapshot(journeyId, values)
            TrackingState.write(this, journeyId, mode, values)
            true
        } catch (error: Exception) {
            Log.e(TAG, "Unable to persist journey snapshot", error)
            stopForStorageFailure()
            false
        }
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(values: LongArray?, gpsUnavailable: Boolean = false, warningText: String? = null): Notification {
        val state = values ?: TrackingState.read(this).let {
            longArrayOf(
                it.status.toLong(), (it.distanceM * 1_000).toLong(), it.totalMs, it.movingMs,
                it.stoppedMs, it.pausedMs, it.currentSpeedMps?.let { v -> (v * 1_000).toLong() } ?: -1,
                it.averageSpeedMps?.let { v -> (v * 1_000).toLong() } ?: -1, -1,
                it.maxSpeedMps?.let { v -> (v * 1_000).toLong() } ?: -1, 0, 0
            )
        }
        val status = state.getOrNull(0)?.toInt() ?: 1
        val paused = status == 2 || status == 3
        val preferences = getSharedPreferences(PREFS, MODE_PRIVATE)
        val english = preferences.getString("language", "id") == "en"
        val title = when {
            warningText != null -> if (english) "MTrack · Tracking stopped" else "MTrack · Tracking dihentikan"
            gpsUnavailable -> if (english) "MTrack · GPS unavailable" else "MTrack · GPS tidak tersedia"
            paused -> if (english) "MTrack · Paused" else "MTrack · Dijeda"
            else -> if (english) "MTrack · Tracking" else "MTrack · Melacak perjalanan"
        }
        val statusText = if (paused) {
            if (english) "Journey paused" else "Perjalanan dijeda"
        } else {
            if (english) "Journey active" else "Perjalanan aktif"
        }
        val imperial = preferences.getString("units", "metric") == "imperial"
        val distance = state.getOrElse(1) { 0 } / if (imperial) 1_609_344.0 else 1_000_000.0
        val speedFactor = if (imperial) 2.236936 else 3.6
        val distanceUnit = if (imperial) "mi" else "km"
        val speedUnit = if (imperial) "mph" else "km/h"
        val averageLabel = if (english) "avg" else "rata-rata"
        val speed = state.getOrNull(6)?.takeIf { it >= 0 }?.div(1_000.0)?.times(speedFactor)
        val average = state.getOrNull(7)?.takeIf { it >= 0 }?.div(1_000.0)?.times(speedFactor)
        val body = "${formatDuration(state.getOrElse(2) { 0 })} · ${"%.2f".format(Locale.US, distance)} $distanceUnit" +
            (speed?.let { " · ${"%.1f".format(Locale.US, it)} $speedUnit" } ?: "") +
            (average?.let { " · $averageLabel ${"%.1f".format(Locale.US, it)} $speedUnit" } ?: "") +
            (warningText?.let { " · $it" } ?: "")
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseAction = if (paused) ACTION_RESUME else ACTION_PAUSE
        val pauseLabel = when {
            paused && english -> "Resume"
            paused -> "Lanjutkan"
            english -> "Pause"
            else -> "Jeda"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (warningText != null) body else "$body\n$statusText"))
            .setContentIntent(openIntent)
            .setOngoing(warningText == null)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .apply {
                if (warningText == null) {
                    addAction(0, pauseLabel, servicePendingIntent(pauseAction, 1))
                    addAction(0, if (english) "Stop" else "Akhiri", stopConfirmationPendingIntent())
                }
            }
            .build()
    }

    private fun updateNotification(
        values: LongArray?,
        gpsUnavailable: Boolean = false,
        warningText: String? = null
    ) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(values, gpsUnavailable, warningText))
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this, requestCode, Intent(this, TrackingService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun stopConfirmationPendingIntent(): PendingIntent =
        PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_CONFIRM_STOP, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val english = getSharedPreferences(PREFS, MODE_PRIVATE).getString("language", "id") == "en"
            val channel = NotificationChannel(
                CHANNEL_ID,
                if (english) "Journey tracking" else "Pelacakan perjalanan",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = if (english) "Ongoing MTrack journey status and controls"
                else "Status dan kontrol perjalanan MTrack yang sedang berjalan"
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun initializeTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = preferredLocale()
        }.also { speech ->
            speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) { handler.post { releaseTtsFocus() } }
                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    handler.post { releaseTtsFocus() }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { handler.post { releaseTtsFocus() } }
            })
        }
    }

    private fun speakUpdate(values: LongArray) {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (!prefs.getBoolean("tts_enabled", false) || values[0] != 1L) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val intervalMs = MINUTE_MS
        if (lastTtsAnnouncementElapsedMs > 0L && nowElapsed - lastTtsAnnouncementElapsedMs < intervalMs) return
        val duration = ElapsedDurationSpeechFormatter.format(values[2], english = preferredLocale().language == "en")
        val imperial = false
        val distance = "%.2f".format(Locale.US, values[1] / if (imperial) 1_609_344.0 else 1_000_000.0)
        val speedFactor = if (imperial) 2.236936 else 3.6
        val distanceUnitId = if (imperial) "mil" else "kilometer"
        val speedUnitId = if (imperial) "mil per jam" else "kilometer per jam"
        val distanceUnitEn = if (imperial) "miles" else "kilometers"
        val speedUnitEn = if (imperial) "miles per hour" else "kilometers per hour"
        val speed = values[6].takeIf { it >= 0 }?.div(1_000.0)?.times(speedFactor)
            ?.let { "%.1f".format(Locale.US, it) } ?: "tidak tersedia"
        val average = values[7].takeIf { it >= 0 }?.div(1_000.0)?.times(speedFactor)
            ?.let { "%.1f".format(Locale.US, it) } ?: "tidak tersedia"
        val english = preferredLocale().language == "en"
        val parts = mutableListOf<String>()
        if (prefs.getBoolean("tts_duration", true)) {
            parts += if (english) "Duration $duration" else "Durasi $duration"
        }
        if (prefs.getBoolean("tts_distance", true)) {
            parts += if (english) "Distance $distance $distanceUnitEn" else "Jarak $distance $distanceUnitId"
        }
        if (prefs.getBoolean("tts_current_speed", true)) {
            parts += if (english) "Current speed $speed $speedUnitEn" else "Kecepatan saat ini $speed $speedUnitId"
        }
        if (prefs.getBoolean("tts_average_speed", false)) {
            parts += if (english) "Average speed $average $speedUnitEn" else "Kecepatan rata-rata $average $speedUnitId"
        }
        if (parts.isEmpty()) return
        val speech = tts ?: return
        if (speech.setLanguage(preferredLocale()) < TextToSpeech.LANG_AVAILABLE) return
        if (!requestTtsFocus()) return
        if (speech.speak(parts.joinToString(". "), TextToSpeech.QUEUE_FLUSH, null, "mtrack-minute-update") == TextToSpeech.ERROR) {
            releaseTtsFocus()
            return
        }
        lastTtsAnnouncementElapsedMs = nowElapsed
    }

    private fun speakPauseAnnouncement(paused: Boolean) {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (!prefs.getBoolean("tts_enabled", false) || !prefs.getBoolean("tts_announce_pause", false)) return
        val english = preferredLocale().language == "en"
        val message = when {
            paused && english -> "Journey paused"
            paused -> "Perjalanan dijeda"
            english -> "Journey resumed"
            else -> "Perjalanan dilanjutkan"
        }
        val speech = tts ?: return
        if (speech.setLanguage(preferredLocale()) < TextToSpeech.LANG_AVAILABLE) return
        if (!requestTtsFocus()) return
        if (speech.speak(message, TextToSpeech.QUEUE_FLUSH, null, "mtrack-state-update") == TextToSpeech.ERROR) {
            releaseTtsFocus()
        }
    }

    private fun preferredLocale(): Locale {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        return when (prefs.getString("tts_language", "id")) {
            "en" -> Locale.US
            "id" -> Locale("id", "ID")
            else -> if (prefs.getString("language", "id") == "en") Locale.US else Locale("id", "ID")
        }
    }

    private fun requestTtsFocus(): Boolean {
        val manager = audioManager ?: return false
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener { }
                .build()
            val focusResult = manager.requestAudioFocus(request)
            audioFocusRequest = if (focusResult == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) request else null
            focusResult
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun releaseTtsFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(null)
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        handler.removeCallbacks(trackingTick)
        // Finish cleanup on the same worker that owns the engine and location callbacks.
        handler.post {
            stopLocationUpdates()
            if (ambientSensorRegistered) sensorManager.unregisterListener(ambientTemperatureListener)
            ambientSensorRegistered = false
            if (tracking) {
                TrackingState.markInterrupted(this)
                tracking = false
                engine.nativeReset()
            }
            releaseTtsFocus()
            tts?.stop()
            tts?.shutdown()
            activeService = null
            workerThread.quitSafely()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun formatDuration(ms: Long): String {
        val totalSeconds = ms.coerceAtLeast(0) / 1_000
        return "%02d:%02d:%02d".format(totalSeconds / 3_600, (totalSeconds % 3_600) / 60, totalSeconds % 60)
    }

    companion object {
        @Volatile private var activeService: TrackingService? = null

        fun isServiceRunning(): Boolean = activeService != null

        private const val TAG = "MTrackTrackingService"
        private const val GPS_ACQUIRING = 0
        private const val GPS_GOOD = 1
        private const val GPS_WEAK = 2
        private const val GPS_UNAVAILABLE = 3

        const val ACTION_START = "id.morepp.mtrack.action.START"
        const val ACTION_RECOVER = "id.morepp.mtrack.action.RECOVER"
        const val ACTION_UPDATE_SETTINGS = "id.morepp.mtrack.action.UPDATE_SETTINGS"
        const val ACTION_PAUSE = "id.morepp.mtrack.action.PAUSE"
        const val ACTION_RESUME = "id.morepp.mtrack.action.RESUME"
        const val ACTION_STOP = "id.morepp.mtrack.action.STOP"
        const val ACTION_CHANGE_MODE = "id.morepp.mtrack.action.CHANGE_MODE"
        const val EXTRA_MODE = "mode"
        const val EXTRA_TITLE = "journey_title"
        const val EXTRA_CUSTOM_MODE = "custom_mode_name"
        const val EXTRA_JOURNEY_ID = "journey_id"
        private const val PREFS = "mtrack_tracking"
        private const val CHANNEL_ID = "mtrack_tracking"
        private const val NOTIFICATION_ID = 4101
        private const val MINUTE_MS = 60_000L
        private const val TRACKING_TICK_MS = 1_000L
        private const val SAMPLING_ADJUSTMENT_COOLDOWN_MS = 10_000L
    }
}
