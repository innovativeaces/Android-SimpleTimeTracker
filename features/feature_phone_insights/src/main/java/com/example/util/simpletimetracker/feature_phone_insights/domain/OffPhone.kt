package com.example.util.simpletimetracker.feature_phone_insights.domain

/** Time spent on one off-phone activity (for the report summary). */
data class ActivityTotal(val name: String, val ms: Long, val ranges: List<TimeSpan> = emptyList()) {
    /** "Office Work: 5h 10m (9:10 AM – 12:30 PM, 1:30 PM – 3:20 PM)"; ranges are left out when [withRanges] is false. */
    fun line(withRanges: Boolean = true): String {
        val r = if (withRanges) OffPhone.rangesText(ranges) else ""
        return name + ": " + OffPhone.withMinutes(ms) + if (r.isNotEmpty()) " ($r)" else ""
    }
}

/** The three numbers the report opens with: phone use, off-phone activities and time nobody recorded. */
data class DaySummary(
    val phoneMs: Long,
    val offPhone: List<ActivityTotal>,
    val notRecordedMs: Long,
) {
    val offPhoneMs: Long get() = offPhone.sumOf { it.ms }
    val isEmpty: Boolean get() = phoneMs == 0L && offPhone.isEmpty() && notRecordedMs == 0L

    /** Same totals with activity names changed (hide choice "show as Break"); equal names are added together. */
    fun renamed(rename: (String) -> String): DaySummary =
        copy(
            offPhone = offPhone.groupBy { rename(it.name) }
                .map { (n, l) -> ActivityTotal(n, l.sumOf { it.ms }, Spans.union(l.flatMap { it.ranges })) }
                .sortedByDescending { it.ms },
        )
}

/** Pure rules for the "what were you doing off the phone" feature. All spans are half open [start, end). */
object OffPhone {

    /** A stretch with no label shorter than this is not worth asking about. */
    const val MIN_GAP_MS = 5 * 60_000L
    private const val MAX_LISTED_RANGES = 3
    private const val MIN_MS = 60_000L
    private const val HOUR_MS = 3_600_000L

    /**
     * Unlabelled stretches of at least [MIN_GAP_MS] between [fromMs] and [toMs] (clipped to now by the caller):
     * not covered by a manual activity and not by phone use. Idle phone, "No data" and screen-off time all count.
     */
    fun gaps(entries: List<TimelineEntry>, fromMs: Long, toMs: Long): List<TimeSpan> {
        if (toMs <= fromMs) return emptyList()
        val labelled = Spans.union(
            entries.filter { it.kind == EntryKind.ACTIVITY || it.kind == EntryKind.PHONE }
                .map { TimeSpan(it.startMs, it.endMs) },
        )
        return Spans.subtract(TimeSpan(fromMs, toMs), labelled).filter { it.durationMs >= MIN_GAP_MS }
    }

    /**
     * The parts of [wanted] that do not overlap [existing] manual blocks. Saving only these parts trims the new
     * record instead of overlapping (or silently replacing) what the person already recorded.
     */
    fun freeParts(wanted: TimeSpan, existing: List<TimeSpan>): List<TimeSpan> {
        if (wanted.endMs <= wanted.startMs) return emptyList()
        return Spans.subtract(wanted, Spans.union(existing))
    }

    /** The moment at hour:minute IST inside the Sutra day that starts at dayStartMs (times before 4 AM belong to the next calendar day). */
    fun timeOnSutraDay(dayStartMs: Long, hour: Int, minute: Int): Long {
        val date = java.time.Instant.ofEpochMilli(dayStartMs).atZone(IndiaTime.ZONE).toLocalDate()
        var moment = date.atTime(hour, minute).atZone(IndiaTime.ZONE).toInstant().toEpochMilli()
        if (moment < dayStartMs) moment = date.plusDays(1).atTime(hour, minute).atZone(IndiaTime.ZONE).toInstant().toEpochMilli()
        return moment
    }

    fun summarize(entries: List<TimelineEntry>, fromMs: Long, endMs: Long, screenMs: Long): DaySummary {
        val totals = entries.filter { it.kind == EntryKind.ACTIVITY }
            .groupBy { it.title }
            .map { (name, list) ->
                val ranges = Spans.union(list.map { TimeSpan(it.startMs, it.endMs) })
                ActivityTotal(name, Spans.totalMs(ranges), ranges)
            }
            .sortedByDescending { it.ms }
        val labelled = Spans.union(
            entries.filter { it.kind == EntryKind.ACTIVITY || it.kind == EntryKind.PHONE }
                .mapNotNull { Spans.clip(TimeSpan(it.startMs, it.endMs), fromMs, endMs) },
        )
        val window = (endMs - fromMs).coerceAtLeast(0L)
        return DaySummary(screenMs, totals, (window - Spans.totalMs(labelled)).coerceAtLeast(0L))
    }

    /** "4h 0m", "5h 10m", "32m": minutes are always shown next to hours in the activity list. */
    fun withMinutes(ms: Long): String {
        val hours = ms / HOUR_MS
        val minutes = (ms % HOUR_MS) / MIN_MS
        return if (hours > 0) "${hours}h ${minutes}m" else Formatters.duration(ms)
    }

    /** One stretch: "1:00 PM – 5:00 PM"; up to 3: all of them; more: "9:10 AM – 3:20 PM (4 times)". */
    fun rangesText(ranges: List<TimeSpan>): String = when {
        ranges.isEmpty() -> ""
        ranges.size <= MAX_LISTED_RANGES -> ranges.joinToString(", ") { range(it) }
        else -> IndiaTime.timeShort(ranges.first().startMs) + " – " + IndiaTime.timeShort(ranges.last().endMs) + " (${ranges.size} times)"
    }

    private fun range(s: TimeSpan) = IndiaTime.timeShort(s.startMs) + " – " + IndiaTime.timeShort(s.endMs)

    /** "Phone use 3h 10m | Off-phone 5h 2m (Office Work 3h, Meeting 1h 30m, Break 32m) | Not recorded 1h". */
    fun summaryLine(s: DaySummary, maxActivities: Int = 4): String {
        val parts = mutableListOf("Phone use " + Formatters.duration(s.phoneMs))
        val top = s.offPhone.take(maxActivities).joinToString(", ") { it.name + " " + Formatters.duration(it.ms) }
        val more = s.offPhone.size - maxActivities
        parts += "Off-phone " + Formatters.duration(s.offPhoneMs) + if (top.isNotEmpty()) " ($top${if (more > 0) ", +$more more" else ""})" else ""
        parts += "Not recorded " + Formatters.duration(s.notRecordedMs)
        return parts.joinToString(" | ")
    }
}
