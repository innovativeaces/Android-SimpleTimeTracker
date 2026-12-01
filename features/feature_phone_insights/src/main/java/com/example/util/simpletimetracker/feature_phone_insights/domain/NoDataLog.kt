package com.example.util.simpletimetracker.feature_phone_insights.domain

/**
 * Times when Sutra was not recording: paused by the person, or the phone was off. The report shows them as "No data"
 * so a gap is never read as idle time. Stored as a small text value in the settings: "start-end;start-end".
 */
object NoDataLog {

    private const val MAX_ENTRIES = 400
    private const val MIN_SPAN_MS = 1_000L

    fun parse(raw: String): List<TimeSpan> =
        raw.split(';').mapNotNull { part ->
            val bits = part.split('-')
            if (bits.size != 2) return@mapNotNull null
            val start = bits[0].toLongOrNull() ?: return@mapNotNull null
            val end = bits[1].toLongOrNull() ?: return@mapNotNull null
            if (end > start) TimeSpan(start, end) else null
        }

    fun serialize(spans: List<TimeSpan>): String = spans.joinToString(";") { "${it.startMs}-${it.endMs}" }

    fun append(raw: String, span: TimeSpan): String {
        if (span.durationMs < MIN_SPAN_MS) return raw
        return serialize((parse(raw) + span).takeLast(MAX_ENTRIES))
    }

    fun prune(raw: String, beforeMs: Long): String = serialize(parse(raw).filter { it.endMs >= beforeMs })

    /** The phone was off from each shutdown until the next thing it did (or until now when nothing followed). */
    fun shutdownGaps(events: List<RawEvent>, nowMs: Long): List<TimeSpan> {
        val sorted = events.sortedBy { it.timeMs }
        val gaps = mutableListOf<TimeSpan>()
        sorted.forEachIndexed { i, e ->
            if (e.type != RawEventType.SHUTDOWN) return@forEachIndexed
            val next = sorted.drop(i + 1).firstOrNull { it.type != RawEventType.SHUTDOWN }
            val end = next?.timeMs ?: nowMs
            if (end > e.timeMs) gaps += TimeSpan(e.timeMs, end)
        }
        return gaps
    }
}
