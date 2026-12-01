package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Home-screen widget: today's phone time, unlocks and the top three apps. Reads only stored data, on the phone. */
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
            val rows = intArrayOf(R.id.piWidgetApp1, R.id.piWidgetApp2, R.id.piWidgetApp3)
            val top = snapshot.apps.sortedByDescending { it.totalMs }.take(TOP_APPS)
            rows.forEachIndexed { i, id ->
                val usage = top.getOrNull(i)
                views.setTextViewText(id, usage?.let { info.label(it.packageName) + "  " + Formatters.duration(it.totalMs) } ?: "")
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
