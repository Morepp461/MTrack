package id.morepp.mtrack.ui

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.morepp.mtrack.data.RoutePoint
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.max

private interface MapConnectivityChecker {
    fun isOnline(context: Context): Boolean
}

private object DefaultMapConnectivityChecker : MapConnectivityChecker {
    override fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

private fun mapText(id: String, en: String, language: String): String {
    val english = language == "en" ||
        (language == "system" && java.util.Locale.getDefault().language.startsWith("en"))
    return if (english) en else id
}

@Composable
fun RouteMapView(
    points: List<RoutePoint>,
    isLiveTracking: Boolean,
    language: String,
    modifier: Modifier = Modifier,
    currentLat: Double? = null,
    currentLon: Double? = null
) {
    val context = LocalContext.current
    val online = remember(points.size, isLiveTracking) {
        DefaultMapConnectivityChecker.isOnline(context)
    }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var osmFailed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                RoundedCornerShape(20.dp)
            )
            .testTag("route_map_container")
    ) {
        if (online && !osmFailed) {
            OsmMapContainer(
                points = points,
                isLiveTracking = isLiveTracking,
                currentLat = currentLat,
                currentLon = currentLon,
                recenterTrigger = recenterTrigger,
                onMapFailure = { osmFailed = true },
                language = language,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            OfflineVectorRouteMap(
                points = points,
                isLiveTracking = isLiveTracking,
                currentLat = currentLat,
                currentLon = currentLon,
                language = language,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (!online || osmFailed) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        mapText("Peta offline", "Offline map", language),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (points.isNotEmpty() || (currentLat != null && currentLon != null)) {
            FilledTonalIconButton(
                onClick = { recenterTrigger++ },
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).size(48.dp)
                    .testTag("map_recenter_button")
            ) {
                Icon(
                    Icons.Filled.MyLocation,
                    contentDescription = mapText("Pusatkan peta", "Recenter map", language)
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
        ) {
            Text(
                "© OpenStreetMap contributors",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun OsmMapContainer(
    points: List<RoutePoint>,
    isLiveTracking: Boolean,
    currentLat: Double?,
    currentLon: Double?,
    recenterTrigger: Int,
    onMapFailure: () -> Unit,
    language: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val startLabel = mapText("Titik awal", "Start", language)
    val endLabel = mapText(
        if (isLiveTracking) "Lokasi terbaru" else "Titik akhir",
        if (isLiveTracking) "Latest location" else "End",
        language
    )
    val mapView = remember {
        runCatching {
            org.osmdroid.config.Configuration.getInstance().userAgentValue =
                "MTrack/0.1.0 (+https://github.com/Morepp461/MTrack)"
            MapView(context).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                controller.setZoom(16.0)
            }
        }.onFailure { onMapFailure() }.getOrNull()
    }

    if (mapView == null) {
        OfflineVectorRouteMap(points, isLiveTracking, currentLat, currentLon, language, modifier)
        return
    }

    DisposableEffect(mapView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    var framedRouteKey by remember(mapView) { mutableIntStateOf(Int.MIN_VALUE) }
    val routeKey = points.hashCode()
    AndroidView(
        factory = { mapView },
        update = { map ->
            map.overlays.clear()
            val geoPoints = points.map { GeoPoint(it.latitude, it.longitude) }
            val routeSegments = mutableListOf<MutableList<GeoPoint>>()
            points.forEachIndexed { index, point ->
                if (index == 0 || point.breakBefore) routeSegments.add(mutableListOf())
                routeSegments.last().add(geoPoints[index])
            }
            routeSegments.filter { it.size >= 2 }.forEach { segment ->
                val line = Polyline(map).apply {
                    setPoints(segment)
                    outlinePaint.color = AndroidColor.parseColor("#E53935")
                    outlinePaint.strokeWidth = 10f
                    outlinePaint.strokeCap = AndroidPaint.Cap.ROUND
                    outlinePaint.strokeJoin = AndroidPaint.Join.ROUND
                }
                map.overlays.add(line)
            }

            if (geoPoints.isNotEmpty()) {
                map.overlays.add(Marker(map).apply {
                    position = geoPoints.first()
                    title = startLabel
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                })
                map.overlays.add(Marker(map).apply {
                    position = geoPoints.last()
                    title = endLabel
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                })
            } else if (currentLat != null && currentLon != null) {
                map.overlays.add(Marker(map).apply {
                    position = GeoPoint(currentLat, currentLon)
                    title = endLabel
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                })
            }

            if (isLiveTracking) {
                val target = geoPoints.lastOrNull()
                    ?: if (currentLat != null && currentLon != null) GeoPoint(currentLat, currentLon) else null
                target?.let {
                    map.controller.animateTo(it)
                    if (map.zoomLevelDouble < 15.0) map.controller.setZoom(16.5)
                }
            } else if (geoPoints.size >= 2 && framedRouteKey != routeKey) {
                runCatching {
                    val bounds = BoundingBox.fromGeoPointsSafe(geoPoints)
                    map.post { runCatching { map.zoomToBoundingBox(bounds, true, 64) } }
                }
                framedRouteKey = routeKey
            } else if (geoPoints.size == 1 && framedRouteKey != routeKey) {
                map.controller.setCenter(geoPoints.first())
                map.controller.setZoom(16.5)
                framedRouteKey = routeKey
            }

            if (recenterTrigger > 0) {
                if (!isLiveTracking && geoPoints.size >= 2) {
                    runCatching {
                        map.zoomToBoundingBox(BoundingBox.fromGeoPointsSafe(geoPoints), true, 64)
                    }
                } else {
                    val target = geoPoints.lastOrNull()
                        ?: if (currentLat != null && currentLon != null) GeoPoint(currentLat, currentLon) else null
                    target?.let { map.controller.animateTo(it) }
                }
            }
            map.invalidate()
        },
        modifier = modifier
    )
}

@Composable
fun OfflineVectorRouteMap(
    points: List<RoutePoint>,
    isLiveTracking: Boolean,
    currentLat: Double? = null,
    currentLon: Double? = null,
    language: String,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val routeColor = Color(0xFFE53935)
    val startColor = Color(0xFF22C55E)
    val endColor = Color(0xFFEF4444)

    Box(modifier = modifier) {
        if (points.isEmpty() && (currentLat == null || currentLon == null)) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Text(
                    mapText("Belum ada titik rute", "No route points yet", language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 48.dp.toPx()
                var x = 0f
                while (x <= size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }

                val coordinates = if (points.isNotEmpty()) {
                    points.map { it.latitude to it.longitude }
                } else {
                    listOf(currentLat!! to currentLon!!)
                }
                val minLat = coordinates.minOf { it.first }
                val maxLat = coordinates.maxOf { it.first }
                val minLon = coordinates.minOf { it.second }
                val maxLon = coordinates.maxOf { it.second }
                val latSpan = max(maxLat - minLat, 0.0004)
                val lonSpan = max(maxLon - minLon, 0.0004)
                val padding = 36.dp.toPx()
                val drawWidth = (size.width - padding * 2).coerceAtLeast(10f)
                val drawHeight = (size.height - padding * 2).coerceAtLeast(10f)
                val offsets = coordinates.map { (lat, lon) ->
                    val nx = ((lon - minLon) / lonSpan).toFloat()
                    val ny = 1f - ((lat - minLat) / latSpan).toFloat()
                    Offset(padding + nx * drawWidth, padding + ny * drawHeight)
                }

                if (points.size >= 2) {
                    val path = Path()
                    points.forEachIndexed { index, point ->
                        val offset = offsets[index]
                        if (index == 0 || point.breakBefore) path.moveTo(offset.x, offset.y)
                        else path.lineTo(offset.x, offset.y)
                    }
                    drawPath(
                        path,
                        routeColor.copy(alpha = 0.25f),
                        style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path,
                        routeColor,
                        style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                val first = offsets.first()
                drawCircle(Color.White, radius = 11f, center = first)
                drawCircle(startColor, radius = 8f, center = first)
                val last = offsets.last()
                if (isLiveTracking) drawCircle(endColor.copy(alpha = 0.28f), radius = 20f, center = last)
                drawCircle(Color.White, radius = 11f, center = last)
                drawCircle(endColor, radius = 8f, center = last)
            }
        }
    }
}
