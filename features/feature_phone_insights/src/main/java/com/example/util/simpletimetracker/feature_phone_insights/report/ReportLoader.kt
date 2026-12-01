package com.example.util.simpletimetracker.feature_phone_insights.report

import android.content.Context
import com.example.util.simpletimetracker.feature_phone_insights.collector.InsightsCollection
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.domain.FocusCalculator
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import com.example.util.simpletimetracker.feature_phone_insights.domain.NamedSpan
import com.example.util.simpletimetracker.feature_phone_insights.domain.NoDataLog
import com.example.util.simpletimetracker.feature_phone_insights.domain.PlaceTimeline
import com.example.util.simpletimetracker.feature_phone_insights.domain.RawEventType
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimelineBuilder
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimelineInput
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitBridge
import com.example.util.simpletimetracker.feature_phone_insights.ui.AppInfoProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which part of the Sutra day a report covers. */
data class ReportWindow(val dayStartMs: Long, val isToday: Boolean)

/** Builds a [DayReport] from everything Sutra and the time tracker know. Reads fresh data first. */
object ReportLoader {

    private const val DAY_MS = 86_400_000L

    fun windowFor(ms: Long, nowMs: Long): ReportWindow {
        val start = IndiaTime.startOfDay(ms)
        return ReportWindow(start, start == IndiaTime.startOfDay(nowMs))
    }

    suspend fun load(context: Context, window: ReportWindow, nowMs: Long = System.currentTimeMillis()): DayReport =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            // Fresh numbers first, so a report never lags behind the 15 minute background job.
            if (window.isToday) runCatching { InsightsCollection.runAll(app, nowMs) }
            val prefs = InsightsPrefs.get(app)
            val repo = InsightsGraph.repository(app)
            val info = AppInfoProvider.create(app, repo)
            val from = window.dayStartMs
            val to = from + DAY_MS
            val end = minOf(to, nowMs)

            val snapshot = repo.snapshot(from, to, nowMs, IndiaTime.ZONE)
            val blocks = HabitBridge.blocks(from, end)
            val noData = prefs.pausedSpans(nowMs) + NoDataLog.shutdownGaps(snapshot.screenEvents, nowMs)
            val places = if (prefs.gate.isEnabled(FeatureFlag.PLACES)) placeSpans(repo, from, end) else emptyList()
            val timeline = TimelineBuilder.build(
                TimelineInput(
                    fromMs = from,
                    toMs = to,
                    nowMs = nowMs,
                    sessions = snapshot.sessions,
                    blocks = blocks,
                    places = places,
                    noData = noData,
                    labelOf = info::label,
                    categoryOf = { info.category(it).label },
                ),
            )
            val unlocks = snapshot.screenEvents.filter { it.type == RawEventType.UNLOCK }.map { it.timeMs }
            val focus = FocusCalculator.calculate(
                fromMs = from,
                toMs = to,
                unlockTimesMs = unlocks,
                sessions = snapshot.sessions,
                blocks = blocks,
                noData = noData,
                nowMs = nowMs,
                isWork = { info.category(it) == AppCategory.WORK },
            )
            val apps = snapshot.apps.map {
                DayApp(it.packageName, info.label(it.packageName), info.category(it.packageName).label, it.totalMs, it.opens)
            }
            DayReportBuilder.build(
                DayReportParams(
                    title = if (window.isToday) IndiaTime.todaySoFarTitle(nowMs) else IndiaTime.dayLabel(from),
                    updatedText = if (window.isToday) "Updated " + IndiaTime.timeShort(nowMs) else null,
                    fromMs = from,
                    toMs = end,
                    screenMs = snapshot.screen.totalScreenMs,
                    unlocks = snapshot.screen.unlocks,
                    focus = focus,
                    timeline = timeline,
                    apps = apps,
                ),
            )
        }

    /** Saved places only. "Away" is not a place anyone named, so it is left out of the report. */
    private suspend fun placeSpans(
        repo: com.example.util.simpletimetracker.feature_phone_insights.data.InsightsRepository,
        from: Long,
        end: Long,
    ): List<NamedSpan> {
        val saved = repo.savedPlaces()
        if (saved.isEmpty()) return emptyList()
        val names = saved.associate { it.id to it.name }
        return PlaceTimeline.segments(repo.fixes(from, end), saved)
            .mapNotNull { seg -> seg.placeId?.let { id -> names[id]?.let { NamedSpan(seg.startMs, seg.endMs, it) } } }
    }

    fun savedSettings(context: Context): ReportSettings {
        val p = InsightsPrefs.get(context.applicationContext)
        return ReportChoices.decode(p.reportAppChoices, p.reportHideTimes, p.reportHidePlaces, p.reportHideNotes)
    }

    fun saveSettings(context: Context, settings: ReportSettings) {
        val p = InsightsPrefs.get(context.applicationContext)
        p.reportAppChoices = ReportChoices.encodeApps(settings)
        p.reportHideTimes = settings.hideTimes
        p.reportHidePlaces = settings.hidePlaces
        p.reportHideNotes = settings.hideNotes
    }
}
