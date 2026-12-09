package id.morepp.mtrack.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import id.morepp.mtrack.data.JourneyRecord
import id.morepp.mtrack.data.JourneySample
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

object JourneyReportExporter {
    fun writePdf(output: OutputStream, journey: JourneyRecord, samples: List<JourneySample>, units: String = "metric") {
        val document = PdfDocument()
        val info = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = document.startPage(info)
        drawReport(page.canvas, 595f, 842f, journey, samples, units, compact = false)
        document.finishPage(page)
        document.writeTo(output)
        document.close()
    }

    fun createShareImage(journey: JourneyRecord, samples: List<JourneySample>, units: String = "metric"): Bitmap {
        val bitmap = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
        drawReport(Canvas(bitmap), 1080f, 1350f, journey, samples, units, compact = true)
        return bitmap
    }

    private fun drawReport(
        canvas: Canvas,
        width: Float,
        height: Float,
        journey: JourneyRecord,
        samples: List<JourneySample>,
        units: String,
        compact: Boolean
    ) {
        canvas.drawColor(0xFF101010.toInt())
        val scale = width / 595f
        fun paint(color: Int, size: Float, bold: Boolean = false): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size * scale
                typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
            }
        val white = paint(0xFFFFFFFF.toInt(), 18f, true)
        val muted = paint(0xFFB0B0B0.toInt(), 10f)
        val red = paint(0xFFE53935.toInt(), 13f, true)
        val metric = paint(0xFFFFFFFF.toInt(), 24f, true)
        val left = 34f * scale
        var y = 48f * scale
        canvas.drawText("MTrack", left, y, red)
        y += 30f * scale
        val title = journey.name.take(45)
        canvas.drawText(title, left, y, white)
        y += 22f * scale
        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
            .format(Date(journey.startedAt))
        canvas.drawText(date, left, y, muted)
        y += 18f * scale
        canvas.drawText(
            if (journey.isImported) "Source: Imported GPX" else "Source: MTrack GPS recording",
            left,
            y,
            muted
        )
        y += 18f * scale
        journey.endedAt?.let {
            val endDate = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault()).format(Date(it))
            canvas.drawText("Finished: $endDate", left, y, muted)
            y += 18f * scale
        }
        y += 18f * scale

        val distanceKm = if (units == "imperial") "%.2f mi".format(Locale.US, journey.distanceM / 1_609.344) else "%.2f km".format(Locale.US, journey.distanceM / 1_000.0)
        val duration = formatDuration(journey.totalMs)
        canvas.drawText(distanceKm, left, y, metric)
        canvas.drawText(duration, left + 240f * scale, y, metric)
        y += 22f * scale
        canvas.drawText("DISTANCE", left, y, muted)
        canvas.drawText("DURATION", left + 240f * scale, y, muted)
        y += 34f * scale

        val metrics = listOf(
            "Moving time" to formatDuration(journey.movingMs),
            "Stopped time" to formatDuration(journey.stoppedMs),
            "Paused time" to formatDuration(journey.pausedMs),
            "Average speed (moving)" to (journey.averageSpeedMovingMps?.let { formatSpeed(it, units) } ?: "Unavailable"),
            "Average speed (total)" to (journey.averageSpeedTotalMps?.let { formatSpeed(it, units) } ?: "Unavailable"),
            "Maximum speed" to (journey.maxSpeedMps?.let { formatSpeed(it, units) } ?: "Unavailable"),
            "Elevation gain" to (journey.elevationGainM?.let { if (units == "imperial") "%.0f ft".format(Locale.US, it * 3.28084) else "%.0f m".format(Locale.US, it) } ?: "Unavailable"),
            "Calories estimate (generic reference)" to (journey.caloriesEstimate?.let { "%.0f kcal".format(Locale.US, it) } ?: "Unavailable")
        )
        metrics.forEach { (label, value) ->
            canvas.drawText(label, left, y, muted)
            canvas.drawText(value, left + 260f * scale, y, white)
            y += 24f * scale
        }
        y += 14f * scale
        canvas.drawText("RECORDED ROUTE", left, y, red)
        y += 14f * scale
        val routeHeight = if (compact) 420f * scale else 340f * scale
        val routeRect = RectF(left, y, width - left, min(height - 42f * scale, y + routeHeight))
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B1B1B.toInt() }
        canvas.drawRoundRect(routeRect, 14f * scale, 14f * scale, bg)
        drawRoute(canvas, routeRect, samples, scale)
        canvas.drawText("Start  •  End", left, min(height - 18f * scale, routeRect.bottom + 22f * scale), muted)
    }

    private fun drawRoute(canvas: Canvas, rect: RectF, samples: List<JourneySample>, scale: Float) {
        val valid = samples.filter { (it.validationStatus == "accepted" || it.validationStatus == "imported") && it.latitude.isFinite() && it.longitude.isFinite() }
        if (valid.size < 2) return
        val minLat = valid.minOf { it.latitude }
        val maxLat = valid.maxOf { it.latitude }
        val minLon = valid.minOf { it.longitude }
        val maxLon = valid.maxOf { it.longitude }
        val latSpan = max(maxLat - minLat, 0.00001)
        val lonSpan = max(maxLon - minLon, 0.00001)
        val pad = 24f * scale
        val usableW = max(1f, rect.width() - pad * 2)
        val usableH = max(1f, rect.height() - pad * 2)
        val path = Path()
        val stride = max(1, valid.size / 2_000)
        var hasPathPoint = false
        valid.forEachIndexed { index, point ->
            if (index % stride != 0 && index != valid.lastIndex && !point.routeBreakBefore) return@forEachIndexed
            val x = rect.left + pad + ((point.longitude - minLon) / lonSpan).toFloat() * usableW
            val y = rect.bottom - pad - ((point.latitude - minLat) / latSpan).toFloat() * usableH
            if (!hasPathPoint || point.routeBreakBefore) path.moveTo(x, y) else path.lineTo(x, y)
            hasPathPoint = true
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE53935.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3.5f * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path, line)
        val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val start = valid.first()
        val end = valid.last()
        fun pointXY(point: JourneySample): Pair<Float, Float> =
            (rect.left + pad + ((point.longitude - minLon) / lonSpan).toFloat() * usableW) to
                (rect.bottom - pad - ((point.latitude - minLat) / latSpan).toFloat() * usableH)
        pointXY(start).let { canvas.drawCircle(it.first, it.second, 5f * scale, marker) }
        pointXY(end).let { canvas.drawCircle(it.first, it.second, 5f * scale, marker) }
    }

    private fun formatSpeed(metersPerSecond: Double, units: String): String =
        if (units == "imperial") "%.1f mph".format(Locale.US, metersPerSecond * 2.236936)
        else "%.1f km/h".format(Locale.US, metersPerSecond * 3.6)

    private fun formatDuration(milliseconds: Long): String {
        val totalSeconds = milliseconds.coerceAtLeast(0) / 1_000
        val hours = totalSeconds / 3_600
        val minutes = (totalSeconds % 3_600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) "%dh %02dm".format(hours, minutes) else "%dm %02ds".format(minutes, seconds)
    }
}
