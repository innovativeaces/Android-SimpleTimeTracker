package com.example.util.simpletimetracker.feature_phone_insights.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Formatters {

    private const val MIN_MS = 60_000L
    private const val HOUR_MS = 3_600_000L

    /** 4_800_000 -> "1h 20m"; 45 min -> "45m"; under a minute -> "<1m"; 0 -> "0m". */
    fun duration(ms: Long): String {
        if (ms <= 0L) return "0m"
        if (ms < MIN_MS) return "<1m"
        val hours = ms / HOUR_MS
        val minutes = (ms % HOUR_MS) / MIN_MS
        return when {
            hours == 0L -> "${minutes}m"
            minutes == 0L -> "${hours}h"
            else -> "${hours}h ${minutes}m"
        }
    }

    fun percentChange(current: Long, previous: Long): Int? {
        if (previous <= 0L) return null
        return (((current - previous).toDouble() / previous) * 100).roundToInt()
    }

    fun signedPercent(value: Int): String = if (value >= 0) "+$value%" else "-${abs(value)}%"

    fun time(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        return DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
            .format(Instant.ofEpochMilli(ms).atZone(zone))
    }

    fun date(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        return DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
            .format(Instant.ofEpochMilli(ms).atZone(zone))
    }

    fun bytes(value: Long): String {
        val kb = 1024.0
        return when {
            value < kb -> "$value B"
            value < kb * kb -> String.format(Locale.US, "%.0f KB", value / kb)
            value < kb * kb * kb -> String.format(Locale.US, "%.1f MB", value / (kb * kb))
            else -> String.format(Locale.US, "%.2f GB", value / (kb * kb * kb))
        }
    }
}
