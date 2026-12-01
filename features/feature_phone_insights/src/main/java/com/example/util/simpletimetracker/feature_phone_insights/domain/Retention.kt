package com.example.util.simpletimetracker.feature_phone_insights.domain

/** How long saved data is kept. Only the four choices in Settings are valid. */
object Retention {

    val OPTIONS = listOf(7, 14, 30, 90)
    const val DEFAULT_DAYS = 90
    private const val DAY_MS = 24L * 3_600_000

    fun sanitize(days: Int): Int = if (days in OPTIONS) days else DEFAULT_DAYS

    /** Everything older than this moment is deleted. */
    fun cutoffMs(nowMs: Long, days: Int): Long = nowMs - sanitize(days) * DAY_MS
}
