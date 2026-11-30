package com.example.util.simpletimetracker.feature_phone_insights.domain

import java.time.ZoneId

data class ScreenStats(
    val totalScreenMs: Long,
    val unlocks: Int,
    val firstUseMs: Long?,
    val lastUseMs: Long?,
    val hourlyMs: List<Long>,
    val intervals: List<TimeSpan>,
)

object ScreenStatsCalculator {

    fun calculate(
        events: List<RawEvent>,
        sessions: List<AppSession>,
        fromMs: Long,
        toMs: Long,
        nowMs: Long,
        zone: ZoneId,
    ): ScreenStats {
        val end = minOf(toMs, nowMs)
        val screenEvents = events.filter {
            it.timeMs in fromMs until toMs && it.type in SCREEN_TYPES
        }
        val raw = if (screenEvents.isEmpty()) {
            sessions.map { TimeSpan(it.startMs, it.endMs) }
        } else {
            screenIntervals(screenEvents, end)
        }
        val intervals = mergeSpans(raw.mapNotNull { clip(it, fromMs, end) })
        val hourly = LongArray(UsageAggregator.HOURS_IN_DAY)
        intervals.forEach { span ->
            TimeSplit.byHour(span.startMs, span.endMs, zone).forEach { (h, ms) -> hourly[h] += ms }
        }
        val unlockEvents = events.count { it.type == RawEventType.UNLOCK && it.timeMs in fromMs until toMs }
        return ScreenStats(
            totalScreenMs = intervals.sumOf { it.durationMs },
            unlocks = if (unlockEvents > 0) unlockEvents else intervals.size,
            firstUseMs = intervals.firstOrNull()?.startMs,
            lastUseMs = intervals.lastOrNull()?.endMs,
            hourlyMs = hourly.toList(),
            intervals = intervals,
        )
    }

    private val SCREEN_TYPES = setOf(RawEventType.SCREEN_ON, RawEventType.SCREEN_OFF, RawEventType.SHUTDOWN)

    private fun screenIntervals(events: List<RawEvent>, endMs: Long): List<TimeSpan> {
        val result = mutableListOf<TimeSpan>()
        var onSince: Long? = null
        for (e in events.sortedBy { it.timeMs }) {
            when (e.type) {
                RawEventType.SCREEN_ON -> if (onSince == null) onSince = e.timeMs
                RawEventType.SCREEN_OFF, RawEventType.SHUTDOWN -> {
                    onSince?.let { result += TimeSpan(it, e.timeMs) }
                    onSince = null
                }
                else -> Unit
            }
        }
        onSince?.let { if (endMs > it) result += TimeSpan(it, endMs) }
        return result
    }

    private fun clip(span: TimeSpan, fromMs: Long, toMs: Long): TimeSpan? {
        val s = maxOf(span.startMs, fromMs)
        val e = minOf(span.endMs, toMs)
        return if (e > s) TimeSpan(s, e) else null
    }

    fun mergeSpans(spans: List<TimeSpan>): List<TimeSpan> {
        val result = mutableListOf<TimeSpan>()
        for (s in spans.sortedBy { it.startMs }) {
            val last = result.lastOrNull()
            if (last != null && s.startMs <= last.endMs) {
                result[result.lastIndex] = last.copy(endMs = maxOf(last.endMs, s.endMs))
            } else {
                result += s
            }
        }
        return result
    }

    /** Longest stretch with the screen off inside [fromMs, toMs]. */
    fun longestGapMs(intervals: List<TimeSpan>, fromMs: Long, toMs: Long): Long {
        if (intervals.isEmpty()) return 0L
        var best = 0L
        var cursor = fromMs
        for (span in intervals) {
            best = maxOf(best, span.startMs - cursor)
            cursor = span.endMs
        }
        return maxOf(best, toMs - cursor)
    }
}
