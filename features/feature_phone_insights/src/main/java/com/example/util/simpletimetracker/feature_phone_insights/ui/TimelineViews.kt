package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.domain.EntryKind
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimelineEntry
import com.example.util.simpletimetracker.feature_phone_insights.report.DayReport

/** Builds the on-screen day timeline from a [DayReport]. Shared by the Today screen. */
object TimelineViews {

    private const val BAR_DP = 5
    private const val SMALL_MS = 60_000L
    private const val MAX_SUB_APPS = 3

    fun statsRow(ui: Ui, report: DayReport): View {
        val top = Widgets.tileRow(
            ui,
            Widgets.statTile(ui, "Screen time", Formatters.duration(report.screenMs)),
            Widgets.statTile(ui, "Unlocks", report.unlocks.toString()),
        )
        val focus = if (report.focus.stretches == 0) "0" else "${report.focus.stretches} (${Formatters.duration(report.focus.totalMs)})"
        val bottom = Widgets.tileRow(
            ui,
            Widgets.statTile(ui, "Focus stretches", focus),
            Widgets.statTile(ui, "Timers tracked", Formatters.duration(report.trackedMs)),
        )
        return LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            addView(top)
            addView(ui.spacer(Ui.SPACE_3))
            addView(bottom)
        }
    }

    fun entryRow(ui: Ui, entry: TimelineEntry, showTimes: Boolean): View {
        val row = LinearLayout(ui.context).apply {
            setPadding(0, ui.dp(Ui.SPACE_2), 0, ui.dp(Ui.SPACE_2))
        }
        row.addView(
            View(ui.context).apply {
                background = ui.rounded(barColor(ui, entry), BAR_DP / 2)
                layoutParams = LinearLayout.LayoutParams(ui.dp(BAR_DP), LinearLayout.LayoutParams.MATCH_PARENT)
            },
        )
        val col = LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = ui.dp(Ui.SPACE_3) }
        }
        col.addView(ui.text(entry.title, Ui.BODY, bold = true))
        val whenText = if (showTimes) IndiaTime.timeShort(entry.startMs) + " - " + IndiaTime.timeShort(entry.endMs) else ""
        if (whenText.isNotEmpty()) col.addView(ui.muted(whenText))
        extra(entry).forEach { col.addView(ui.muted(it)) }
        row.addView(col)
        row.addView(ui.text(Formatters.duration(entry.durationMs), Ui.BODY, bold = true, color = ui.accent).apply { gravity = Gravity.END })
        return row
    }

    private fun extra(entry: TimelineEntry): List<String> {
        val lines = mutableListOf<String>()
        when (entry.kind) {
            EntryKind.NO_DATA -> lines += "Sutra was paused or the phone was off"
            EntryKind.ACTIVITY -> {
                if (entry.running) lines += "Running now"
                if (entry.tags.isNotEmpty()) lines += entry.tags.joinToString(", ")
                if (entry.comment.isNotEmpty()) lines += entry.comment
            }
            else -> Unit
        }
        if (entry.kind == EntryKind.ACTIVITY || entry.kind == EntryKind.PHONE) {
            val shown = entry.apps.filter { it.ms >= SMALL_MS }
            if (shown.isNotEmpty()) {
                val head = shown.take(MAX_SUB_APPS).joinToString("  ") { it.name + " " + Formatters.duration(it.ms) }
                val more = shown.size - MAX_SUB_APPS
                lines += (if (entry.kind == EntryKind.ACTIVITY) "Phone: " else "") + head + if (more > 0) "  +$more more" else ""
            }
        }
        return lines
    }

    private fun barColor(ui: Ui, entry: TimelineEntry): Int = when (entry.kind) {
        EntryKind.ACTIVITY -> if (entry.colorArgb != 0) entry.colorArgb or OPAQUE else ui.accent
        EntryKind.PHONE -> Color.parseColor("#3D7BFF")
        EntryKind.PLACE -> ui.good
        EntryKind.NO_DATA -> ui.textMuted
    }

    private const val OPAQUE = 0xFF000000.toInt()
}
