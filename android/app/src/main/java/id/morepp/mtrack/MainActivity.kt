package id.morepp.mtrack

import android.Manifest
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.net.Uri
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.provider.Settings as AndroidSettings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import id.morepp.mtrack.data.JourneyDatabase
import id.morepp.mtrack.data.ImportedRoutePoint
import id.morepp.mtrack.data.RoutePoint
import id.morepp.mtrack.data.downsampleRoutePoints
import id.morepp.mtrack.ui.RouteMapView
import id.morepp.mtrack.export.JourneyExport
import id.morepp.mtrack.export.GpxImporter
import id.morepp.mtrack.export.JourneyReportExporter
import id.morepp.mtrack.widget.MTrackWidgetProvider
import id.morepp.mtrack.widget.MTrackSmallWidgetProvider
import id.morepp.mtrack.tracking.TrackingService
import id.morepp.mtrack.tracking.TrackingState
import id.morepp.mtrack.tracking.TrackingUiState
import id.morepp.mtrack.tracking.MountainMetrics
import id.morepp.mtrack.tracking.MountainElevationSummary
import id.morepp.mtrack.tracking.MountainAltitudeSample
import id.morepp.mtrack.tracking.MountainSegmentRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val confirmStopFromNotification = intent.getBooleanExtra(EXTRA_CONFIRM_STOP, false)
        intent.removeExtra(EXTRA_CONFIRM_STOP)
        setContent { MTrackApp(initialConfirmStop = confirmStopFromNotification) }
    }

    companion object {
        const val EXTRA_CONFIRM_STOP = "id.morepp.mtrack.extra.CONFIRM_STOP"
    }
}

private val Red = Color(0xFFE53935)


@Composable
private fun MTrackApp(initialConfirmStop: Boolean = false) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mtrack_tracking", 0) }
    var ui by remember { mutableStateOf(TrackingState.read(context)) }
    var tab by remember { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(ui.mode) }
    var language by remember { mutableStateOf(prefs.getString("language", "system") ?: "system") }
    var theme by remember { mutableStateOf(prefs.getString("theme", "system") ?: "system") }
    val units = "metric"
    var notificationIntervalMinutes by remember { mutableIntStateOf(prefs.getInt("notification_interval_minutes", 1).let { if (it in listOf(1, 5, 10, 30, 60)) it else 1 }) }
    var tts by remember { mutableStateOf(prefs.getBoolean("tts_enabled", false)) }
    var ttsLanguage by remember { mutableStateOf(prefs.getString("tts_language", "id") ?: "id") }
    var ttsAnnouncePause by remember { mutableStateOf(prefs.getBoolean("tts_announce_pause", false)) }
    var ttsDuration by remember { mutableStateOf(prefs.getBoolean("tts_duration", true)) }
    var ttsDistance by remember { mutableStateOf(prefs.getBoolean("tts_distance", true)) }
    var ttsCurrentSpeed by remember { mutableStateOf(prefs.getBoolean("tts_current_speed", true)) }
    var ttsAverageSpeed by remember { mutableStateOf(prefs.getBoolean("tts_average_speed", false)) }
    var gpsProfile by remember { mutableStateOf(prefs.getString("gps_profile", "balanced") ?: "balanced") }
    var autoPause by remember { mutableStateOf(prefs.getBoolean("auto_pause_enabled", true)) }
    var autoResume by remember { mutableStateOf(prefs.getBoolean("auto_resume_enabled", true)) }
    var confirmStop by remember { mutableStateOf(initialConfirmStop) }
    var recoveryJourney by remember { mutableStateOf<id.morepp.mtrack.data.JourneyRecord?>(null) }
    val db = remember { JourneyDatabase.get(context) }
    val scope = rememberCoroutineScope()

    var pendingJourneyTitle by remember { mutableStateOf("") }
    var pendingCustomMode by remember { mutableStateOf("") }
    val start = {
        ContextCompat.startForegroundService(
            context,
            Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_START)
                .putExtra(TrackingService.EXTRA_MODE, mode)
                .putExtra(TrackingService.EXTRA_TITLE, pendingJourneyTitle)
                .putExtra(TrackingService.EXTRA_CUSTOM_MODE, pendingCustomMode)
        )
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(context, tr("Izin notifikasi ditolak. Kontrol tracking mungkin tidak muncul di panel notifikasi.", "Notification permission was denied. Tracking controls may not appear in the notification shade.", language), Toast.LENGTH_LONG).show()
        }
        start()
    }
    val locationPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val preciseGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (preciseGranted) {
            val notificationGranted = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (Build.VERSION.SDK_INT >= 33 && !notificationGranted) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                start()
            }
        } else {
            Toast.makeText(context, tr("Izin lokasi presisi diperlukan untuk merekam rute GPS.", "Precise location permission is required to record GPS routes.", language), Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(Unit) {
        suspend fun checkInterruptedJourney() {
            val active = withContext(Dispatchers.IO) { db.activeJourney() }
            val saved = TrackingState.read(context)
            if (active != null && (!TrackingService.isServiceRunning() || TrackingState.isInterrupted(context) || saved.journeyId != active.id)) {
                recoveryJourney = active
            }
        }
        checkInterruptedJourney()
        var recoveryCheckCounter = 0
        while (true) {
            ui = TrackingState.read(context)
            if (recoveryJourney == null && recoveryCheckCounter++ % 5 == 0) checkInterruptedJourney()
            delay(1_000)
        }
    }
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }

    MaterialTheme(colorScheme = if (dark) MTrackDarkColorScheme else MTrackLightColorScheme, typography = MTrackTypography, shapes = MTrackShapes) {
        Scaffold(
            bottomBar = {
                GlassNavigationPanel(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    cornerShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val navLabels = listOf(tr("Beranda", "Home", language), tr("Riwayat", "History", language), tr("Statistik", "Statistics", language), tr("Pengaturan", "Settings", language))
                        navLabels.forEachIndexed { index, label ->
                            Column(
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                                    .clickable { tab = index }.padding(vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier.width(76.dp).height(42.dp).clip(RoundedCornerShape(24.dp))
                                        .background(if (tab == index) Color(0xFF494458) else Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (index) {
                                        0 -> Icon(Icons.Default.MyLocation, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(25.dp))
                                        1 -> Icon(Icons.Default.History, contentDescription = label, tint = if (tab == index) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(25.dp))
                                        2 -> Icon(Icons.Default.BarChart, contentDescription = label, tint = if (tab == index) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(25.dp))
                                        else -> Icon(Icons.Default.Settings, contentDescription = label, tint = if (tab == index) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(25.dp))
                                    }
                                }
                                Text(label, color = if (tab == index) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    1 -> HistoryScreen(db, language, units, ui.journeyId)
                    2 -> StatisticsScreen(db, language, units)
                    3 -> SettingsScreen(
                        language = language,
                        theme = theme,
                        notificationIntervalMinutes = notificationIntervalMinutes,
                        tts = tts,
                        ttsLanguage = ttsLanguage,
                        ttsAnnouncePause = ttsAnnouncePause,
                        ttsDuration = ttsDuration,
                        ttsDistance = ttsDistance,
                        ttsCurrentSpeed = ttsCurrentSpeed,
                        ttsAverageSpeed = ttsAverageSpeed,
                        gpsProfile = gpsProfile,
                        autoPause = autoPause,
                        autoResume = autoResume,
                        onLanguage = { value ->
                            language = value
                            prefs.edit().putString("language", value).apply()
                            if (ui.status in 1..3) context.startService(
                                Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_UPDATE_SETTINGS)
                            )
                        },
                        onTheme = { value ->
                            theme = value
                            prefs.edit().putString("theme", value).apply()
                        },
                        onNotificationIntervalChange = { value ->
                            notificationIntervalMinutes = value
                            prefs.edit().putInt("notification_interval_minutes", value).apply()
                            if (ui.status in 1..3) context.startService(
                                Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_UPDATE_SETTINGS)
                            )
                        },
                        onDeleteAllData = {
                            scope.launch {
                                if (ui.status in 1..3) {
                                    Toast.makeText(context, tr("Selesaikan perjalanan aktif sebelum menghapus semua data.", "Finish the active journey before deleting all data.", language), Toast.LENGTH_LONG).show()
                                } else {
                                    withContext(Dispatchers.IO) { db.deleteAllJourneys() }
                                    MTrackWidgetProvider.updateAll(context)
                                    MTrackSmallWidgetProvider.updateAll(context)
                                    Toast.makeText(context, tr("Semua data perjalanan telah dihapus.", "All journey data has been deleted.", language), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onTts = { value ->
                            tts = value
                            prefs.edit().putBoolean("tts_enabled", value).apply()
                        },
                        onTtsLanguage = { value ->
                            ttsLanguage = value
                            prefs.edit().putString("tts_language", value).apply()
                        },
                        onTtsAnnouncePause = { value ->
                            ttsAnnouncePause = value
                            prefs.edit().putBoolean("tts_announce_pause", value).apply()
                        },
                        onTtsDuration = { value ->
                            ttsDuration = value
                            prefs.edit().putBoolean("tts_duration", value).apply()
                        },
                        onTtsDistance = { value ->
                            ttsDistance = value
                            prefs.edit().putBoolean("tts_distance", value).apply()
                        },
                        onTtsCurrentSpeed = { value ->
                            ttsCurrentSpeed = value
                            prefs.edit().putBoolean("tts_current_speed", value).apply()
                        },
                        onTtsAverageSpeed = { value ->
                            ttsAverageSpeed = value
                            prefs.edit().putBoolean("tts_average_speed", value).apply()
                        },
                        onGpsProfile = { value ->
                            gpsProfile = value
                            prefs.edit().putString("gps_profile", value).apply()
                            if (ui.status in 1..3) context.startService(
                                Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_UPDATE_SETTINGS)
                            )
                        },
                        onAutoPause = { value ->
                            autoPause = value
                            prefs.edit().putBoolean("auto_pause_enabled", value).apply()
                            if (ui.status in 1..3) context.startService(
                                Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_UPDATE_SETTINGS)
                            )
                        },
                        onAutoResume = { value ->
                            autoResume = value
                            prefs.edit().putBoolean("auto_resume_enabled", value).apply()
                            if (ui.status in 1..3) context.startService(
                                Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_UPDATE_SETTINGS)
                            )
                        }
                    )
                    else -> HomeScreen(
                        ui, mode, language, db, units,
                        onMode = { next, customName ->
                            mode = next
                            pendingCustomMode = customName
                            if (ui.status in 1..3) {
                                context.startService(Intent(context, TrackingService::class.java)
                                    .setAction(TrackingService.ACTION_CHANGE_MODE)
                                    .putExtra(TrackingService.EXTRA_MODE, next)
                                    .putExtra(TrackingService.EXTRA_CUSTOM_MODE, customName))
                            }
                        },
                        onStart = { title, customName ->
                            pendingJourneyTitle = title
                            pendingCustomMode = customName
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val notificationGranted = Build.VERSION.SDK_INT < 33 ||
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                            when {
                                !fine -> locationPermissions.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                                Build.VERSION.SDK_INT >= 33 && !notificationGranted ->
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else -> start()
                            }
                        },
                        onPause = { context.startService(Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_PAUSE)) },
                        onResume = { context.startService(Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_RESUME)) },
                        onStop = { confirmStop = true }
                    )
                }
            }
        }
        recoveryJourney?.let { journey ->
            AlertDialog(
                onDismissRequest = { },
                title = { Text(tr("Perjalanan terputus", "Interrupted journey", language)) },
                text = {
                    Text(
                        tr(
                            "MTrack menemukan perjalanan yang terhenti saat aplikasi atau perangkat tidak berjalan. Waktu selama terputus tidak akan dihitung. Kamu bisa memulihkan perjalanan dalam keadaan jeda, menyelesaikannya, atau menghapusnya.",
                            "MTrack found a journey interrupted while the app or device was not running. Time during the interruption will not be counted. You can recover it paused, finish it, or discard it.",
                            language
                        )
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        ContextCompat.startForegroundService(
                            context,
                            Intent(context, TrackingService::class.java)
                                .setAction(TrackingService.ACTION_RECOVER)
                                .putExtra(TrackingService.EXTRA_JOURNEY_ID, journey.id)
                        )
                        recoveryJourney = null
                    }) { Text(tr("Pulihkan", "Recover", language)) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { db.finishJourney(journey.id, null) }
                                TrackingState.clearActive(context)
                                recoveryJourney = null
                                ui = TrackingState.read(context)
                            }
                        }) { Text(tr("Selesaikan", "Finish", language)) }
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { db.deleteJourney(journey.id) }
                                TrackingState.clearActive(context)
                                recoveryJourney = null
                                ui = TrackingState.read(context)
                            }
                        }) { Text(tr("Hapus", "Discard", language)) }
                    }
                }
            )
        }
        if (confirmStop) AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(tr("Akhiri perjalanan?", "Finish journey?", language)) },
            text = { Text(tr("Perjalanan akan disimpan ke riwayat.", "This journey will be saved to history.", language)) },
            confirmButton = {
                Button(onClick = {
                    context.startService(Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_STOP))
                    confirmStop = false
                }) { Text(tr("Akhiri", "Finish", language)) }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text(tr("Batal", "Cancel", language)) } }
        )
    }
}

@Composable
private fun MountainHistorySummaryPanel(
    summary: MountainElevationSummary,
    temperature: id.morepp.mtrack.data.AmbientTemperatureRecord?,
    language: String,
    units: String
) {
    val temperatureAgeMs = temperature?.let { System.currentTimeMillis() - it.timestampMs }
    val fresh = temperatureAgeMs != null && temperatureAgeMs in -5 * 60_000L..30 * 60_000L
    GlassPanel(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("RINGKASAN PENDAKIAN", "HIKING SUMMARY", language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MountainValue(tr("Ketinggian akhir", "Final altitude", language), mountainHeightText(summary.filteredAltitudeMeters, units), Modifier.weight(1f))
                MountainValue(tr("Minimum", "Minimum", language), mountainHeightText(summary.minimumAltitudeMeters, units), Modifier.weight(1f))
                MountainValue(tr("Maksimum", "Maximum", language), mountainHeightText(summary.maximumAltitudeMeters, units), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MountainValue(tr("Tanjakan", "Ascent", language), if (summary.validSampleCount > 0) mountainHeightText(summary.gainMeters, units) else "—", Modifier.weight(1f))
                MountainValue(tr("Turunan", "Descent", language), if (summary.validSampleCount > 0) mountainHeightText(summary.lossMeters, units) else "—", Modifier.weight(1f))
                MountainValue(tr("Laju vertikal", "Vertical speed", language), mountainVerticalSpeedText(summary.verticalSpeedMetersPerHour, units), Modifier.weight(1f))
            }
            val temperatureText = when {
                temperature == null -> tr("Tidak tersedia", "Unavailable", language)
                !fresh -> formatMountainTemperature(temperature.temperatureCelsius, units) + " · " + tr("Kedaluwarsa", "Stale", language)
                else -> formatMountainTemperature(temperature.temperatureCelsius, units)
            }
            DetailRow(tr("Suhu ambien", "Ambient temperature", language), temperatureText)
            DetailRow(
                tr("Sumber suhu", "Temperature source", language),
                if (temperature == null) "—" else tr("Sensor suhu ambient ponsel", "Phone ambient-temperature sensor", language)
            )
            if (temperature != null) {
                DetailRow(
                    tr("Diperbarui", "Updated", language),
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(temperature.timestampMs))
                )
            }
        }
    }
}

@Composable
private fun MountainTelemetryPanel(
    summary: MountainElevationSummary,
    temperature: id.morepp.mtrack.data.AmbientTemperatureRecord?,
    latestFix: id.morepp.mtrack.data.JourneySample?,
    language: String,
    units: String
) {
    val now = System.currentTimeMillis()
    val temperatureAge = temperature?.let { now - it.timestampMs }
    val temperatureFresh = temperatureAge != null && temperatureAge in -5 * 60_000L..30 * 60_000L
    val temperatureText = when {
        temperature == null -> tr("Tidak tersedia", "Unavailable", language)
        !temperatureFresh -> formatMountainTemperature(temperature.temperatureCelsius, units) + " · " + tr("Kedaluwarsa", "Stale", language)
        else -> formatMountainTemperature(temperature.temperatureCelsius, units)
    }

    GlassPanel(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("TELEMETRI PENDAKIAN", "MOUNTAIN TELEMETRY", language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MountainValue(tr("Ketinggian", "Altitude", language), mountainHeightText(summary.filteredAltitudeMeters, units), Modifier.weight(1f))
                MountainValue(tr("Minimum", "Minimum", language), mountainHeightText(summary.minimumAltitudeMeters, units), Modifier.weight(1f))
                MountainValue(tr("Maksimum", "Maximum", language), mountainHeightText(summary.maximumAltitudeMeters, units), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MountainValue(tr("Total tanjakan", "Elevation gain", language), if (summary.validSampleCount > 0) mountainHeightText(summary.gainMeters, units) else "—", Modifier.weight(1f))
                MountainValue(tr("Total turunan", "Elevation loss", language), if (summary.validSampleCount > 0) mountainHeightText(summary.lossMeters, units) else "—", Modifier.weight(1f))
                MountainValue(tr("Laju vertikal", "Vertical speed", language), mountainVerticalSpeedText(summary.verticalSpeedMetersPerHour, units), Modifier.weight(1f))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("SUHU AMBIEN", "AMBIENT TEMPERATURE", language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(temperatureText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        when {
                            temperature == null -> tr("Sensor ambient tidak tersedia", "Ambient sensor unavailable", language)
                            !temperatureFresh -> tr("Pembacaan terakhir lebih dari 30 menit", "Last reading is older than 30 minutes", language)
                            else -> tr("Sensor suhu ambient ponsel", "Phone ambient-temperature sensor", language)
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (temperature != null) {
                        Text(
                            tr("Diperbarui ", "Updated ", language) +
                                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(temperature.timestampMs)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                MountainCompassIndicator(language)
            }
            Text(
                latestFix?.let { "%.5f, %.5f".format(Locale.US, it.latitude, it.longitude) }
                    ?: tr("Koordinat tidak tersedia", "Coordinates unavailable", language),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                tr("Ketinggian memakai filter akurasi vertikal. Kompas hanya informasi arah, bukan alat navigasi.", "Altitude uses vertical-accuracy filtering. The compass is informational, not a navigation instrument.", language),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun mountainHeightText(meters: Double?, units: String): String = meters?.let {
    if (units == "imperial") "${(it * 3.28084).roundToInt()} ft" else "${it.roundToInt()} m"
} ?: "—"

private fun mountainVerticalSpeedText(metersPerHour: Double?, units: String): String = metersPerHour?.let {
    if (units == "imperial") "${(it * 3.28084).roundToInt()} ft/h" else "${it.roundToInt()} m/h"
} ?: "—"

private fun formatMountainTemperature(celsius: Double, units: String): String =
    if (units == "imperial") String.format(Locale.US, "%.1f °F", celsius * 9.0 / 5.0 + 32.0)
    else String.format(Locale.US, "%.1f °C", celsius)

@Composable
private fun MountainValue(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun MountainCompassIndicator(language: String) {
    val context = LocalContext.current
    var heading by remember { mutableStateOf<Double?>(null) }
    DisposableEffect(context) {
        val manager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensor == null) {
            heading = null
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) {
                        heading = null
                        return
                    }
                    val rotation = FloatArray(9)
                    val orientation = FloatArray(3)
                    SensorManager.getRotationMatrixFromVector(rotation, event.values)
                    SensorManager.getOrientation(rotation, orientation)
                    heading = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0)
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                    if (accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) heading = null
                }
            }
            val registered = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            if (!registered) heading = null
            onDispose { manager.unregisterListener(listener) }
        }
    }
    val value = heading?.let { degrees ->
        val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        directions[((degrees + 22.5) / 45.0).toInt() % 8] + " " + degrees.roundToInt() + "°"
    } ?: tr("Tidak tersedia", "Unavailable", language)
    Column(horizontalAlignment = Alignment.End) {
        Text(tr("KOMPAS", "COMPASS", language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun HomeScreen(
    ui: TrackingUiState, mode: Int, language: String, db: JourneyDatabase, units: String,
    onMode: (Int, String) -> Unit, onStart: (String, String) -> Unit, onPause: () -> Unit,
    onResume: () -> Unit, onStop: () -> Unit
) {
    var journeyTitle by remember { mutableStateOf("") }
    var customModeName by remember { mutableStateOf("") }
    var activeCustomModeName by remember { mutableStateOf("") }
    var showSwitchModeDialog by remember { mutableStateOf(false) }
    var nextMode by remember { mutableIntStateOf(mode) }
    var nextCustomModeName by remember { mutableStateOf("") }
    val points = remember { mutableStateListOf<RoutePoint>() }
    var loadedJourneyId by remember { mutableLongStateOf(-1L) }
    var lastLoadedSampleId by remember { mutableLongStateOf(0L) }

    LaunchedEffect(ui.journeyId, ui.totalMs / 1_000L) {
        when {
            ui.journeyId <= 0 -> {
                points.clear()
                loadedJourneyId = -1L
                lastLoadedSampleId = 0L
            }
            loadedJourneyId != ui.journeyId -> {
                val routeDelta = withContext(Dispatchers.IO) { db.routeDelta(ui.journeyId, 0L) }
                points.clear()
                points.addAll(downsampleRoutePoints(routeDelta.points, 2_000))
                loadedJourneyId = ui.journeyId
                lastLoadedSampleId = routeDelta.lastSampleId
            }
            else -> {
                val routeDelta = withContext(Dispatchers.IO) { db.routeDelta(ui.journeyId, lastLoadedSampleId) }
                if (routeDelta.points.isNotEmpty()) {
                    points.addAll(routeDelta.points)
                    if (points.size > 2_000) {
                        val compact = downsampleRoutePoints(points, 2_000)
                        points.clear()
                        points.addAll(compact)
                    }
                }
                lastLoadedSampleId = routeDelta.lastSampleId
            }
        }
    }

    var mountainElevation by remember {
        mutableStateOf(MountainElevationSummary(null, null, null, 0.0, 0.0, null))
    }
    var ambientTemperature by remember {
        mutableStateOf<id.morepp.mtrack.data.AmbientTemperatureRecord?>(null)
    }
    var latestMountainFix by remember {
        mutableStateOf<id.morepp.mtrack.data.JourneySample?>(null)
    }
    LaunchedEffect(ui.journeyId, mode, ui.totalMs / 5_000L) {
        if (ui.journeyId > 0L && mode == 8) {
            val result = withContext(Dispatchers.IO) {
                val samples = db.mountainAltitudeSamples(ui.journeyId).map {
                    MountainAltitudeSample(it.timestampMs, it.altitudeM, it.verticalAccuracyM)
                }
                val hikingSegments = db.journeySegments(ui.journeyId)
                    .filter { it.mode == 8 && it.segmentType == "ACTIVE" }
                    .map { MountainSegmentRange(it.startedAt, it.endedAt) }
                val hikingSamples = MountainMetrics.samplesWithinHikingSegments(samples, hikingSegments)
                val temperature = db.latestAmbientTemperature(ui.journeyId)
                val latestFix = db.latestSample(ui.journeyId)
                Triple(MountainMetrics.summarize(hikingSamples), temperature, latestFix)
            }
            mountainElevation = result.first
            ambientTemperature = result.second
            latestMountainFix = result.third
        } else {
            mountainElevation = MountainElevationSummary(null, null, null, 0.0, 0.0, null)
            ambientTemperature = null
            latestMountainFix = null
        }
    }

    val idle = ui.status == 0 || ui.status == 4
    LaunchedEffect(ui.journeyId, ui.mode) {
        activeCustomModeName = if (ui.journeyId > 0 && ui.mode == 7) {
            withContext(Dispatchers.IO) { db.journeyById(ui.journeyId)?.customModeName.orEmpty() }
        } else ""
    }

    Column(
        Modifier
            .widthIn(max = 680.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (idle) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "MTrack",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    tr("Siap Merekam", "Ready to record", language),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            GlassPanel(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        tr("Pilih Moda Transportasi", "Choose Transport Mode", language),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    for (row in 0..2) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (column in 0..3) {
                                val position = row * 4 + column
                                if (position < transportModeSelectionOrder.size) {
                                    val index = transportModeSelectionOrder[position]
                                    val selected = mode == index
                                    val icon = transportModeIcon(index)
                                    val shape = RoundedCornerShape(14.dp)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(58.dp)
                                            .clip(shape)
                                            .clickable { onMode(index, if (index == 7) customModeName else "") },
                                        shape = shape,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        border = BorderStroke(
                                            if (selected) 1.5.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                icon,
                                                contentDescription = modeName(index, language),
                                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                modeName(index, language),
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).height(58.dp))
                                }
                            }
                        }
                        if (row < 2) Spacer(Modifier.height(8.dp))
                    }

                    if (mode == 7) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = customModeName,
                            onValueChange = { customModeName = it.take(50) },
                            label = { Text(tr("Nama moda kustom", "Custom mode name", language)) },
                            placeholder = { Text(tr("Contoh: Skuter, Perahu", "e.g. Scooter, Boat", language)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = journeyTitle,
                        onValueChange = { journeyTitle = it.take(80) },
                        label = { Text(tr("Judul Perjalanan (Opsional)", "Journey Name (Optional)", language)) },
                        placeholder = { Text(tr("Misalnya: Rumah ke Kantor", "e.g. Home to Office", language)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        tr(
                            "Anda dapat mengganti moda transportasi kapan saja tanpa menghentikan tracking.",
                            "You can change transport mode at any time without stopping tracking.",
                            language
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = {
                    onStart(journeyTitle.trim(), customModeName.trim())
                    journeyTitle = ""
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    tr("Mulai Perjalanan", "Start Journey", language),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            val activeModeLabel = if (mode == 7 && activeCustomModeName.isNotBlank()) {
                activeCustomModeName
            } else {
                modeName(mode, language)
            }
            val gpsColor = when (ui.gpsStatus) {
                1 -> Color(0xFF22C55E)
                2 -> Color(0xFFF59E0B)
                3 -> Color(0xFFEF4444)
                else -> Color(0xFFF59E0B)
            }
            val gpsIcon = when (ui.gpsStatus) {
                1 -> Icons.Default.GpsFixed
                3 -> Icons.Default.GpsOff
                else -> Icons.Default.GpsNotFixed
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = statusColor(ui.status).copy(alpha = 0.18f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = transportModeIcon(mode),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "$activeModeLabel • ${statusLabel(ui.status, language)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    color = gpsColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, gpsColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Box(Modifier.size(7.dp).background(gpsColor, CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Icon(gpsIcon, contentDescription = null, tint = gpsColor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            gpsStatusLabel(ui.gpsStatus, language),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = gpsColor
                        )
                    }
                }
            }

            if (ui.gpsStatus == 2) {
                Surface(
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                        Text(
                            tr("Sinyal GPS lemah. Akurasi jarak dan kecepatan dapat berkurang.", "GPS signal is weak. Distance and speed accuracy may be reduced.", language),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            GlassPanel(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        tr("TOTAL DURASI", "TOTAL DURATION", language),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        formatDuration(ui.totalMs),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 48.sp,
                            fontFamily = MTrackTypography.displayLarge.fontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                tr("Jarak", "Distance", language),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                distanceText(ui.distanceM, units),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = MTrackTypography.displayLarge.fontFamily,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                nextMode = mode
                                nextCustomModeName = activeCustomModeName
                                showSwitchModeDialog = true
                            },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Ganti Moda", "Switch Mode", language))
                        }
                    }
                }
            }

            val currentSpeedParts = ui.currentSpeedMps?.let { speedText(it, units).split(" ", limit = 2) }
            val averageSpeedParts = ui.averageSpeedMovingMps?.let { speedText(it, units).split(" ", limit = 2) }
            val maximumSpeedParts = ui.maxSpeedMps?.let { speedText(it, units).split(" ", limit = 2) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Metric(
                    tr("Kecepatan saat ini", "Current speed", language),
                    currentSpeedParts?.getOrNull(0) ?: "—",
                    Modifier.weight(1f),
                    highlight = true,
                    unit = currentSpeedParts?.getOrNull(1)
                )
                Metric(
                    tr("Rata-rata bergerak", "Moving average", language),
                    averageSpeedParts?.getOrNull(0) ?: "—",
                    Modifier.weight(1f),
                    unit = averageSpeedParts?.getOrNull(1)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Metric(
                    tr("Maksimum", "Maximum", language),
                    maximumSpeedParts?.getOrNull(0) ?: "—",
                    Modifier.weight(1f),
                    unit = maximumSpeedParts?.getOrNull(1)
                )
                Metric(
                    tr("Bergerak", "Moving", language),
                    formatDuration(ui.movingMs),
                    Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Metric(
                    tr("Berhenti", "Stopped", language),
                    formatDuration(ui.stoppedMs),
                    Modifier.weight(1f)
                )
                Metric(
                    tr("Jeda", "Paused", language),
                    formatDuration(ui.pausedMs),
                    Modifier.weight(1f)
                )
            }

            if (mode == 8) {
                MountainTelemetryPanel(mountainElevation, ambientTemperature, latestMountainFix, language, units)
            }

            LiveMap(
                points,
                ui.status == 1,
                language,
                Modifier.fillMaxWidth().height(230.dp)
            )

            val isPaused = ui.status == 2 || ui.status == 3
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalButton(
                    onClick = { if (isPaused) onResume() else onPause() },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tr(if (isPaused) "Lanjutkan" else "Jeda", if (isPaused) "Resume" else "Pause", language),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Button(
                    onClick = onStop,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tr("Selesai", "Stop", language),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showSwitchModeDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchModeDialog = false },
            title = { Text(tr("Ganti Moda Transportasi", "Change Transport Mode", language)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in 0..2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            for (column in 0..3) {
                                val position = row * 4 + column
                                if (position < transportModeSelectionOrder.size) {
                                    val index = transportModeSelectionOrder[position]
                                    val selected = nextMode == index
                                    val icon = transportModeIcon(index)
                                    val shape = RoundedCornerShape(12.dp)
                                    Surface(
                                        modifier = Modifier.weight(1f).height(62.dp).clickable {
                                            nextMode = index
                                            if (index != 7) nextCustomModeName = ""
                                        },
                                        shape = shape,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                icon,
                                                contentDescription = modeName(index, language),
                                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                modeName(index, language),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).height(62.dp))
                                }
                            }
                        }
                    }
                    if (nextMode == 7) {
                        OutlinedTextField(
                            value = nextCustomModeName,
                            onValueChange = { nextCustomModeName = it.take(50) },
                            label = { Text(tr("Nama moda kustom", "Custom mode name", language)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMode(nextMode, if (nextMode == 7) nextCustomModeName.trim() else "")
                        activeCustomModeName = if (nextMode == 7) nextCustomModeName.trim() else ""
                        showSwitchModeDialog = false
                    }
                ) { Text(tr("Simpan", "Save", language)) }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchModeDialog = false }) {
                    Text(tr("Batal", "Cancel", language))
                }
            }
        )
    }
}

@Composable
private fun GlassPanel(
    modifier: Modifier = Modifier,
    accentBorder: Boolean = false,
    cornerShape: RoundedCornerShape = RoundedCornerShape(22.dp),
    content: @Composable () -> Unit
) {
    val dark = MaterialTheme.colorScheme.background == MTrackDarkColorScheme.background
    val shape = cornerShape
    val glassBrush = if (dark) {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                MaterialTheme.colorScheme.surface.copy(alpha = 0.64f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
                MaterialTheme.colorScheme.surface.copy(alpha = 0.74f)
            )
        )
    }
    val edge = when {
        accentBorder -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        dark -> Color.White.copy(alpha = 0.30f)
        else -> Color.White.copy(alpha = 0.82f)
    }
    Box(
        modifier = modifier
            .shadow(elevation = 16.dp, shape = shape, clip = false)
            .clip(shape)
            .background(glassBrush)
            .border(1.1.dp, edge, shape)
    ) {
        // Match the original static specular treatment without real-time backdrop blur.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (dark) 0.18f else 0.42f),
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.68f),
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent
                        )
                    )
                )
        )
        content()
    }
}

@Composable
private fun GlassNavigationPanel(
    modifier: Modifier = Modifier,
    cornerShape: RoundedCornerShape,
    content: @Composable () -> Unit
) {
    val dark = MaterialTheme.colorScheme.background == MTrackDarkColorScheme.background
    val shape = cornerShape
    val glassBrush = Brush.verticalGradient(
        colors = if (dark) {
            listOf(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
            )
        } else {
            listOf(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f)
            )
        }
    )
    Box(
        modifier = modifier
            .shadow(20.dp, shape, clip = false)
            .clip(shape)
            .background(glassBrush)
            .border(
                BorderStroke(1.dp, Color.White.copy(alpha = if (dark) 0.28f else 0.72f)),
                shape
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.72f),
                            Color.Transparent
                        )
                    )
                )
        )
        content()
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            modifier = Modifier.weight(0.9f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            modifier = Modifier.weight(1.1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun DetailChart(
    title: String,
    values: List<Double>,
    unit: String,
    language: String,
    lineColor: Color = Red,
    breakBeforeIndices: Set<Int> = emptySet()
) {
    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                if (values.size >= 2) {
                    Text(
                        "%.1f – %.1f %s".format(Locale.US, values.minOrNull() ?: 0.0, values.maxOrNull() ?: 0.0, unit),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (values.size < 2) {
                Box(
                    Modifier.fillMaxWidth().height(116.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tr("Data belum cukup untuk grafik.", "Not enough data for a graph.", language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                MiniLineGraph(values, breakBeforeIndices, lineColor)
            }
        }
    }
}

@Composable
private fun CompareRow(
    label: String,
    firstValue: String,
    secondValue: String,
    firstHighlighted: Boolean,
    secondHighlighted: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                firstValue,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MTrackTypography.displayLarge.fontFamily
                ),
                fontWeight = FontWeight.SemiBold,
                color = if (firstHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                secondValue,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = MTrackTypography.displayLarge.fontFamily
                ),
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                color = if (secondHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun Metric(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    unit: String? = null
) {
    GlassPanel(modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    value,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = MTrackTypography.displayLarge.fontFamily
                    ),
                    fontWeight = FontWeight.Bold,
                    color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!unit.isNullOrBlank()) {
                    Text(
                        unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveMap(
    points: List<RoutePoint>,
    followLatest: Boolean,
    language: String,
    modifier: Modifier = Modifier
) {
    RouteMapView(
        points = points,
        isLiveTracking = followLatest,
        language = language,
        modifier = modifier
    )
}

@Composable
private fun RoutePreview(points: List<RoutePoint>, modifier: Modifier = Modifier) {
    Canvas(modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))) {
        for (i in 1..4) {
            val x = size.width * i / 5
            val y = size.height * i / 5
            drawLine(Color.Gray.copy(alpha = 0.2f), Offset(x, 0f), Offset(x, size.height), 1f)
            drawLine(Color.Gray.copy(alpha = 0.2f), Offset(0f, y), Offset(size.width, y), 1f)
        }
        if (points.size < 2) return@Canvas
        val minLat = points.minOf { it.latitude }; val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }; val maxLon = points.maxOf { it.longitude }
        val latRange = (maxLat - minLat).coerceAtLeast(0.00001)
        val lonRange = (maxLon - minLon).coerceAtLeast(0.00001)
        val margin = 16f
        val path = Path()
        points.forEachIndexed { index, point ->
            val x = margin + ((point.longitude - minLon) / lonRange).toFloat() * (size.width - margin * 2)
            val y = size.height - margin - ((point.latitude - minLat) / latRange).toFloat() * (size.height - margin * 2)
            if (index == 0 || point.breakBefore) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Red, style = Stroke(5f, cap = StrokeCap.Round))
        fun pos(p: RoutePoint) = Offset(
            margin + ((p.longitude - minLon) / lonRange).toFloat() * (size.width - margin * 2),
            size.height - margin - ((p.latitude - minLat) / latRange).toFloat() * (size.height - margin * 2)
        )
        drawCircle(Color(0xFF43A047), 7f, pos(points.first()))
        drawCircle(Red, 7f, pos(points.last()))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryScreen(db: JourneyDatabase, language: String, units: String, refreshKey: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows = remember { mutableStateListOf<id.morepp.mtrack.data.JourneyRecord>() }
    val selected = remember { mutableStateListOf<Long>() }
    var editing by remember { mutableStateOf<id.morepp.mtrack.data.JourneyRecord?>(null) }
    var editName by remember { mutableStateOf("") }
    var editNote by remember { mutableStateOf("") }
    var editNoteMode by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<id.morepp.mtrack.data.JourneyRecord?>(null) }
    var exportTarget by remember { mutableStateOf<id.morepp.mtrack.data.JourneyRecord?>(null) }
    var detailTarget by remember { mutableStateOf<id.morepp.mtrack.data.JourneyRecord?>(null) }
    var pendingGpx by remember { mutableStateOf<id.morepp.mtrack.export.ImportedGpx?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var modeFilter by remember { mutableStateOf<Int?>(null) }
    var importingGpx by remember { mutableStateOf(false) }
    var showComparison by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(false) }

    val gpxExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        val journey = exportTarget
        if (uri != null && journey != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val content = JourneyExport.toGpx(journey, db.exportSamples(journey.id))
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                        ?: error("Unable to open destination")
                }
                Toast.makeText(context, tr("GPX berhasil diekspor", "GPX exported", language), Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                Toast.makeText(context, tr("Ekspor gagal", "Export failed", language) + ": " + error.localizedMessage, Toast.LENGTH_LONG).show()
            }
        }
        exportTarget = null
    }
    val csvExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val journey = exportTarget
        if (uri != null && journey != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val content = JourneyExport.toCsv(journey, db.exportSamples(journey.id))
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                        ?: error("Unable to open destination")
                }
                Toast.makeText(context, tr("CSV berhasil diekspor", "CSV exported", language), Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                Toast.makeText(context, tr("Ekspor gagal", "Export failed", language) + ": " + error.localizedMessage, Toast.LENGTH_LONG).show()
            }
        }
        exportTarget = null
    }

    val pdfExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val journey = exportTarget
        if (uri != null && journey != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        JourneyReportExporter.writePdf(output, journey, db.exportSamples(journey.id), units)
                    } ?: error("Unable to open destination")
                }
                Toast.makeText(context, tr("PDF berhasil diekspor", "PDF exported", language), Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                Toast.makeText(context, tr("Ekspor gagal", "Export failed", language) + ": " + error.localizedMessage, Toast.LENGTH_LONG).show()
            }
        }
        exportTarget = null
    }
    val gpxImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val imported = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { GpxImporter.parse(it) }
                            ?: error("Unable to read GPX file")
                    }
                    pendingGpx = imported
                } catch (error: Exception) {
                    Toast.makeText(context, tr("Impor GPX gagal", "GPX import failed", language) + ": " + error.localizedMessage, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun reload() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { db.recentJourneys() }
            rows.clear()
            val completed = loaded.filter { it.endedAt != null || it.status == 4 }
            rows.addAll(completed)
            selected.retainAll(completed.map { it.id }.toSet())
        }
    }

    LaunchedEffect(refreshKey) { reload() }
    val comparison = rows.filter { it.id in selected }.take(2)
    val filteredRows = rows.filter { row ->
        val label = row.customModeName?.takeIf { row.mode == 7 && it.isNotBlank() } ?: modeName(row.mode, language)
        (modeFilter == null || row.mode == modeFilter) &&
            (searchQuery.isBlank() || row.name.contains(searchQuery, true) || row.note.contains(searchQuery, true) || label.contains(searchQuery, true))
    }

    Column(
        Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr("Riwayat perjalanan", "Journey history", language), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            if (rows.size >= 2) {
                if (compareMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { compareMode = false; selected.clear() }) {
                            Text(tr("Batal", "Cancel", language))
                        }
                        Button(
                            enabled = comparison.size == 2,
                            onClick = { showComparison = true; compareMode = false }
                        ) {
                            Text(tr("Bandingkan (" + comparison.size + "/2)", "Compare (" + comparison.size + "/2)", language))
                        }
                    }
                } else {
                    OutlinedButton(onClick = { compareMode = true }) {
                        Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Bandingkan", "Compare", language))
                    }
                }
            }
        }
        if (compareMode) {
            Text(
                tr("Pilih dua perjalanan untuk membandingkan statistik.", "Select two journeys to compare their statistics.", language),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(tr("Cari perjalanan", "Search journeys", language)) },
            leadingIcon = { Icon(Icons.Default.History, contentDescription = null) }
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = modeFilter == null, onClick = { modeFilter = null }, label = { Text(tr("Semua", "All", language)) })
            modeNames(language).forEachIndexed { index, name ->
                FilterChip(selected = modeFilter == index, onClick = { modeFilter = if (modeFilter == index) null else index }, label = { Text(name) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.weight(1f)) {
            items(filteredRows, key = { it.id }) { row ->
                val rowModeLabel = row.customModeName?.takeIf { row.mode == 7 && it.isNotBlank() } ?: modeName(row.mode, language)
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (compareMode) {
                                Checkbox(
                                    checked = row.id in selected,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (selected.size < 2) selected.add(row.id)
                                        } else selected.remove(row.id)
                                    }
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                TextButton(onClick = { detailTarget = row }, contentPadding = PaddingValues(0.dp)) {
                                    Text(row.name, fontWeight = FontWeight.SemiBold)
                                }
                                Text(
                                    rowModeLabel + " · " +
                                        (if (row.isImported) tr("GPX impor", "Imported GPX", language) else tr("Rekaman GPS", "GPS recorded", language)) + " · " +
                                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(row.startedAt)),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Text(
                            distanceText(row.distanceM, units) + " · " + formatDuration(row.totalMs),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (row.note.isNotBlank()) Text(row.note, style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = {
                                editing = row
                                editName = row.name
                                editNote = row.note
                                editNoteMode = false
                            }) { Text(tr("Ubah nama", "Rename", language)) }
                            TextButton(onClick = {
                                editing = row
                                editName = row.name
                                editNote = row.note
                                editNoteMode = true
                            }) { Text(tr("Catatan", "Notes", language)) }
                            TextButton(onClick = { pendingDelete = row }) { Text(tr("Hapus", "Delete", language)) }
                            TextButton(onClick = {
                                exportTarget = row
                                gpxExporter.launch("mtrack-" + row.id + ".gpx")
                            }) { Text("GPX") }
                            TextButton(onClick = {
                                exportTarget = row
                                csvExporter.launch("mtrack-" + row.id + ".csv")
                            }) { Text("CSV") }
                            TextButton(onClick = {
                                exportTarget = row
                                pdfExporter.launch("mtrack-" + row.id + ".pdf")
                            }) { Text("PDF") }
                            TextButton(onClick = {
                                scope.launch {
                                try {
                                    val uri = withContext(Dispatchers.IO) {
                                        val bitmap = JourneyReportExporter.createShareImage(row, db.exportSamples(row.id), units)
                                        val directory = File(context.cacheDir, "mtrack-share").apply { mkdirs() }
                                        val file = File(directory, "journey-${row.id}.png")
                                        try {
                                            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                                        } finally {
                                            bitmap.recycle()
                                        }
                                        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                                    }
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        clipData = android.content.ClipData.newUri(context.contentResolver, "MTrack journey", uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, tr("Bagikan gambar perjalanan", "Share journey image", language)))
                                } catch (error: Exception) {
                                    Toast.makeText(context, tr("Gambar gagal dibuat", "Image generation failed", language) + ": " + error.localizedMessage, Toast.LENGTH_LONG).show()
                                }
                            }
                            }) { Text(tr("Gambar", "Image", language)) }
                            TextButton(onClick = {
                                val summary = row.name + "\n" +
                                    distanceText(row.distanceM, units) + " · " + formatDuration(row.totalMs) + "\n" +
                                    tr("Waktu bergerak", "Moving time", language) + ": " + formatDuration(row.movingMs) + "\n" +
                                    tr("Moda", "Mode", language) + ": " + modeName(row.mode, language) +
                                    if (row.note.isNotBlank()) "\n" + row.note else ""
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, summary)
                                }
                                context.startActivity(Intent.createChooser(share, tr("Bagikan perjalanan", "Share journey", language)))
                            }) { Text(tr("Bagikan", "Share", language)) }
                        }
                    }
                }
            }
        }
        if (comparison.size == 2 && showComparison) {
            val first = comparison[0]
            val second = comparison[1]
            val modeA = first.customModeName?.takeIf { first.mode == 7 && it.isNotBlank() } ?: modeName(first.mode, language)
            val modeB = second.customModeName?.takeIf { second.mode == 7 && it.isNotBlank() } ?: modeName(second.mode, language)
            Dialog(
                onDismissRequest = { showComparison = false; selected.clear() },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = { Text(tr("Perbandingan perjalanan", "Journey comparison", language)) },
                                navigationIcon = {
                                    IconButton(onClick = { showComparison = false; selected.clear() }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Kembali", "Back", language))
                                    }
                                }
                            )
                        },
                        containerColor = MaterialTheme.colorScheme.background
                    ) { innerPadding ->
                        Column(
                            Modifier.fillMaxSize().padding(innerPadding)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlassPanel(modifier = Modifier.weight(1f), accentBorder = true) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(first.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(modeA, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                        Text(
                                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(first.startedAt)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                GlassPanel(modifier = Modifier.weight(1f), accentBorder = true) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(second.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(modeB, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                        Text(
                                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(second.startedAt)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    CompareRow(
                                        tr("Jarak", "Distance", language),
                                        distanceText(first.distanceM, units),
                                        distanceText(second.distanceM, units),
                                        first.distanceM > second.distanceM,
                                        second.distanceM > first.distanceM
                                    )
                                    Divider(Modifier.padding(vertical = 8.dp))
                                    CompareRow(
                                        tr("Durasi total", "Total duration", language),
                                        formatDuration(first.totalMs),
                                        formatDuration(second.totalMs),
                                        first.totalMs > second.totalMs,
                                        second.totalMs > first.totalMs
                                    )
                                    Divider(Modifier.padding(vertical = 8.dp))
                                    CompareRow(
                                        tr("Waktu bergerak", "Moving time", language),
                                        formatDuration(first.movingMs),
                                        formatDuration(second.movingMs),
                                        first.movingMs > second.movingMs,
                                        second.movingMs > first.movingMs
                                    )
                                    Divider(Modifier.padding(vertical = 8.dp))
                                    CompareRow(
                                        tr("Rata-rata bergerak", "Moving average", language),
                                        first.averageSpeedMovingMps?.let { speedText(it, units) } ?: "—",
                                        second.averageSpeedMovingMps?.let { speedText(it, units) } ?: "—",
                                        (first.averageSpeedMovingMps ?: 0.0) > (second.averageSpeedMovingMps ?: 0.0),
                                        (second.averageSpeedMovingMps ?: 0.0) > (first.averageSpeedMovingMps ?: 0.0)
                                    )
                                    Divider(Modifier.padding(vertical = 8.dp))
                                    CompareRow(
                                        tr("Kecepatan maksimum", "Maximum speed", language),
                                        first.maxSpeedMps?.let { speedText(it, units) } ?: "—",
                                        second.maxSpeedMps?.let { speedText(it, units) } ?: "—",
                                        (first.maxSpeedMps ?: 0.0) > (second.maxSpeedMps ?: 0.0),
                                        (second.maxSpeedMps ?: 0.0) > (first.maxSpeedMps ?: 0.0)
                                    )
                                    Divider(Modifier.padding(vertical = 8.dp))
                                    CompareRow(
                                        tr("Moda transportasi", "Transport mode", language),
                                        modeA,
                                        modeB,
                                        false,
                                        false
                                    )
                                    Divider(Modifier.padding(vertical = 8.dp))
                                    CompareRow(
                                        tr("Waktu mulai", "Start time", language),
                                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(first.startedAt)),
                                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(second.startedAt)),
                                        false,
                                        false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    pendingGpx?.let { imported ->
        val sourcePoints = imported.points
        val previewPoints = remember(imported) {
            downsampleRoutePoints(
                sourcePoints.map { RoutePoint(it.latitude, it.longitude, it.breakBefore) },
                300
            )
        }
        AlertDialog(
            onDismissRequest = { if (!importingGpx) pendingGpx = null },
            title = { Text(tr("Pratinjau GPX", "GPX preview", language)) },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(imported.name, fontWeight = FontWeight.SemiBold)
                    RoutePreview(previewPoints, Modifier.fillMaxWidth().height(170.dp))
                    Text(tr("${sourcePoints.size} titik rute", "${sourcePoints.size} route points", language))
                    Text(tr("Mulai", "Start", language) + ": " +
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(sourcePoints.first().timestampMs)))
                    Text(tr("Selesai", "End", language) + ": " +
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(sourcePoints.last().timestampMs)))
                    Text(tr(
                        "Rute ini akan disimpan sebagai perjalanan impor. Data tidak akan dianggap sebagai rekaman GPS langsung.",
                        "This route will be saved as an imported journey, not as a live GPS recording.",
                        language
                    ))
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !importingGpx,
                    onClick = {
                        importingGpx = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    val points = sourcePoints.map {
                                        ImportedRoutePoint(it.latitude, it.longitude, it.timestampMs, it.elapsedRealtimeMs, it.altitudeM, it.breakBefore)
                                    }
                                    db.importJourney(imported.name, points)
                                }
                                pendingGpx = null
                                reload()
                                Toast.makeText(context, tr("GPX berhasil diimpor", "GPX imported", language), Toast.LENGTH_SHORT).show()
                            } catch (error: Exception) {
                                Toast.makeText(context, tr("Impor GPX gagal", "GPX import failed", language) + ": " + error.localizedMessage, Toast.LENGTH_LONG).show()
                            } finally {
                                importingGpx = false
                            }
                        }
                    }
                ) {
                    Text(if (importingGpx) tr("Mengimpor...", "Importing...", language) else tr("Impor perjalanan", "Import journey", language))
                }
            },
            dismissButton = {
                TextButton(enabled = !importingGpx, onClick = { pendingGpx = null }) { Text(tr("Batal", "Cancel", language)) }
            }
        )
    }

    detailTarget?.let { row ->
        var detailRoutePoints by remember(row.id) { mutableStateOf<List<RoutePoint>>(emptyList()) }
        var detailSegments by remember(row.id) { mutableStateOf<List<id.morepp.mtrack.data.JourneySegmentRecord>>(emptyList()) }
        var detailSamples by remember(row.id) { mutableStateOf<List<id.morepp.mtrack.data.JourneySample>>(emptyList()) }
        var mountainHistorySummary by remember(row.id) {
            mutableStateOf(MountainElevationSummary(null, null, null, 0.0, 0.0, null))
        }
        var mountainHistoryTemperature by remember(row.id) {
            mutableStateOf<id.morepp.mtrack.data.AmbientTemperatureRecord?>(null)
        }
        LaunchedEffect(row.id) {
            val detail = withContext(Dispatchers.IO) {
                val route = db.routePoints(row.id)
                val segments = db.journeySegments(row.id)
                val samples = db.exportSamples(row.id)
                val mountainSamples = db.mountainAltitudeSamples(row.id).map {
                    MountainAltitudeSample(it.timestampMs, it.altitudeM, it.verticalAccuracyM)
                }
                val hikingSegments = segments
                    .filter { it.mode == 8 && it.segmentType == "ACTIVE" }
                    .map { MountainSegmentRange(it.startedAt, it.endedAt) }
                val mountainSummary = MountainMetrics.summarize(
                    MountainMetrics.samplesWithinHikingSegments(mountainSamples, hikingSegments)
                )
                val temperature = db.latestAmbientTemperature(row.id)
                Triple(Triple(route, segments, samples), mountainSummary, temperature)
            }
            detailRoutePoints = detail.first.first
            detailSegments = detail.first.second
            detailSamples = detail.first.third
            mountainHistorySummary = detail.second
            mountainHistoryTemperature = detail.third
        }

        val validSamples = detailSamples.filter { it.validationStatus == "accepted" || it.validationStatus == "imported" }
        val hasHikingSegment = detailSegments.any { it.mode == 8 }
        val speedUnit = if (units == "imperial") "mph" else "km/h"
        val elevationUnit = if (units == "imperial") "ft" else "m"
        val speedPoints = validSamples.mapNotNull { sample ->
            sample.speedMps?.let { speed ->
                (if (units == "imperial") speed * 2.236936 else speed * 3.6) to sample.routeBreakBefore
            }
        }
        val speedSeries = speedPoints.map { it.first }
        val speedBreaks = speedPoints.mapIndexedNotNull { index, point -> if (point.second) index else null }.toSet()
        val elevationPoints = validSamples.filter {
            it.altitudeM != null && (it.verticalAccuracyM == null || it.verticalAccuracyM <= 45.0)
        }.mapNotNull { sample ->
            sample.altitudeM?.let { altitude ->
                (if (units == "imperial") altitude * 3.28084 else altitude) to sample.routeBreakBefore
            }
        }
        val elevationSeries = elevationPoints.map { it.first }
        val elevationBreaks = elevationPoints.mapIndexedNotNull { index, point -> if (point.second) index else null }.toSet()
        val distanceParts = distanceText(row.distanceM, units).split(" ", limit = 2)
        val maxSpeedParts = row.maxSpeedMps?.let { speedText(it, units).split(" ", limit = 2) }
        val movingAverageParts = row.averageSpeedMovingMps?.let { speedText(it, units).split(" ", limit = 2) }
        val totalAverageParts = row.averageSpeedTotalMps?.let { speedText(it, units).split(" ", limit = 2) }
        val elevationParts = row.elevationGainM?.let { elevationText(it, units).split(" ", limit = 2) }
        val sourceLabel = if (row.isImported) tr("Sumber: file GPX impor", "Source: imported GPX file", language)
            else tr("Sumber: rekaman GPS MTrack", "Source: MTrack GPS recording", language)

        Dialog(
            onDismissRequest = { detailTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(0.dp)
            ) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(row.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            navigationIcon = {
                                IconButton(onClick = { detailTarget = null }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Kembali", "Back", language))
                                }
                            },
                            actions = {
                                IconButton(onClick = {
                                    editing = row
                                    editName = row.name
                                    editNote = row.note
                                    editNoteMode = false
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = tr("Ubah nama", "Rename", language))
                                }
                                IconButton(onClick = {
                                    val summary = row.name + "\n" +
                                        distanceText(row.distanceM, units) + " · " + formatDuration(row.totalMs) + "\n" +
                                        tr("Waktu bergerak", "Moving time", language) + ": " + formatDuration(row.movingMs) + "\n" +
                                        tr("Moda", "Mode", language) + ": " + modeName(row.mode, language) +
                                        if (row.note.isNotBlank()) "\n" + row.note else ""
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    context.startActivity(Intent.createChooser(share, tr("Bagikan perjalanan", "Share journey", language)))
                                }) {
                                    Icon(Icons.Default.Share, contentDescription = tr("Bagikan", "Share", language))
                                }
                                IconButton(onClick = { pendingDelete = row }) {
                                    Icon(Icons.Default.Delete, contentDescription = tr("Hapus", "Delete", language))
                                }
                            }
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    Column(
                        Modifier.widthIn(max = 720.dp).fillMaxSize().padding(innerPadding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LiveMap(detailRoutePoints, false, language, Modifier.fillMaxWidth().height(230.dp))

                        if (hasHikingSegment) {
                            MountainHistorySummaryPanel(mountainHistorySummary, mountainHistoryTemperature, language, units)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Metric(
                                tr("Jarak", "Distance", language),
                                distanceParts.getOrNull(0) ?: "—",
                                Modifier.weight(1f),
                                highlight = true,
                                unit = distanceParts.getOrNull(1)
                            )
                            Metric(
                                tr("Durasi total", "Total duration", language),
                                formatDuration(row.totalMs),
                                Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Metric(tr("Waktu bergerak", "Moving time", language), formatDuration(row.movingMs), Modifier.weight(1f))
                            Metric(tr("Waktu berhenti", "Stopped time", language), formatDuration(row.stoppedMs), Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Metric(tr("Waktu jeda", "Paused time", language), formatDuration(row.pausedMs), Modifier.weight(1f))
                            Metric(
                                tr("Kecepatan maksimum", "Maximum speed", language),
                                maxSpeedParts?.getOrNull(0) ?: "—",
                                Modifier.weight(1f),
                                unit = maxSpeedParts?.getOrNull(1) ?: speedUnit
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Metric(
                                tr("Rata-rata bergerak", "Moving average", language),
                                movingAverageParts?.getOrNull(0) ?: "—",
                                Modifier.weight(1f),
                                unit = movingAverageParts?.getOrNull(1) ?: speedUnit
                            )
                            Metric(
                                tr("Rata-rata total", "Total average", language),
                                totalAverageParts?.getOrNull(0) ?: "—",
                                Modifier.weight(1f),
                                unit = totalAverageParts?.getOrNull(1) ?: speedUnit
                            )
                        }
                        if (hasHikingSegment) {
                            Metric(
                                tr("Estimasi kalori", "Calories estimate", language),
                                row.caloriesEstimate?.let { "%.0f".format(Locale.US, it) } ?: "—",
                                Modifier.fillMaxWidth(),
                                unit = "kcal"
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Metric(
                                    tr("Total tanjakan", "Elevation gain", language),
                                    elevationParts?.getOrNull(0) ?: "—",
                                    Modifier.weight(1f),
                                    unit = elevationParts?.getOrNull(1) ?: elevationUnit
                                )
                                Metric(
                                    tr("Estimasi kalori", "Calories estimate", language),
                                    row.caloriesEstimate?.let { "%.0f".format(Locale.US, it) } ?: "—",
                                    Modifier.weight(1f),
                                    unit = "kcal"
                                )
                            }
                        }
                        Text(
                            tr(
                                "Estimasi kalori merupakan perkiraan umum, bukan pengukuran personal atau medis.",
                                "Calories are a general estimate, not a personal or medical measurement.",
                                language
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(tr("Detail perjalanan", "Journey details", language), style = MaterialTheme.typography.titleMedium)
                                DetailRow(
                                    tr("Mulai", "Started", language),
                                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(row.startedAt))
                                )
                                DetailRow(
                                    tr("Selesai", "Finished", language),
                                    row.endedAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) } ?: "—"
                                )
                                DetailRow(tr("Titik awal", "Start point", language), if (row.startLatitude != null && row.startLongitude != null) "%.5f, %.5f".format(Locale.US, row.startLatitude, row.startLongitude) else "—")
                                DetailRow(tr("Titik akhir", "End point", language), if (row.endLatitude != null && row.endLongitude != null) "%.5f, %.5f".format(Locale.US, row.endLatitude, row.endLongitude) else "—")
                                DetailRow(tr("Moda", "Transport mode", language), row.customModeName?.takeIf { row.mode == 7 && it.isNotBlank() } ?: modeName(row.mode, language))
                                DetailRow(tr("Sumber", "Source", language), sourceLabel)
                                Text(
                                    tr("Sampel diterima: ", "Accepted samples: ", language) + validSamples.size +
                                        " · " + tr("ditolak: ", "rejected: ", language) + (detailSamples.size - validSamples.size).coerceAtLeast(0),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }

                        DetailChart(
                            title = tr("Grafik kecepatan", "Speed graph", language),
                            values = speedSeries,
                            unit = speedUnit,
                            language = language,
                            breakBeforeIndices = speedBreaks
                        )
                        DetailChart(
                            title = tr("Grafik elevasi", "Elevation graph", language),
                            values = elevationSeries,
                            unit = elevationUnit,
                            language = language,
                            lineColor = Color(0xFF22C55E),
                            breakBeforeIndices = elevationBreaks
                        )

                        if (detailSegments.isNotEmpty()) {
                            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(tr("Segmen perjalanan", "Journey segments", language), style = MaterialTheme.typography.titleMedium)
                                    detailSegments.forEachIndexed { index, segment ->
                                        val segmentMode = segment.customModeName?.takeIf { segment.mode == 7 && it.isNotBlank() }
                                            ?: modeName(segment.mode, language)
                                        val segmentStatus = when (segment.segmentType) {
                                            "PAUSED_MANUAL" -> tr("Jeda manual", "Manual pause", language)
                                            "PAUSED_AUTO" -> tr("Jeda otomatis", "Auto pause", language)
                                            "ACTIVE" -> tr("Aktif", "Active", language)
                                            else -> segment.segmentType
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(transportModeIcon(segment.mode), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    (index + 1).toString() + ". " + segmentMode + " (" + segmentStatus + ")",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Text(
                                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(segment.startedAt)) +
                                                    " – " + (segment.endedAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) } ?: "—"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (index != detailSegments.lastIndex) Divider()
                                    }
                                }
                            }
                        }

                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(tr("Catatan perjalanan", "Journey notes", language), style = MaterialTheme.typography.titleMedium)
                                    TextButton(onClick = {
                                        editing = row
                                        editName = row.name
                                        editNote = row.note
                                        editNoteMode = true
                                    }) { Text(tr("Ubah", "Edit", language)) }
                                }
                                Text(
                                    row.note.ifBlank { tr("Belum ada catatan.", "No notes yet.", language) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (row.note.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(tr("Ekspor & Bagikan", "Export & Share", language), style = MaterialTheme.typography.titleMedium)
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(onClick = { exportTarget = row; gpxExporter.launch("mtrack-" + row.id + ".gpx") }) { Text("GPX") }
                                    OutlinedButton(onClick = { exportTarget = row; csvExporter.launch("mtrack-" + row.id + ".csv") }) { Text("CSV") }
                                    OutlinedButton(onClick = { exportTarget = row; pdfExporter.launch("mtrack-" + row.id + ".pdf") }) { Text("PDF") }
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            try {
                                                val uri = withContext(Dispatchers.IO) {
                                                    val bitmap = JourneyReportExporter.createShareImage(row, db.exportSamples(row.id), units)
                                                    val directory = File(context.cacheDir, "mtrack-share").apply { mkdirs() }
                                                    val file = File(directory, "journey-" + row.id + ".png")
                                                    try {
                                                        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                                                    } finally {
                                                        bitmap.recycle()
                                                    }
                                                    FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                                                }
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "image/png"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    clipData = android.content.ClipData.newUri(context.contentResolver, "MTrack journey", uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(Intent.createChooser(share, tr("Bagikan gambar perjalanan", "Share journey image", language)))
                                            } catch (error: Exception) {
                                                Toast.makeText(context, tr("Gambar gagal dibuat", "Image generation failed", language) + ": " + error.localizedMessage, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }) { Text(tr("Gambar", "Image", language)) }
                                    OutlinedButton(onClick = {
                                        val summary = row.name + "\n" +
                                            distanceText(row.distanceM, units) + " · " + formatDuration(row.totalMs) + "\n" +
                                            tr("Waktu bergerak", "Moving time", language) + ": " + formatDuration(row.movingMs) + "\n" +
                                            tr("Moda", "Mode", language) + ": " + modeName(row.mode, language) +
                                            if (row.note.isNotBlank()) "\n" + row.note else ""
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, summary)
                                        }
                                        context.startActivity(Intent.createChooser(share, tr("Bagikan perjalanan", "Share journey", language)))
                                    }) { Text(tr("Bagikan teks", "Share text", language)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { row ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (editNoteMode) tr("Catatan perjalanan", "Journey notes", language) else tr("Ubah nama perjalanan", "Rename journey", language)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!editNoteMode) {
                        OutlinedTextField(value = editName, onValueChange = { editName = it.take(80) }, label = { Text(tr("Nama", "Name", language)) }, singleLine = true)
                    }
                    OutlinedTextField(value = editNote, onValueChange = { editNote = it.take(2_000) }, label = { Text(tr("Catatan", "Notes", language)) }, minLines = 3)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (editNoteMode) db.updateNote(row.id, editNote) else db.renameJourney(row.id, editName)
                        }
                        editing = null
                        reload()
                    }
                }) { Text(tr("Simpan", "Save", language)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(tr("Batal", "Cancel", language)) } }
        )
    }

    pendingDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(tr("Hapus perjalanan?", "Delete journey?", language)) },
            text = { Text(tr("Data rute dan statistik perjalanan ini akan dihapus dari perangkat.", "This journey's route and statistics will be deleted from this device.", language)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { db.deleteJourney(row.id) }
                        pendingDelete = null
                        reload()
                    }
                }) { Text(tr("Hapus", "Delete", language)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(tr("Batal", "Cancel", language)) } }
        )
    }
}
}

@Composable
private fun StatisticsScreen(db: JourneyDatabase, language: String, units: String) {
    val rows = remember { mutableStateListOf<id.morepp.mtrack.data.JourneyRecord>() }
    LaunchedEffect(db) {
        while (true) {
            val latestRows = withContext(Dispatchers.IO) { db.recentJourneys(500) }
            rows.clear()
            rows.addAll(latestRows.filter { it.endedAt != null || it.status == 4 })
            delay(30_000)
        }
    }

    val distance = rows.sumOf { it.distanceM }
    val duration = rows.sumOf { it.totalMs }
    val moving = rows.sumOf { it.movingMs }
    val averageMovingSpeed = if (moving > 0L) distance / (moving / 1_000.0) else 0.0
    val maxSpeed = rows.mapNotNull { it.maxSpeedMps }.maxOrNull() ?: 0.0
    val calories = rows.sumOf { it.caloriesEstimate ?: 0.0 }
    val distanceByMode = rows.groupBy { it.mode }.mapValues { (_, items) -> items.sumOf { it.distanceM } }
    val countByMode = rows.groupBy { it.mode }.mapValues { (_, items) -> items.size }
    val maxDistance = distanceByMode.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val unitSpeed = if (units == "imperial") "mph" else "km/h"
    val distanceParts = distanceText(distance, units).split(" ", limit = 2)
    val averageParts = speedText(averageMovingSpeed, units).split(" ", limit = 2)
    val maxParts = speedText(maxSpeed, units).split(" ", limit = 2)
    val recentChronological = remember(rows) { rows.take(15).reversed() }
    val speedValues = recentChronological.mapNotNull { journey ->
        journey.averageSpeedMovingMps?.let { speed ->
            if (units == "imperial") speed * 2.236936 else speed * 3.6
        }
    }

    Column(
        Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            tr("Statistik", "Statistics", language),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        if (rows.isEmpty()) {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.Insights,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        tr("Belum ada statistik perjalanan.", "No journey statistics yet.", language),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Metric(
                    tr("Jumlah perjalanan", "Total journeys", language),
                    rows.size.toString(),
                    Modifier.weight(1f),
                    highlight = true
                )
                Metric(
                    tr("Total jarak", "Total distance", language),
                    distanceParts.getOrNull(0) ?: "0.00",
                    Modifier.weight(1f),
                    unit = distanceParts.getOrNull(1)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Metric(
                    tr("Total durasi", "Total duration", language),
                    formatDuration(duration),
                    Modifier.weight(1f)
                )
                Metric(
                    tr("Waktu bergerak", "Moving time", language),
                    formatDuration(moving),
                    Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Metric(
                    tr("Rata-rata bergerak", "Moving average", language),
                    averageParts.getOrNull(0) ?: "—",
                    Modifier.weight(1f),
                    unit = unitSpeed
                )
                Metric(
                    tr("Kecepatan maksimum", "Maximum speed", language),
                    maxParts.getOrNull(0) ?: "—",
                    Modifier.weight(1f),
                    unit = unitSpeed
                )
            }
            Metric(
                tr("Estimasi kalori", "Estimated calories", language),
                "%.0f".format(Locale.US, calories),
                Modifier.fillMaxWidth(),
                unit = "kcal"
            )
            Text(
                tr(
                    "Estimasi kalori merupakan perkiraan umum, bukan pengukuran personal atau medis.",
                    "Calories are a general estimate, not a personal or medical measurement.",
                    language
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("Grafik kecepatan", "Speed graph", language),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (speedValues.size >= 2) {
                            Text(
                                "%.1f – %.1f %s".format(
                                    Locale.US,
                                    speedValues.minOrNull() ?: 0.0,
                                    speedValues.maxOrNull() ?: 0.0,
                                    unitSpeed
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (speedValues.size < 2) {
                        Box(
                            Modifier.fillMaxWidth().height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                tr("Data belum cukup untuk grafik.", "Not enough data for a graph.", language),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        MiniLineGraph(speedValues, emptySet())
                    }
                }
            }

            if (distanceByMode.isNotEmpty()) {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            tr("Jarak berdasarkan moda", "Distance by transport mode", language),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        distanceByMode.entries.sortedByDescending { it.value }.forEach { (mode, value) ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            transportModeIcon(mode),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "${modeName(mode, language)} (${countByMode[mode] ?: 0})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        distanceText(value, units),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = (value / maxDistance).toFloat().coerceIn(0f, 1f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniLineGraph(values: List<Double>, breakBeforeIndices: Set<Int> = emptySet(), lineColor: Color = Red) {
    Canvas(Modifier.fillMaxWidth().height(116.dp)) {
        if (values.size < 2) return@Canvas
        val minValue = values.minOrNull() ?: return@Canvas
        val maxValue = values.maxOrNull() ?: return@Canvas
        val range = (maxValue - minValue).takeIf { it > 0.000001 } ?: 1.0
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = size.width * index / (values.size - 1).toFloat()
            val y = size.height - ((value - minValue) / range).toFloat() * (size.height - 8.dp.toPx()) - 4.dp.toPx()
            if (index == 0 || index in breakBeforeIndices) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawLine(Color.Gray.copy(alpha = 0.35f), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx())
        drawPath(path, lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun SettingsScreen(
    language: String,
    theme: String,
    notificationIntervalMinutes: Int,
    tts: Boolean,
    ttsLanguage: String,
    ttsAnnouncePause: Boolean,
    ttsDuration: Boolean,
    ttsDistance: Boolean,
    ttsCurrentSpeed: Boolean,
    ttsAverageSpeed: Boolean,
    gpsProfile: String,
    autoPause: Boolean,
    autoResume: Boolean,
    onLanguage: (String) -> Unit,
    onTheme: (String) -> Unit,
    onNotificationIntervalChange: (Int) -> Unit,
    onDeleteAllData: () -> Unit,
    onTts: (Boolean) -> Unit,
    onTtsLanguage: (String) -> Unit,
    onTtsAnnouncePause: (Boolean) -> Unit,
    onTtsDuration: (Boolean) -> Unit,
    onTtsDistance: (Boolean) -> Unit,
    onTtsCurrentSpeed: (Boolean) -> Unit,
    onTtsAverageSpeed: (Boolean) -> Unit,
    onGpsProfile: (String) -> Unit,
    onAutoPause: (Boolean) -> Unit,
    onAutoResume: (Boolean) -> Unit
) {
    var gpsExpanded by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var ttsEngineReady by remember { mutableStateOf<Boolean?>(null) }
    val settingsContext = LocalContext.current
    DisposableEffect(settingsContext, ttsLanguage) {
        var engine: TextToSpeech? = null
        var disposed = false
        engine = TextToSpeech(settingsContext) { status ->
            val currentEngine = engine
            if (!disposed) {
                ttsEngineReady = status == TextToSpeech.SUCCESS &&
                    currentEngine?.isLanguageAvailable(
                        if (ttsLanguage == "en") Locale.US else Locale("id", "ID")
                    )?.let { it >= TextToSpeech.LANG_AVAILABLE } == true
            }
        }
        onDispose {
            disposed = true
            engine?.shutdown()
        }
    }
    Column(
        Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(tr("Pengaturan", "Settings", language), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Tampilan & Bahasa", "Appearance & Language", language), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(tr("Bahasa aplikasi", "App language", language), fontWeight = FontWeight.SemiBold)
                SettingRadioOptionRow(tr("Ikuti sistem", "System default", language), language == "system", { onLanguage("system") })
                SettingRadioOptionRow("Indonesia", language == "id", { onLanguage("id") })
                SettingRadioOptionRow("English", language == "en", { onLanguage("en") })
                Divider()
                Text(tr("Tema", "Theme", language), fontWeight = FontWeight.SemiBold)
                SettingRadioOptionRow(tr("Ikuti sistem", "System default", language), theme == "system", { onTheme("system") })
                SettingRadioOptionRow(tr("Terang", "Light", language), theme == "light", { onTheme("light") })
                SettingRadioOptionRow(tr("Gelap", "Dark", language), theme == "dark", { onTheme("dark") })

            }
        }

        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("GPS & Jeda Otomatis", "GPS & Auto Pause", language), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(tr("Akurasi GPS", "GPS accuracy", language), fontWeight = FontWeight.SemiBold)
                Box {
                    OutlinedButton(onClick = { gpsExpanded = true }) {
                        Text(if (gpsProfile == "high_accuracy") tr("Akurasi tinggi", "High accuracy", language) else tr("Seimbang", "Balanced", language))
                    }
                    DropdownMenu(gpsExpanded, { gpsExpanded = false }) {
                        DropdownMenuItem(text = { Text(tr("Seimbang", "Balanced", language)) }, onClick = { onGpsProfile("balanced"); gpsExpanded = false })
                        DropdownMenuItem(text = { Text(tr("Akurasi tinggi", "High accuracy", language)) }, onClick = { onGpsProfile("high_accuracy"); gpsExpanded = false })
                    }
                }
                Text(tr("Akurasi tinggi dapat menggunakan lebih banyak baterai.", "High accuracy may use more battery.", language), style = MaterialTheme.typography.bodySmall)
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Jeda otomatis", "Auto Pause", language), fontWeight = FontWeight.SemiBold)
                        Text(tr("Jeda otomatis ketika berhenti.", "Pause automatically when stationary.", language), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = autoPause, onCheckedChange = onAutoPause)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Lanjut otomatis", "Auto Resume", language), fontWeight = FontWeight.SemiBold)
                        Text(tr("Lanjutkan setelah pergerakan terdeteksi konsisten.", "Resume after consistent movement is detected.", language), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = autoResume, onCheckedChange = onAutoResume)
                }
            }
        }

        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Frekuensi Notifikasi", "Notification Frequency", language), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(tr("Pilih seberapa sering ringkasan perjalanan diperbarui pada notifikasi.", "Choose how often the journey summary refreshes in the notification.", language), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(1, 5, 10, 30, 60).forEach { minutes ->
                    val label = when (minutes) {
                        1 -> tr("Setiap 1 menit", "Every 1 minute", language)
                        5 -> tr("Setiap 5 menit", "Every 5 minutes", language)
                        10 -> tr("Setiap 10 menit", "Every 10 minutes", language)
                        30 -> tr("Setiap 30 menit", "Every 30 minutes", language)
                        else -> tr("Setiap 1 jam", "Every 1 hour", language)
                    }
                    SettingRadioOptionRow(label, notificationIntervalMinutes == minutes) {
                        onNotificationIntervalChange(minutes)
                    }
                }
                Text(
                    tr("Notifikasi tracking yang diwajibkan Android tetap aktif selama perjalanan.", "Android's required foreground-service notification remains active during a journey.", language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Pengumuman Suara", "Voice Announcements", language), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Teks ke Suara", "Text-to-Speech", language), fontWeight = FontWeight.SemiBold)
                        Text(tr("Pengumuman suara setiap menit", "Voice updates every minute", language), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = tts, onCheckedChange = onTts)
                }
                Text(tr("Bahasa suara", "Voice language", language), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onTtsLanguage("id") }) { Text(if (ttsLanguage == "id") "✓ ID" else "ID") }
                    OutlinedButton(onClick = { onTtsLanguage("en") }) { Text(if (ttsLanguage == "en") "✓ EN" else "EN") }
                }
                Text(
                    when (ttsEngineReady) {
                        true -> tr("Suara siap", "Voice ready", language)
                        false -> tr("Suara tidak tersedia", "Voice unavailable", language)
                        null -> tr("Memeriksa ketersediaan suara…", "Checking voice availability…", language)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (ttsEngineReady) {
                        true -> MaterialTheme.colorScheme.primary
                        false -> MaterialTheme.colorScheme.error
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                val ttsContext = LocalContext.current
                TextButton(onClick = {
                    val audioManager = ttsContext.getSystemService(AudioManager::class.java)
                    val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setOnAudioFocusChangeListener { }
                        .build()
                    var testEngine: TextToSpeech? = null
                    testEngine = TextToSpeech(ttsContext) { status ->
                        val engine = testEngine
                        if (status == TextToSpeech.SUCCESS && engine != null) {
                            val locale = if (ttsLanguage == "en") Locale.US else Locale("id", "ID")
                            val availability = engine.setLanguage(locale)
                            if (availability >= TextToSpeech.LANG_AVAILABLE &&
                                audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                            ) {
                                engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                                    override fun onStart(utteranceId: String?) = Unit
                                    override fun onDone(utteranceId: String?) {
                                        audioManager.abandonAudioFocusRequest(focusRequest)
                                        engine.shutdown()
                                    }
                                    @Deprecated("Deprecated in Java")
                                    override fun onError(utteranceId: String?) {
                                        audioManager.abandonAudioFocusRequest(focusRequest)
                                        engine.shutdown()
                                    }
                                })
                                engine.speak(
                                    if (locale.language == "en") "MTrack voice test. Your journey data stays on this device."
                                    else "Tes suara MTrack. Data perjalanan tersimpan di perangkat ini.",
                                    TextToSpeech.QUEUE_FLUSH, null, "mtrack-test-voice"
                                )
                            } else {
                                audioManager.abandonAudioFocusRequest(focusRequest)
                                Toast.makeText(ttsContext, tr("Bahasa suara atau fokus audio tidak tersedia.", "Voice language or audio focus is unavailable.", language), Toast.LENGTH_LONG).show()
                                engine.shutdown()
                            }
                        } else {
                            engine?.shutdown()
                            Toast.makeText(ttsContext, tr("Text-to-Speech tidak tersedia.", "Text-to-Speech is unavailable.", language), Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text(tr("Uji suara", "Test voice", language)) }
                Text(tr("Informasi yang dibacakan", "Spoken information", language), fontWeight = FontWeight.SemiBold)
                SettingSwitch(tr("Durasi", "Duration", language), ttsDuration, onTtsDuration)
                SettingSwitch(tr("Jarak", "Distance", language), ttsDistance, onTtsDistance)
                SettingSwitch(tr("Kecepatan saat ini", "Current speed", language), ttsCurrentSpeed, onTtsCurrentSpeed)
                SettingSwitch(tr("Kecepatan rata-rata", "Average speed", language), ttsAverageSpeed, onTtsAverageSpeed)
                SettingSwitch(tr("Umumkan jeda dan lanjutkan", "Announce pause and resume", language), ttsAnnouncePause, onTtsAnnouncePause)
            }
        }

        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Privasi & Perangkat", "Privacy & Device", language), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(
                    tr("MTrack menyimpan perjalanan di perangkat. Tidak perlu akun dan tidak mengunggah riwayat lokasi.",
                        "MTrack stores journeys on this device. No account and no location-history uploads.", language),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(tr("Pengaturan baterai dapat membantu menjaga tracking berjalan di latar belakang.", "Battery settings can help keep tracking reliable in the background.", language), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    val intent = Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    runCatching { settingsContext.startActivity(intent) }.onFailure {
                        settingsContext.startActivity(
                            Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${settingsContext.packageName}"))
                        )
                    }
                }) { Text(tr("Bantuan pengaturan baterai aplikasi", "Open app battery settings", language)) }
                Button(
                    onClick = { showDeleteAllDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Hapus semua data", "Delete all data", language))
                }
                Text("MTrack 0.1.0 · Morepp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text(tr("Hapus semua data?", "Delete all data?", language)) },
            text = { Text(tr("Semua perjalanan, titik GPS, dan segmen moda yang tersimpan di perangkat akan dihapus permanen.", "All journeys, GPS samples, and transport segments stored on this device will be permanently deleted.", language)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAllData()
                        showDeleteAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(tr("Hapus", "Delete", language)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) { Text(tr("Batal", "Cancel", language)) }
            }
        )
    }
}

@Composable
private fun SettingRadioOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private val transportModeSelectionOrder = listOf(0, 1, 2, 3, 4, 5, 8, 6, 7)

private fun modeNames(language: String) = if (isEnglish(language))
    listOf("Walking", "Running", "Bicycle", "Motorcycle", "Car", "Bus", "Train", "Other", "Hiking")
else listOf("Jalan kaki", "Lari", "Sepeda", "Sepeda motor", "Mobil", "Bus", "Kereta", "Lainnya", "Mendaki")

private fun modeName(mode: Int, language: String) = modeNames(language).getOrElse(mode) { modeNames(language)[7] }

private fun transportModeIcon(mode: Int) = when (mode) {
    0 -> Icons.AutoMirrored.Filled.DirectionsWalk
    1 -> Icons.AutoMirrored.Filled.DirectionsRun
    2 -> Icons.AutoMirrored.Filled.DirectionsBike
    3 -> Icons.Default.TwoWheeler
    4 -> Icons.Default.DirectionsCar
    5 -> Icons.Default.DirectionsBus
    6 -> Icons.Default.Train
    8 -> Icons.Default.Terrain
    else -> Icons.Default.Explore
}
private fun downsampleSamples(
    samples: List<id.morepp.mtrack.data.JourneySample>,
    maximum: Int
): List<id.morepp.mtrack.data.JourneySample> {
    val safeMaximum = maximum.coerceAtLeast(2)
    if (samples.size <= safeMaximum) return samples
    val lastIndex = samples.lastIndex
    val required = samples.indices.filter { it == 0 || it == lastIndex || samples[it].routeBreakBefore }
    val keptRequired = if (required.size <= safeMaximum) {
        required
    } else {
        List(safeMaximum) { index ->
            required[(index * required.lastIndex / (safeMaximum - 1.0)).toInt().coerceIn(0, required.lastIndex)]
        }.distinct()
    }
    val remaining = (safeMaximum - keptRequired.size).coerceAtLeast(0)
    val candidates = samples.indices.filterNot { it in keptRequired }
    val extras = if (remaining == 0 || candidates.isEmpty()) emptyList() else {
        List(remaining) { index ->
            candidates[(index * candidates.lastIndex / (remaining - 1.0).coerceAtLeast(1.0)).toInt().coerceIn(0, candidates.lastIndex)]
        }
    }
    return (keptRequired + extras).distinct().sorted().take(safeMaximum).map(samples::get)
}

private fun distanceText(meters: Double, units: String): String =
    if (units == "imperial") "%.2f mi".format(Locale.US, meters / 1_609.344)
    else "%.2f km".format(Locale.US, meters / 1_000.0)

private fun speedText(metersPerSecond: Double, units: String): String =
    if (units == "imperial") "%.1f mph".format(Locale.US, metersPerSecond * 2.236936)
    else "%.1f km/h".format(Locale.US, metersPerSecond * 3.6)

private fun elevationText(meters: Double, units: String): String =
    if (units == "imperial") "%.0f ft".format(Locale.US, meters * 3.28084)
    else "%.0f m".format(Locale.US, meters)

private fun gpsStatusLabel(status: Int, language: String) = when (status) {
    -1 -> tr("Tidak aktif", "Not active", language)
    1 -> tr("Baik", "Good", language)
    2 -> tr("Lemah", "Weak", language)
    3 -> tr("Tidak tersedia", "Unavailable", language)
    else -> tr("Mencari sinyal", "Acquiring", language)
}
private fun statusLabel(status: Int, language: String) = when (status) {
    1 -> tr("MEREKAM", "TRACKING", language)
    2 -> tr("DIJEDA", "PAUSED", language)
    3 -> tr("JEDA OTOMATIS", "AUTO PAUSED", language)
    4 -> tr("SELESAI", "FINISHED", language)
    else -> tr("SIAP", "READY", language)
}
private fun statusColor(status: Int) = when (status) {
    1 -> Color(0xFF22C55E)
    2, 3 -> Color(0xFFF59E0B)
    4 -> Color(0xFF78909C)
    else -> Red
}
private fun formatDuration(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1_000
    return "%02d:%02d:%02d".format(seconds / 3_600, (seconds % 3_600) / 60, seconds % 60)
}
private fun isEnglish(language: String) = language == "en" || (language == "system" && Locale.getDefault().language.startsWith("en"))
private fun tr(id: String, en: String, language: String) = if (isEnglish(language)) en else id
