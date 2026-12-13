package com.kalkan.guard

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class KalkanWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context, manager, appWidgetIds)
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, KalkanWidgetProvider::class.java))
            if (ids.isNotEmpty()) updateWidgets(context, manager, ids)
        }

        private fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val active = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE).getBoolean(Prefs.ACTIVE, false)
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_kalkan)
                views.setTextViewText(R.id.widget_status, if (active) "Koruma açık" else "Koruma kapalı")
                views.setTextViewText(R.id.widget_description, if (active) "Reklam ve izleyici filtresi çalışıyor" else "DNS korumasını tek dokunuşla yönet")
                views.setTextViewText(R.id.widget_action, if (active) "DURDUR" else "BAŞLAT")
                val intent = Intent(context, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_WIDGET_TOGGLE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pending = PendingIntent.getActivity(context, 4200 + id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                views.setOnClickPendingIntent(R.id.widget_action, pending)
                views.setOnClickPendingIntent(R.id.widget_open, pending)
                manager.updateAppWidget(id, views)
            }
        }
    }
}
