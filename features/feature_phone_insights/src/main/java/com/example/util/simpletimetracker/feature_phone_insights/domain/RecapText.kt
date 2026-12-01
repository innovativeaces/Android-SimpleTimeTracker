package com.example.util.simpletimetracker.feature_phone_insights.domain

import kotlin.math.abs

/** Text and timing of the daily recap notification. Built on the phone from stored numbers; nothing is sent anywhere. */
object RecapText {

    private const val TOP_APPS = 3
    private const val SAME_WEEK_MS = 5 * 60_000L
    private const val DEFAULT_HOUR = 21
    private const val AFTER_REMINDER_MIN = 30
    private const val MIN_PER_HOUR = 60
    private const val HOURS_PER_DAY = 24

    const val TITLE = "Your day on your phone"
    const val LOCK_SCREEN_TITLE = "Your daily recap is ready"

    /** "Today: 3h 5m on phone, top apps A, B, C, focus 2 stretches". Parts with nothing to say are left out. */
    fun todayLine(screenMs: Long, topApps: List<String>, focusStretches: Int): String {
        val names = topApps.filter { it.isNotBlank() }.take(TOP_APPS)
        val parts = mutableListOf("Today: ${Formatters.duration(screenMs)} on phone")
        if (names.isNotEmpty()) parts += "top apps " + names.joinToString(", ")
        parts += "focus $focusStretches ${if (focusStretches == 1) "stretch" else "stretches"}"
        return parts.joinToString(", ")
    }

    /** "This week vs last: +1h 20m". Null when last week has no data to compare with. */
    fun weekLine(thisWeekMs: Long, lastWeekMs: Long): String? {
        if (lastWeekMs <= 0L) return null
        val diff = thisWeekMs - lastWeekMs
        if (abs(diff) < SAME_WEEK_MS) return "This week vs last: about the same"
        val sign = if (diff > 0) "+" else "-"
        return "This week vs last: $sign${Formatters.duration(abs(diff))}"
    }

    /** The notification text: the day line, plus the weekly comparison line on Mondays. */
    fun body(
        screenMs: Long,
        topApps: List<String>,
        focusStretches: Int,
        isMonday: Boolean,
        thisWeekMs: Long = 0L,
        lastWeekMs: Long = 0L,
    ): String {
        val lines = mutableListOf(todayLine(screenMs, topApps, focusStretches))
        if (isMonday) weekLine(thisWeekMs, lastWeekMs)?.let { lines += it }
        return lines.joinToString("\n")
    }

    /**
     * When the recap goes out: 30 minutes after the report reminder when that is switched on, otherwise 9:00 PM.
     * Returns (hour, minute) on a 24 hour clock; wraps past midnight (the Sutra day only ends at 4 AM).
     */
    fun recapTime(reminderEnabled: Boolean, reminderHour: Int, reminderMinute: Int): Pair<Int, Int> {
        if (!reminderEnabled) return DEFAULT_HOUR to 0
        val total = (reminderHour * MIN_PER_HOUR + reminderMinute + AFTER_REMINDER_MIN) % (HOURS_PER_DAY * MIN_PER_HOUR)
        return total / MIN_PER_HOUR to total % MIN_PER_HOUR
    }
}
