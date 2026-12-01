package com.example.util.simpletimetracker.feature_phone_insights.domain

import java.time.LocalDate
import java.time.ZoneId

enum class RangeType(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    DAYS_7("7 days"),
    DAYS_30("30 days"),
    CUSTOM("Custom"),
}

data class RangeSelection(
    val type: RangeType = RangeType.TODAY,
    val customFromMs: Long = 0L,
    val customToMs: Long = 0L,
)

data class ResolvedRange(val fromMs: Long, val toMs: Long) {
    val lengthMs: Long get() = toMs - fromMs
}

object RangeResolver {

    fun resolve(selection: RangeSelection, nowMs: Long, zone: ZoneId): ResolvedRange {
        val today = TimeSplit.startOfDay(nowMs, zone)
        val tomorrow = TimeSplit.startOfDay(
            LocalDate.ofEpochDay(
                IndiaTime.toLocalDate(today).toEpochDay() + 1,
            ),
            zone,
        )
        return when (selection.type) {
            RangeType.TODAY -> ResolvedRange(today, tomorrow)
            RangeType.YESTERDAY -> ResolvedRange(dayBefore(today, 1, zone), today)
            RangeType.DAYS_7 -> ResolvedRange(dayBefore(today, 6, zone), tomorrow)
            RangeType.DAYS_30 -> ResolvedRange(dayBefore(today, 29, zone), tomorrow)
            RangeType.CUSTOM -> {
                val from = minOf(selection.customFromMs, selection.customToMs)
                val to = maxOf(selection.customFromMs, selection.customToMs)
                ResolvedRange(
                    TimeSplit.startOfDay(from, zone),
                    TimeSplit.startOfDay(
                        LocalDate.ofEpochDay(
                            IndiaTime.toLocalDate(to).toEpochDay() + 1,
                        ),
                        zone,
                    ),
                )
            }
        }
    }

    private fun dayBefore(startOfDayMs: Long, days: Long, zone: ZoneId): Long {
        val date = IndiaTime.toLocalDate(startOfDayMs)
        return TimeSplit.startOfDay(date.minusDays(days), zone)
    }
}
