package com.example.util.simpletimetracker.feature_phone_insights.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The one place for time rules. Sutra is for India only: Asia/Kolkata days that start at 04:00 AM IST, 12-hour clock with
 * AM/PM, DD/MM/YYYY dates, weeks start on Monday. Nothing here follows the phone's own region settings.
 */
object IndiaTime {

    /** A Sutra day runs from 04:00 AM IST to 03:59:59 AM the next morning. Late-night use belongs to the previous day. */
    const val DAY_START_HOUR = 4
    private const val DAY_SHIFT_MS = DAY_START_HOUR * 3_600_000L

    val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    val LOCALE: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
    val WEEK_START: DayOfWeek = DayOfWeek.MONDAY

    private val timeFormat = DateTimeFormatter.ofPattern("hh:mm a", LOCALE)
    private val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", LOCALE)
    private val numericDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy", LOCALE)

    /** "09:12 AM" */
    fun time(ms: Long): String = timeFormat.format(Instant.ofEpochMilli(ms).atZone(ZONE)).uppercase(LOCALE)

    /** "Tue, 1 Dec 2026" */
    fun date(ms: Long): String = dateFormat.format(Instant.ofEpochMilli(ms).atZone(ZONE))

    /** "01/12/2026" */
    fun numericDate(ms: Long): String = numericDateFormat.format(Instant.ofEpochMilli(ms).atZone(ZONE))

    /** The Sutra day a moment belongs to: 03:59 AM counts as the previous day, 04:00 AM starts the new one. */
    fun toLocalDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms - DAY_SHIFT_MS).atZone(ZONE).toLocalDate()

    /** Start (04:00 AM IST) of the Sutra day that contains [ms]. */
    fun startOfDay(ms: Long): Long = startOfDay(toLocalDate(ms))

    /** Start (04:00 AM IST) of the given Sutra day. India has no daylight saving, so adding the shift is exact. */
    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(ZONE).toInstant().toEpochMilli() + DAY_SHIFT_MS

    /** Start of the Sutra week (Monday 04:00 AM IST) that contains [ms]. */
    fun startOfWeek(ms: Long): Long =
        startOfDay(toLocalDate(ms).with(java.time.temporal.TemporalAdjusters.previousOrSame(WEEK_START)))

    /** "Tue, 1 Dec 2026 (4:00 AM - 4:00 AM)" for the Sutra day containing [ms]. */
    fun dayLabel(ms: Long): String =
        dateFormat.format(toLocalDate(ms)) + " (" + DAY_START_HOUR + ":00 AM – " + DAY_START_HOUR + ":00 AM)"
}
