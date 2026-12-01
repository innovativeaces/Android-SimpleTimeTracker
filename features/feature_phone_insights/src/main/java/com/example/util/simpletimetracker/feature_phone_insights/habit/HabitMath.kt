package com.example.util.simpletimetracker.feature_phone_insights.habit

import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import java.time.Instant
import java.time.ZoneId

/** One tracked block of time from the time tracker, already named. */
data class HabitSpan(val startMs: Long, val endMs: Long, val name: String)

/** What the habit card shows. Pure data, built from [HabitMath]. */
data class HabitSummary(
    val streakDays: Int,
    val todayMs: Long,
    val yesterdayMs: Long,
    val topToday: String?,
) {
    val streakLabel: String
        get() = when {
            streakDays <= 0 -> "Start your streak today"
            streakDays == 1 -> "Day 1. Nice start"
            else -> "$streakDays-day streak"
        }

    val insight: String get() = HabitMath.insight(this)
}

/** Streak and daily-insight rules. Supportive wording only, never guilt. */
object HabitMath {

    private const val DAY_MS = 86_400_000L

    fun summarize(spans: List<HabitSpan>, nowMs: Long, zone: ZoneId): HabitSummary {
        val today = epochDay(nowMs, zone)
        val perDay = HashMap<Long, Long>()
        val topToday = HashMap<String, Long>()
        spans.filter { it.endMs > it.startMs }.forEach { span ->
            splitByDay(span, zone).forEach { (day, ms) ->
                perDay[day] = (perDay[day] ?: 0L) + ms
                if (day == today) topToday[span.name] = (topToday[span.name] ?: 0L) + ms
            }
        }
        return HabitSummary(
            streakDays = streak(perDay.filterValues { it > 0L }.keys, today),
            todayMs = perDay[today] ?: 0L,
            yesterdayMs = perDay[today - 1] ?: 0L,
            topToday = topToday.maxByOrNull { it.value }?.key,
        )
    }

    /** Consecutive tracked days. Today not tracked yet does not break a streak that ran up to yesterday. */
    fun streak(trackedDays: Set<Long>, today: Long): Int {
        var day = if (today in trackedDays) today else today - 1
        var count = 0
        while (day in trackedDays) {
            count++
            day--
        }
        return count
    }

    fun insight(s: HabitSummary): String = when {
        s.todayMs <= 0L && s.streakDays > 0 -> "Your ${s.streakDays}-day streak is waiting. One tap on any activity keeps it going."
        s.todayMs <= 0L -> "A fresh day. Tap any activity to start your first timer."
        s.yesterdayMs > 0L && s.todayMs >= s.yesterdayMs -> "${Formatters.duration(s.todayMs)} tracked today, already more than yesterday."
        s.topToday != null -> "${Formatters.duration(s.todayMs)} tracked today, mostly ${s.topToday}."
        else -> "${Formatters.duration(s.todayMs)} tracked today. Nice work."
    }

    fun greeting(hour: Int): String = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Hello"
    }

    fun epochDay(ms: Long, zone: ZoneId): Long = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.toLocalDate(ms).toEpochDay()

    /** Clips a span at midnight so a late night session counts for both days. */
    internal fun splitByDay(span: HabitSpan, zone: ZoneId): List<Pair<Long, Long>> {
        val result = ArrayList<Pair<Long, Long>>()
        var from = span.startMs
        var guard = 0
        while (from < span.endMs && guard++ < MAX_DAYS) {
            val date = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.toLocalDate(from)
            val nextMidnight = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.startOfDay(date.plusDays(1))
            val to = minOf(span.endMs, nextMidnight)
            result += date.toEpochDay() to (to - from)
            from = to
        }
        return result
    }

    private const val MAX_DAYS = 400
}
