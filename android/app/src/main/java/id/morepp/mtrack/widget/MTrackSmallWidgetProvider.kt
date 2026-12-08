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

class MTrackSmallWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { updateOne(context, manager, it) }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MTrackSmallWidgetProvider::class.java))
            ids.forEach { updateOne(context, manager, it) }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val state = TrackingState.read(context)
            val views = RemoteViews(context.packageName, R.layout.widget_mtrack_small)
            val status = when (state.status) {
                1 -> context.getString(R.string.widget_tracking)
                2 -> context.getString(R.string.widget_paused)
                3 -> context.getString(R.string.widget_auto_paused)
                else -> context.getString(R.string.widget_idle)
            }
            views.setTextViewText(R.id.small_widget_status, status)
            val imperial = context.getSharedPreferences("mtrack_tracking", Context.MODE_PRIVATE).getString("units", "metric") == "imperial"
            views.setTextViewText(
                R.id.small_widget_distance,
                if (imperial) "%.2f mi".format(Locale.US, state.distanceM / 1_609.344)
                else "%.2f km".format(Locale.US, state.distanceM / 1_000.0)
            )
            val seconds = state.totalMs.coerceAtLeast(0) / 1_000
            views.setTextViewText(R.id.small_widget_duration, "%02d:%02d:%02d".format(seconds / 3_600, (seconds % 3_600) / 60, seconds % 60))
            val open = PendingIntent.getActivity(
                context, id + 20_000, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.small_widget_root, open)
            manager.updateAppWidget(id, views)
        }
    }
}
