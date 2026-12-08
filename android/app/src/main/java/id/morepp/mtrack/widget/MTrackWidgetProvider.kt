package id.morepp.mtrack.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import id.morepp.mtrack.MainActivity
import id.morepp.mtrack.R
import id.morepp.mtrack.tracking.TrackingState
import java.util.Locale

class MTrackWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { updateOne(context, manager, it) }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MTrackWidgetProvider::class.java))
            ids.forEach { updateOne(context, manager, it) }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val state = TrackingState.read(context)
            val views = RemoteViews(context.packageName, R.layout.widget_mtrack)
            val status = when (state.status) {
                1 -> context.getString(R.string.widget_tracking)
                2 -> context.getString(R.string.widget_paused)
                3 -> context.getString(R.string.widget_auto_paused)
                else -> context.getString(R.string.widget_idle)
            }
            views.setTextViewText(R.id.widget_status, status)
            val imperial = context.getSharedPreferences("mtrack_tracking", Context.MODE_PRIVATE).getString("units", "metric") == "imperial"
            views.setTextViewText(
                R.id.widget_distance,
                if (imperial) "%.2f mi".format(Locale.US, state.distanceM / 1_609.344)
                else "%.2f km".format(Locale.US, state.distanceM / 1_000.0)
            )
            views.setTextViewText(R.id.widget_duration, formatDuration(state.totalMs))
            views.setTextViewText(
                R.id.widget_speed,
                state.currentSpeedMps?.let { if (imperial) "%.1f mph".format(Locale.US, it * 2.236936) else "%.1f km/h".format(Locale.US, it * 3.6) }
                    ?: context.getString(R.string.widget_speed_unavailable)
            )
            views.setTextViewText(
                R.id.widget_average,
                state.averageSpeedMps?.let { if (imperial) "%.1f mph".format(Locale.US, it * 2.236936) else "%.1f km/h".format(Locale.US, it * 3.6) }
                    ?: context.getString(R.string.widget_speed_unavailable)
            )
            val open = PendingIntent.getActivity(
                context, id, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            manager.updateAppWidget(id, views)
        }

        private fun formatDuration(milliseconds: Long): String {
            val seconds = milliseconds.coerceAtLeast(0) / 1_000
            val hours = seconds / 3_600
            val minutes = (seconds % 3_600) / 60
            val remainder = seconds % 60
            return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, remainder)
            else "%02d:%02d".format(minutes, remainder)
        }
    }
}
