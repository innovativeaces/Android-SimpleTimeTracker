package com.example.util.simpletimetracker.feature_phone_insights.domain

/** Phone use per day and per hour of the Sutra day (hour 0 = 4 AM), for the history charts. */
class UsageHistory(
    val firstDayStartMs: Long,
    val dayTotals: LongArray,
    /** [day][hour], milliseconds of app use. */
    val heat: Array<LongArray>,
) {
    val days: Int get() = dayTotals.size
    val maxDayMs: Long get() = dayTotals.maxOrNull() ?: 0L
    val maxCellMs: Long get() = heat.maxOfOrNull { row -> row.maxOrNull() ?: 0L } ?: 0L
    val averageMs: Long get() = if (days == 0) 0L else dayTotals.sum() / days

    companion object {
        const val HOURS = 24
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = HOURS * HOUR_MS

        fun build(sessions: List<AppSession>, firstDayStartMs: Long, days: Int): UsageHistory {
            val totals = LongArray(days)
            val heat = Array(days) { LongArray(HOURS) }
            val end = firstDayStartMs + days * DAY_MS
            for (s in sessions) {
                var t = maxOf(s.startMs, firstDayStartMs)
                val stop = minOf(s.endMs, end)
                while (t < stop) {
                    val offset = t - firstDayStartMs
                    val day = (offset / DAY_MS).toInt()
                    val hour = ((offset % DAY_MS) / HOUR_MS).toInt()
                    val bucketEnd = firstDayStartMs + day * DAY_MS + (hour + 1) * HOUR_MS
                    val slice = minOf(stop, bucketEnd) - t
                    heat[day][hour] += slice
                    totals[day] += slice
                    t += slice
                }
            }
            return UsageHistory(firstDayStartMs, totals, heat)
        }

        /** 0..4 intensity level of a value against the busiest one (0 = nothing). */
        fun level(valueMs: Long, maxMs: Long): Int {
            if (valueMs <= 0L || maxMs <= 0L) return 0
            val ratio = valueMs.toDouble() / maxMs
            return when {
                ratio > 0.75 -> 4
                ratio > 0.5 -> 3
                ratio > 0.25 -> 2
                else -> 1
            }
        }
    }
}
