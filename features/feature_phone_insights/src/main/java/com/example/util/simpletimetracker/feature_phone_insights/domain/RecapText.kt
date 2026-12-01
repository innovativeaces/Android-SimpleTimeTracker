package com.example.util.simpletimetracker.feature_phone_insights.domain

/** Text of the daily recap notification. Built on the phone from stored numbers; nothing is sent anywhere. */
object RecapText {

    private const val PERCENT = 100
    private const val MIN_CHANGE_PERCENT = 5
    private const val TOP_APPS = 3

    /** "Down 12% from your usual" style line, or null when there is no usual to compare with. */
    fun comparison(todayMs: Long, usualMs: Long): String? {
        if (usualMs <= 0L || todayMs <= 0L) return null
        val change = ((todayMs - usualMs) * PERCENT / usualMs).toInt()
        return when {
            change >= MIN_CHANGE_PERCENT -> "Up $change% from your usual"
            change <= -MIN_CHANGE_PERCENT -> "Down ${-change}% from your usual"
            else -> "About the same as your usual"
        }
    }

    fun body(screenMs: Long, unlocks: Int, topApps: List<Pair<String, Long>>, usualMs: Long): String {
        val lines = mutableListOf("Phone time ${Formatters.duration(screenMs)}, $unlocks unlocks")
        comparison(screenMs, usualMs)?.let { lines += it }
        val top = topApps.take(TOP_APPS)
        if (top.isNotEmpty()) lines += "Top: " + top.joinToString(", ") { it.first + " " + Formatters.duration(it.second) }
        lines += "Open Sutra to preview your report and share it on WhatsApp."
        return lines.joinToString("\n")
    }
}
