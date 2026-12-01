package com.example.util.simpletimetracker.feature_phone_insights.habit

import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitMathTest {

    private val zone = IndiaTime.ZONE
    private fun ms(day: Int, hour: Int) = LocalDateTime.of(2026, 3, day, hour, 0).atZone(IndiaTime.ZONE).toInstant().toEpochMilli()
    private fun span(day: Int, from: Int, to: Int, name: String = "Work") = HabitSpan(ms(day, from), ms(day, to), name)

    @Test
    fun `streak counts consecutive days ending today`() {
        val s = HabitMath.summarize(listOf(span(8, 9, 10), span(9, 9, 10), span(10, 9, 10)), ms(10, 12), zone)
        assertEquals(3, s.streakDays)
    }

    @Test
    fun `untracked today keeps yesterday's streak alive`() {
        val s = HabitMath.summarize(listOf(span(8, 9, 10), span(9, 9, 10)), ms(10, 8), zone)
        assertEquals(2, s.streakDays)
        assertTrue(s.insight.contains("streak"))
    }

    @Test
    fun `a missed day resets the streak`() {
        val s = HabitMath.summarize(listOf(span(7, 9, 10), span(10, 9, 10)), ms(10, 12), zone)
        assertEquals(1, s.streakDays)
    }

    @Test
    fun `no data gives zero streak and a friendly start line`() {
        val s = HabitMath.summarize(emptyList(), ms(10, 12), zone)
        assertEquals(0, s.streakDays)
        assertEquals("Start your streak today", s.streakLabel)
        assertTrue(s.insight.startsWith("A fresh day"))
    }

    @Test
    fun `a session over the 4 AM day boundary counts for both days`() {
        val overnight = HabitSpan(ms(10, 2), ms(10, 6), "Sleep")
        val s = HabitMath.summarize(listOf(overnight), ms(10, 12), zone)
        assertEquals(2, s.streakDays)
        assertEquals(2 * 3_600_000L, s.todayMs)
        assertEquals(2 * 3_600_000L, s.yesterdayMs)
    }

    @Test
    fun `top activity today is the longest one`() {
        val s = HabitMath.summarize(listOf(span(10, 9, 10, "Email"), span(10, 10, 13, "Lab")), ms(10, 14), zone)
        assertEquals("Lab", s.topToday)
        assertEquals("4h tracked today, mostly Lab.", s.insight)
    }

    @Test
    fun `greeting follows the hour`() {
        assertEquals("Good morning", HabitMath.greeting(8))
        assertEquals("Good evening", HabitMath.greeting(19))
    }
}

class ReminderDelayTest {
    @Test
    fun `before the hour waits until today at that hour`() {
        val d = ReminderWorker.delayUntilHour(19, LocalDateTime.of(2026, 3, 10, 9, 30))
        assertEquals(9 * 60 + 30L, d.toMinutes())
    }

    @Test
    fun `after the hour waits until tomorrow`() {
        val d = ReminderWorker.delayUntilHour(19, LocalDateTime.of(2026, 3, 10, 20, 0))
        assertEquals(23 * 60L, d.toMinutes())
    }
}
