package com.example.util.simpletimetracker.feature_phone_insights.domain

/** One block from the time tracker: a finished record or a timer that is still running. */
data class TimerBlock(
    val name: String,
    val colorArgb: Int,
    val tags: List<String>,
    val comment: String,
    val startMs: Long,
    val endMs: Long,
    val running: Boolean,
    /** Tracker record id (0 for a running timer) and activity id, so a block can be edited from the report. */
    val recordId: Long = 0L,
    val typeId: Long = 0L,
)

/** A named stretch of time, used for places. */
data class NamedSpan(val startMs: Long, val endMs: Long, val name: String)

data class AppSlice(val packageName: String, val name: String, val ms: Long, val category: String = "")

enum class EntryKind { ACTIVITY, PHONE, PLACE, NO_DATA }

data class TimelineEntry(
    val kind: EntryKind,
    val startMs: Long,
    val endMs: Long,
    val title: String,
    val colorArgb: Int = 0,
    val tags: List<String> = emptyList(),
    val comment: String = "",
    val running: Boolean = false,
    /** Phone use inside this block, biggest first. */
    val apps: List<AppSlice> = emptyList(),
    /** Short muted text for the time column when times are not shown (weekly rows: "Timers 2h 10m"). */
    val sideText: String = "",
    val recordId: Long = 0L,
    val typeId: Long = 0L,
) {
    val durationMs: Long get() = endMs - startMs
}

data class Timeline(val entries: List<TimelineEntry>, val unaccountedMs: Long)

data class TimelineInput(
    val fromMs: Long,
    val toMs: Long,
    val nowMs: Long,
    /** Already without launcher, keyboard and Sutra. */
    val sessions: List<AppSession>,
    val blocks: List<TimerBlock>,
    val places: List<NamedSpan> = emptyList(),
    /** Pause and phone-off spans: shown as "No data", never as idle. */
    val noData: List<TimeSpan> = emptyList(),
    val labelOf: (String) -> String = { it },
    val categoryOf: (String) -> String = { "" },
)

/** Interval helpers shared by the timeline and focus maths. All spans are half open [start, end). */
object Spans {

    fun union(spans: List<TimeSpan>): List<TimeSpan> {
        val result = mutableListOf<TimeSpan>()
        for (s in spans.filter { it.endMs > it.startMs }.sortedBy { it.startMs }) {
            val last = result.lastOrNull()
            if (last != null && s.startMs <= last.endMs) {
                result[result.lastIndex] = TimeSpan(last.startMs, maxOf(last.endMs, s.endMs))
            } else {
                result += s
            }
        }
        return result
    }

    /** [span] minus every span in [covers] (which must be a [union] result). */
    fun subtract(span: TimeSpan, covers: List<TimeSpan>): List<TimeSpan> {
        val result = mutableListOf<TimeSpan>()
        var cursor = span.startMs
        for (c in covers) {
            if (c.endMs <= cursor) continue
            if (c.startMs >= span.endMs) break
            if (c.startMs > cursor) result += TimeSpan(cursor, c.startMs)
            cursor = maxOf(cursor, c.endMs)
        }
        if (cursor < span.endMs) result += TimeSpan(cursor, span.endMs)
        return result
    }

    fun clip(span: TimeSpan, fromMs: Long, toMs: Long): TimeSpan? {
        val start = maxOf(span.startMs, fromMs)
        val end = minOf(span.endMs, toMs)
        return if (end > start) TimeSpan(start, end) else null
    }

    fun overlapMs(a: TimeSpan, b: TimeSpan): Long = maxOf(0L, minOf(a.endMs, b.endMs) - maxOf(a.startMs, b.startMs))

    fun totalMs(spans: List<TimeSpan>): Long = spans.sumOf { it.durationMs }
}

/**
 * Turns phone sessions, manual timers, places and "no data" spans into one ordered day.
 * Priority when things overlap: manual activity, then phone use, then place, then no data, then nothing.
 * Phone use during an activity is listed inside that activity, not as a separate row.
 */
object TimelineBuilder {

    /** Phone use with a gap of this length or less between two apps counts as one stretch. */
    const val JOIN_GAP_MS = 2 * 60_000L
    const val MIN_PLACE_MS = 5 * 60_000L
    const val MIN_NO_DATA_MS = 60_000L

    fun build(input: TimelineInput): Timeline {
        val end = minOf(input.toMs, input.nowMs)
        val window = TimeSpan(input.fromMs, end)
        if (end <= input.fromMs) return Timeline(emptyList(), 0L)

        val blocks = input.blocks.mapNotNull { clipBlock(it, window, input.nowMs) }.sortedBy { it.startMs }
        val activityCover = Spans.union(blocks.map { TimeSpan(it.startMs, it.endMs) })
        val sessions = input.sessions.mapNotNull { s ->
            Spans.clip(TimeSpan(s.startMs, s.endMs), window.startMs, window.endMs)
                ?.let { AppSession(s.packageName, it.startMs, it.endMs) }
        }

        val entries = mutableListOf<TimelineEntry>()
        blocks.forEach { b -> entries += activityEntry(b, sessions, input.labelOf, input.categoryOf) }

        val outside = sessions.flatMap { s ->
            Spans.subtract(TimeSpan(s.startMs, s.endMs), activityCover).map { AppSession(s.packageName, it.startMs, it.endMs) }
        }
        val stretches = phoneStretches(outside, input.labelOf, input.categoryOf)
        entries += stretches

        val busy = Spans.union(activityCover + sessions.map { TimeSpan(it.startMs, it.endMs) })
        val noData = Spans.union(input.noData.mapNotNull { Spans.clip(it, window.startMs, window.endMs) })
            .flatMap { Spans.subtract(it, busy) }
            .filter { it.durationMs >= MIN_NO_DATA_MS }
        noData.forEach { entries += TimelineEntry(EntryKind.NO_DATA, it.startMs, it.endMs, "No data") }

        val taken = Spans.union(busy + noData)
        val placeEntries = mutableListOf<TimelineEntry>()
        input.places.forEach { p ->
            val clipped = Spans.clip(TimeSpan(p.startMs, p.endMs), window.startMs, window.endMs) ?: return@forEach
            Spans.subtract(clipped, taken).filter { it.durationMs >= MIN_PLACE_MS }
                .forEach { placeEntries += TimelineEntry(EntryKind.PLACE, it.startMs, it.endMs, p.name) }
        }
        entries += placeEntries

        val accounted = Spans.union(taken + placeEntries.map { TimeSpan(it.startMs, it.endMs) })
        val unaccounted = window.durationMs - Spans.totalMs(accounted)
        val ordered = entries.sortedWith(compareBy({ it.startMs }, { it.endMs }))
        return Timeline(ordered, unaccounted.coerceAtLeast(0L))
    }

    private fun clipBlock(b: TimerBlock, window: TimeSpan, nowMs: Long): TimerBlock? {
        val rawEnd = if (b.running) nowMs else b.endMs
        val span = Spans.clip(TimeSpan(b.startMs, rawEnd), window.startMs, window.endMs) ?: return null
        return b.copy(startMs = span.startMs, endMs = span.endMs)
    }

    private fun activityEntry(
        b: TimerBlock,
        sessions: List<AppSession>,
        labelOf: (String) -> String,
        categoryOf: (String) -> String,
    ): TimelineEntry {
        val span = TimeSpan(b.startMs, b.endMs)
        val inside = sessions.mapNotNull { s ->
            val ms = Spans.overlapMs(span, TimeSpan(s.startMs, s.endMs))
            if (ms > 0) AppSession(s.packageName, 0L, ms) else null
        }
        return TimelineEntry(
            kind = EntryKind.ACTIVITY,
            startMs = b.startMs,
            endMs = b.endMs,
            title = b.name,
            colorArgb = b.colorArgb,
            tags = b.tags,
            comment = b.comment,
            running = b.running,
            recordId = b.recordId,
            typeId = b.typeId,
            apps = slices(inside, labelOf, categoryOf),
        )
    }

    private fun phoneStretches(
        sessions: List<AppSession>,
        labelOf: (String) -> String,
        categoryOf: (String) -> String,
    ): List<TimelineEntry> {
        val result = mutableListOf<TimelineEntry>()
        var group = mutableListOf<AppSession>()
        var groupEnd = 0L
        fun flush() {
            if (group.isEmpty()) return
            result += TimelineEntry(
                kind = EntryKind.PHONE,
                startMs = group.first().startMs,
                endMs = groupEnd,
                title = "Phone",
                apps = slices(group.map { AppSession(it.packageName, 0L, it.endMs - it.startMs) }, labelOf, categoryOf),
            )
            group = mutableListOf()
        }
        for (s in sessions.sortedBy { it.startMs }) {
            if (group.isNotEmpty() && s.startMs - groupEnd > JOIN_GAP_MS) flush()
            group += s
            groupEnd = maxOf(groupEnd, s.endMs)
        }
        flush()
        return result
    }

    private fun slices(
        sessions: List<AppSession>,
        labelOf: (String) -> String,
        categoryOf: (String) -> String,
    ): List<AppSlice> =
        sessions.groupBy { it.packageName }
            .map { (pkg, list) -> AppSlice(pkg, labelOf(pkg), list.sumOf { it.durationMs }, categoryOf(pkg)) }
            .sortedByDescending { it.ms }
}

data class FocusResult(val stretches: Int, val totalMs: Long)

/**
 * Focus is a plain number: stretches of 25 minutes or more with no unlock and at most 2 minutes on apps that are not work.
 * A stretch only counts when something real happened in it: a manual timer for 25 minutes or work apps for 10 minutes.
 * Time with no data never counts, so an untouched phone at night is not focus.
 */
object FocusCalculator {

    const val MIN_STRETCH_MS = 25 * 60_000L
    const val MAX_OFF_TASK_MS = 2 * 60_000L
    const val MIN_WORK_APP_MS = 10 * 60_000L

    @Suppress("LongParameterList")
    fun calculate(
        fromMs: Long,
        toMs: Long,
        unlockTimesMs: List<Long>,
        sessions: List<AppSession>,
        blocks: List<TimerBlock>,
        noData: List<TimeSpan>,
        nowMs: Long,
        isWork: (String) -> Boolean,
    ): FocusResult {
        val end = minOf(toMs, nowMs)
        if (end <= fromMs) return FocusResult(0, 0L)
        val noDataCover = Spans.union(noData.mapNotNull { Spans.clip(it, fromMs, end) })
        val cuts = (unlockTimesMs.filter { it > fromMs && it < end } + listOf(fromMs, end)).distinct().sorted()
        val blockSpans = Spans.union(
            blocks.mapNotNull { b -> Spans.clip(TimeSpan(b.startMs, if (b.running) nowMs else b.endMs), fromMs, end) },
        )
        val work = sessions.filter { isWork(it.packageName) }
        val offTask = sessions.filter { !isWork(it.packageName) }
        var count = 0
        var total = 0L
        for (i in 0 until cuts.size - 1) {
            for (stretch in Spans.subtract(TimeSpan(cuts[i], cuts[i + 1]), noDataCover)) {
                if (stretch.durationMs < MIN_STRETCH_MS) continue
                val offMs = offTask.sumOf { Spans.overlapMs(stretch, TimeSpan(it.startMs, it.endMs)) }
                if (offMs > MAX_OFF_TASK_MS) continue
                val workMs = work.sumOf { Spans.overlapMs(stretch, TimeSpan(it.startMs, it.endMs)) }
                val timerMs = blockSpans.sumOf { Spans.overlapMs(stretch, it) }
                if (timerMs >= MIN_STRETCH_MS || workMs >= MIN_WORK_APP_MS) {
                    count++
                    total += stretch.durationMs
                }
            }
        }
        return FocusResult(count, total)
    }
}
