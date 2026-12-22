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
import java.text.SimpleDateFormat
import java.util.Date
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

    private fun fetchFollowingRedirects(startUrl: String): String {
        var currentUrl = startUrl
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("User-Agent", "VierEvolvingAndroid/1.0")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: return ""
                currentUrl = loc
                conn.disconnect()
            } else {
                return conn.inputStream.bufferedReader().use { it.readText() }
            }
        }
        return ""
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_vier)

        val openIntent = Intent(context, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            context, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widgetRoot, openPending)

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
            views.setTextViewText(R.id.txtWidgetSub, "Belum terhubung ke Apps Script")
            views.setTextViewText(R.id.txtWidgetTodo, "Ketuk untuk tempel URL Apps Script")
            appWidgetManager.updateAppWidget(appWidgetId, views)
            return
        }

        val sep = if (baseUrl.contains("?")) "&" else "?"
        val widgetUrl = "${baseUrl}${sep}action=widget"

        thread {
            try {
                val body = fetchFollowingRedirects(widgetUrl).trim()
                if (!body.startsWith("{")) {
                    views.setTextViewText(R.id.txtWidgetSub, "Cek Deploy Apps Script: Who has access = Anyone")
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                    return@thread
                }
                val json = JSONObject(body)
                val level = json.optInt("level", 1)
                val xp = json.optInt("xp", 0)
                val streak = json.optInt("streak", 0)
                val habit = json.optString("habitProgress", "0/0")
                val nextTodo = json.optString("nextTodo", "Semua tugas beres!")
                val saldo = json.optLong("saldo", 0L)
                val saldoRp = "Rp " + NumberFormat.getNumberInstance(Locale("id", "ID")).format(saldo)
                val timeNow = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

                views.setTextViewText(R.id.txtWidgetTitle, "Vier Evolving • Lv $level")
                views.setTextViewText(R.id.txtWidgetSub, "$xp XP • Sync $timeNow")
                views.setTextViewText(R.id.txtWidgetStreak, "🔥 ${streak}h")
                views.setTextViewText(R.id.txtWidgetHabit, "🌿 $habit")
                views.setTextViewText(R.id.txtWidgetSaldo, saldoRp)
                views.setTextViewText(R.id.txtWidgetTodo, "🎯 $nextTodo")
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (_: Exception) {
                views.setTextViewText(R.id.txtWidgetSub, "Gagal sync • ketuk ↻ untuk coba lagi")
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.vier.evolving.ACTION_REFRESH_WIDGET"
    }
}
