package com.example.util.simpletimetracker.feature_phone_insights.domain

import java.time.LocalDate
import java.time.ZoneId

data class AppUsage(
    val packageName: String,
    val totalMs: Long,
    val opens: Int,
    val lastUsedMs: Long,
    val hourlyMs: List<Long>,
    val perDayMs: Map<LocalDate, Long>,
)

object UsageAggregator {

    /** Every app used in [fromMs, toMs): time, opens, last used, hourly and per-day split. */
    fun perApp(
        sessions: List<AppSession>,
        fromMs: Long,
        toMs: Long,
        zone: ZoneId,
    ): List<AppUsage> {
        return SessionMerger.merge(sessions)
            .groupBy { it.packageName }
            .mapNotNull { (pkg, list) -> aggregate(pkg, list, fromMs, toMs, zone) }
            .sortedByDescending { it.totalMs }
    }

    private fun aggregate(
        pkg: String,
        sessions: List<AppSession>,
        fromMs: Long,
        toMs: Long,
        zone: ZoneId,
    ): AppUsage? {
        val hourly = LongArray(HOURS_IN_DAY)
        val perDay = sortedMapOf<LocalDate, Long>()
        var total = 0L
        var opens = 0
        var last = 0L
        for (s in sessions) {
            val start = maxOf(s.startMs, fromMs)
            val end = minOf(s.endMs, toMs)
            if (end <= start) continue
            total += end - start
            if (s.startMs >= fromMs) opens++
            last = maxOf(last, end)
            TimeSplit.byHour(start, end, zone).forEach { (h, ms) -> hourly[h] += ms }
            TimeSplit.byDay(start, end, zone).forEach { (d, ms) -> perDay[d] = (perDay[d] ?: 0L) + ms }
        }
        if (total <= 0L) return null
        return AppUsage(pkg, total, maxOf(opens, 1), last, hourly.toList(), perDay)
    }

    const val HOURS_IN_DAY = 24
}
