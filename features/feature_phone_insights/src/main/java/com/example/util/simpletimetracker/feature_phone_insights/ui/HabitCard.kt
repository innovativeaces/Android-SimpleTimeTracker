package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.view.Gravity
import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitMath
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitSummary
import java.time.Instant
import java.time.ZoneId

/** Top card of the dashboard: friendly greeting, streak, one-line insight and a big way into the timers. */
object HabitCard {

    fun render(ui: Ui, container: LinearLayout, summary: HabitSummary, nowMs: Long, zone: ZoneId, onOpenTimers: () -> Unit) {
        val body = ui.card(container)
        val hour = Instant.ofEpochMilli(nowMs).atZone(zone).hour
        val header = LinearLayout(ui.context).apply { gravity = Gravity.CENTER_VERTICAL }
        val texts = LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        texts.addView(ui.text(HabitMath.greeting(hour), Ui.TITLE, bold = true))
        texts.addView(ui.muted(summary.insight, Ui.BODY))
        header.addView(texts)
        header.addView(ui.chip(summary.streakLabel, ui.streakColor))
        body.addView(header)
        body.addView(ui.spacer(Ui.SPACE_3))
        body.addView(ui.primaryButton(ui.context.getString(R.string.pi_habit_open_timers), onOpenTimers))
    }
}
