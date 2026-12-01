package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitBridge
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Home-screen widget (the only one): today's phone time, unlocks, top three apps and the running timer. Reads only stored data, on the phone. */
class SutraTodayWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val views = buildViews(app)
                appWidgetIds.forEach { manager.updateAppWidget(it, views) }
            } catch (e: Exception) {
                // Keep the previous content on screen; the next update tries again.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TOP_APPS = 3
        private const val DAY_MS = 86_400_000L

        /** Called after each background collection so the widget never lags far behind. */
        suspend fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, SutraTodayWidget::class.java))
            if (ids.isEmpty()) return
            val views = buildViews(app)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private suspend fun buildViews(context: Context): RemoteViews {
            val now = System.currentTimeMillis()
            val from = IndiaTime.startOfDay(now)
            val repo = InsightsGraph.repository(context)
            val snapshot = repo.snapshot(from, from + DAY_MS, now, IndiaTime.ZONE)
            val info = AppInfoProvider.create(context, repo)
            val views = RemoteViews(context.packageName, R.layout.pi_widget_today)
            views.setTextViewText(R.id.piWidgetTotal, Formatters.duration(snapshot.screen.totalScreenMs))
            views.setTextViewText(R.id.piWidgetUnlocks, "${snapshot.screen.unlocks} unlocks")
            val apps = intArrayOf(R.id.piWidgetApp1, R.id.piWidgetApp2, R.id.piWidgetApp3)
            val times = intArrayOf(R.id.piWidgetTime1, R.id.piWidgetTime2, R.id.piWidgetTime3)
            val ranks = intArrayOf(R.id.piWidgetRank1, R.id.piWidgetRank2, R.id.piWidgetRank3)
            val top = snapshot.apps.sortedByDescending { it.totalMs }.take(TOP_APPS)
            apps.indices.forEach { i ->
                val usage = top.getOrNull(i)
                views.setTextViewText(apps[i], usage?.let { info.label(it.packageName) } ?: if (i == 0) "No app use yet" else "")
                views.setTextViewText(times[i], usage?.let { Formatters.duration(it.totalMs) } ?: "")
                views.setViewVisibility(ranks[i], if (usage != null) View.VISIBLE else View.INVISIBLE)
            }
            val running = runCatching { HabitBridge.blocks(from, now).filter { it.running }.maxByOrNull { it.startMs } }.getOrNull()
            if (running != null) {
                views.setViewVisibility(R.id.piWidgetTimer, View.VISIBLE)
                views.setTextViewText(R.id.piWidgetTimerName, running.name)
                val base = SystemClock.elapsedRealtime() - (now - running.startMs).coerceAtLeast(0L)
                views.setChronometer(R.id.piWidgetTimerClock, base, null, true)
            } else {
                views.setViewVisibility(R.id.piWidgetTimer, View.GONE)
                views.setChronometer(R.id.piWidgetTimerClock, SystemClock.elapsedRealtime(), null, false)
            }
            val open = Intent(context, PhoneInsightsActivity::class.java)
            views.setOnClickPendingIntent(
                R.id.piWidgetRoot,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            return views
        }
    }
}
