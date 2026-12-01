package com.example.util.simpletimetracker.feature_phone_insights.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The one place for time rules. Sutra is for India only: Asia/Kolkata days (00:00 to 23:59 IST), 12-hour clock with
 * AM/PM, DD/MM/YYYY dates, weeks start on Monday. Nothing here follows the phone's own region settings.
 */
object IndiaTime {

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

    fun toLocalDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZONE).toLocalDate()

    /** Start of the IST day that contains [ms]. */
    fun startOfDay(ms: Long): Long = toLocalDate(ms).atStartOfDay(ZONE).toInstant().toEpochMilli()

    /** Start of the IST week (Monday) that contains [ms]. */
    fun startOfWeek(ms: Long): Long =
        toLocalDate(ms).with(java.time.temporal.TemporalAdjusters.previousOrSame(WEEK_START))
            .atStartOfDay(ZONE).toInstant().toEpochMilli()
}
