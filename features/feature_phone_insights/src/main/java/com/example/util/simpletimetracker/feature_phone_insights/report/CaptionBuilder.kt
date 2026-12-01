package com.example.util.simpletimetracker.feature_phone_insights.report

import com.example.util.simpletimetracker.feature_phone_insights.domain.EntryKind
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimelineEntry

/** The text that goes with the report pictures. Never longer than [MAX_CHARS], so WhatsApp shows all of it. */
object CaptionBuilder {

    const val MAX_CHARS = 900
    private const val TOP_APPS = 5
    private const val ELLIPSIS = "..."

    fun build(report: DayReport): String {
        val head = buildString {
            append("Sutra report\n")
            append(report.title).append('\n')
            report.updatedText?.let { append(it).append('\n') }
            append("Screen time ").append(Formatters.duration(report.screenMs))
            append(" | ").append(report.unlocks).append(" unlocks")
            append(" | Focus ").append(report.focus.stretches)
            if (report.trackedMs > 0) append(" | Tracked ").append(Formatters.duration(report.trackedMs))
        }
        val tail = buildString {
            val top = report.apps.take(TOP_APPS)
            if (top.isNotEmpty()) {
                append("\nTop apps: ").append(top.joinToString(", ") { it.name + " " + Formatters.duration(it.totalMs) })
            }
            if (!report.hidden.isEmpty) append('\n').append(report.hidden.text)
        }
        val budget = MAX_CHARS - head.length - tail.length - RESERVE
        val lines = report.timeline.filter { it.kind != EntryKind.NO_DATA }.map { line(it, report.showTimes, report.isWeekly) }
        val body = fit(lines, budget)
        return (head + body + tail).let { if (it.length <= MAX_CHARS) it else it.take(MAX_CHARS - ELLIPSIS.length) + ELLIPSIS }
    }

    private fun fit(lines: List<String>, budget: Int): String {
        if (lines.isEmpty() || budget <= 0) return ""
        val sb = StringBuilder("\n\n")
        var used = sb.length
        var shown = 0
        for (line in lines) {
            val add = line.length + 1
            if (used + add > budget) break
            sb.append(line).append('\n')
            used += add
            shown++
        }
        val left = lines.size - shown
        if (left > 0) sb.append("+").append(left).append(" more")
        return sb.toString().trimEnd()
    }

    private fun line(e: TimelineEntry, showTimes: Boolean, weekly: Boolean): String {
        val label = when {
            weekly -> e.title
            e.kind == EntryKind.PHONE -> "Phone " + Formatters.duration(e.durationMs)
            else -> e.title
        }
        return if (showTimes) IndiaTime.timeShort(e.startMs) + "-" + IndiaTime.timeShort(e.endMs) + " " + label
        else label + " " + Formatters.duration(e.durationMs)
    }

    private const val RESERVE = 16
}
