package com.example.util.simpletimetracker.feature_phone_insights.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object TimeSplit {

    /** Splits [startMs, endMs) into (hourOfDay, millis) pieces. */
    fun byHour(startMs: Long, endMs: Long, zone: ZoneId): List<Pair<Int, Long>> {
        val result = mutableListOf<Pair<Int, Long>>()
        var cursor = startMs
        while (cursor < endMs) {
            val zoned = Instant.ofEpochMilli(cursor).atZone(zone)
            val nextHour = zoned.truncatedTo(ChronoUnit.HOURS)
                .plusHours(1).toInstant().toEpochMilli()
            val pieceEnd = minOf(endMs, nextHour)
            result += zoned.hour to (pieceEnd - cursor)
            cursor = pieceEnd
        }
        return result
    }

    /** Splits [startMs, endMs) into (date, millis) pieces. */
    fun byDay(startMs: Long, endMs: Long, zone: ZoneId): List<Pair<LocalDate, Long>> {
        val result = mutableListOf<Pair<LocalDate, Long>>()
        var cursor = startMs
        while (cursor < endMs) {
            val date = IndiaTime.toLocalDate(cursor)
            val nextDay = IndiaTime.startOfDay(date.plusDays(1))
            val pieceEnd = minOf(endMs, nextDay)
            result += date to (pieceEnd - cursor)
            cursor = pieceEnd
        }
        return result
    }

    fun startOfDay(timeMs: Long, zone: ZoneId): Long {
        return IndiaTime.startOfDay(timeMs)
    }

    fun startOfDay(date: LocalDate, zone: ZoneId): Long {
        return IndiaTime.startOfDay(date)
    }
}
