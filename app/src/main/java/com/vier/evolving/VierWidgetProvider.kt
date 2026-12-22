package com.vier.evolving

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale
import kotlin.concurrent.thread

class VierWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, VierWidgetProvider::class.java))
            onUpdate(context, manager, ids)
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_vier)

        // Tap widget -> open Vier Evolving app
        val openIntent = Intent(context, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            context, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widgetRoot, openPending)

        // Tap refresh -> reload JSON from Apps Script
        val refreshIntent = Intent(context, VierWidgetProvider::class.java).apply {
            action = ACTION_REFRESH
        }
        val refreshPending = PendingIntent.getBroadcast(
            context, 1, refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.btnRefreshWidget, refreshPending)

        val baseUrl = MainActivity.getSavedWebAppUrl(context)
        if (baseUrl.isBlank()) {
            views.setTextViewText(R.id.txtWidgetTitle, "Vier Evolving")
            views.setTextViewText(R.id.txtWidgetStreak, "🔥 -")
            views.setTextViewText(R.id.txtWidgetHabit, "🌿 -")
            views.setTextViewText(R.id.txtWidgetSaldo, "Rp -")
            views.setTextViewText(R.id.txtWidgetTodo, "Ketuk untuk tempel URL Apps Script")
            appWidgetManager.updateAppWidget(appWidgetId, views)
            return
        }

        val sep = if (baseUrl.contains("?")) "&" else "?"
        val widgetUrl = "${baseUrl}${sep}action=widget"

        thread {
            try {
                val conn = (URL(widgetUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)

                val level = json.optInt("level", 1)
                val xp = json.optInt("xp", 0)
                val streak = json.optInt("streak", 0)
                val habit = json.optString("habitProgress", "0/0")
                val nextTodo = json.optString("nextTodo", "Semua tugas beres!")
                val saldo = json.optLong("saldo", 0L)
                val saldoRp = "Rp " + NumberFormat.getNumberInstance(Locale("id", "ID")).format(saldo)

                views.setTextViewText(R.id.txtWidgetTitle, "Vier Evolving • Lv $level ($xp XP)")
                views.setTextViewText(R.id.txtWidgetStreak, "🔥 ${streak}h")
                views.setTextViewText(R.id.txtWidgetHabit, "🌿 $habit")
                views.setTextViewText(R.id.txtWidgetSaldo, saldoRp)
                views.setTextViewText(R.id.txtWidgetTodo, "🎯 $nextTodo")
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (_: Exception) {
                views.setTextViewText(R.id.txtWidgetTodo, "Ketuk ↻ untuk memuat ulang data")
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.vier.evolving.ACTION_REFRESH_WIDGET"
    }
}
