package com.example.util.simpletimetracker.feature_phone_insights.report

import com.example.util.simpletimetracker.feature_phone_insights.domain.DaySummary
import com.example.util.simpletimetracker.feature_phone_insights.domain.EntryKind
import com.example.util.simpletimetracker.feature_phone_insights.domain.OffPhone
import com.example.util.simpletimetracker.feature_phone_insights.domain.FocusResult
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.Timeline
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimelineEntry

data class DayApp(
    val packageName: String,
    val name: String,
    val category: String,
    val totalMs: Long,
    val opens: Int,
)

data class CategoryTotal(val name: String, val ms: Long)

data class HiddenSummary(val apps: Int, val ms: Long) {
    val isEmpty: Boolean get() = apps == 0
    val text: String get() = "Hidden: $apps app${if (apps == 1) "" else "s"}, ${Formatters.duration(ms)}"
}

/** Everything one daily (or "today so far") report shows. Built once, then redacted, then drawn. */
data class DayReport(
    val title: String,
    val updatedText: String?,
    val fromMs: Long,
    val toMs: Long,
    val screenMs: Long,
    val unlocks: Int,
    val focus: FocusResult,
    val trackedMs: Long,
    val timeline: List<TimelineEntry>,
    /** Every app used for a minute or more. No cap. */
    val apps: List<DayApp>,
    /** Apps used for under a minute, on one line. */
    val alsoOpened: List<DayApp>,
    val categories: List<CategoryTotal>,
    val unaccountedMs: Long,
    val hidden: HiddenSummary = HiddenSummary(0, 0L),
    val showTimes: Boolean = true,
    /** Last 7 Sutra days: the timeline holds one row per day. */
    val isWeekly: Boolean = false,
    /** Phone use, off-phone activities and not-recorded time for one day. Null on the weekly report. */
    val summary: DaySummary? = null,
) {
    val hasContent: Boolean get() = timeline.any { it.kind != EntryKind.NO_DATA } || apps.isNotEmpty()
}

data class DayReportParams(
    val title: String,
    val updatedText: String?,
    val fromMs: Long,
    val toMs: Long,
    val screenMs: Long,
    val unlocks: Int,
    val focus: FocusResult,
    val timeline: Timeline,
    val apps: List<DayApp>,
    val isWeekly: Boolean = false,
    val trackedMsOverride: Long = 0L,
)

object DayReportBuilder {

    const val SHORT_USE_MS = 60_000L

    fun build(p: DayReportParams): DayReport {
        val sorted = p.apps.sortedByDescending { it.totalMs }
        val rows = sorted.filter { it.totalMs >= SHORT_USE_MS }
        val short = sorted.filter { it.totalMs < SHORT_USE_MS }
        val categories = sorted.groupBy { it.category }
            .map { (name, list) -> CategoryTotal(name, list.sumOf { it.totalMs }) }
            .sortedByDescending { it.ms }
        val tracked = if (p.isWeekly) p.trackedMsOverride else p.timeline.entries.filter { it.kind == EntryKind.ACTIVITY }.sumOf { it.durationMs }
        return DayReport(
            title = p.title,
            updatedText = p.updatedText,
            fromMs = p.fromMs,
            toMs = p.toMs,
            screenMs = p.screenMs,
            unlocks = p.unlocks,
            focus = p.focus,
            trackedMs = tracked,
            timeline = p.timeline.entries,
            apps = rows,
            alsoOpened = short,
            categories = categories,
            unaccountedMs = p.timeline.unaccountedMs,
            isWeekly = p.isWeekly,
            summary = if (p.isWeekly) null else OffPhone.summarize(p.timeline.entries, p.fromMs, p.toMs, p.screenMs),
        )
    }
}
