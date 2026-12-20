package com.nelovime.alternativesky.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.nelovime.alternativesky.MainActivity
import com.nelovime.alternativesky.R
import com.nelovime.alternativesky.data.AlertLevel
import com.nelovime.alternativesky.data.SettingsStore
import com.nelovime.alternativesky.notifications.BackgroundMonitor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SkyWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateSingleWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            BackgroundMonitor.enqueueImmediateCheck(context)
            updateAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.nelovime.alternativesky.widget.ACTION_REFRESH"

        fun updateAll(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(ComponentName(appCtx, SkyWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                ids.forEach { id -> updateSingleWidget(appCtx, manager, id) }
            }
            SkyTileService.requestUpdate(appCtx)
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val store = SettingsStore.get(context)
            val summary = store.loadWidgetSummary()
            val newYear = store.current().newYearModeEnabled
            val views = RemoteViews(context.packageName, R.layout.widget_sky_status)
            views.setTextViewText(
                R.id.widget_brand,
                if (newYear) "❄ alternative.sky" else "alternative.sky"
            )

            val statusColor = when {
                summary.severity >= AlertLevel.CRITICAL.severity -> Color.parseColor("#FF7A8A")
                summary.severity >= AlertLevel.UAV_DANGER.severity -> Color.parseColor("#D98FFF")
                summary.severity >= AlertLevel.ATTENTION.severity -> Color.parseColor("#F5C46B")
                summary.severity >= AlertLevel.AIRPORT_CARPET.severity -> Color.parseColor("#8AB8FF")
                else -> Color.parseColor("#C7B8FF")
            }

            views.setTextViewText(R.id.widget_city_status, "${summary.cityName} · ${summary.statusLabel}")
            views.setTextColor(R.id.widget_city_status, statusColor)
            views.setTextViewText(R.id.widget_detail, summary.detailLine)
            views.setTextViewText(R.id.widget_active_count, "Регионов: ${summary.activeRegionsCount}")
            views.setTextViewText(R.id.widget_airports_count, "Ковёр: ${summary.closedAirportsCount}")

            val timeText = if (summary.updatedAtMillis > 0L) {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(summary.updatedAtMillis))
            } else {
                "--:--"
            }
            views.setTextViewText(R.id.widget_updated, timeText)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                widgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            val refreshIntent = Intent(context, SkyWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                9100 + widgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

            manager.updateAppWidget(widgetId, views)
        }
    }
}
