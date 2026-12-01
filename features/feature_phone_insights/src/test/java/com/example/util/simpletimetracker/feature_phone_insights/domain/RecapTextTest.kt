package com.example.util.simpletimetracker.feature_phone_insights.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class RecapTextTest {

    private val hour = 3_600_000L
    private val minute = 60_000L

    @Test
    fun `today line lists time top three apps and focus`() {
        val text = RecapText.todayLine(3 * hour + 5 * minute, listOf("WhatsApp", "Chrome", "YouTube", "Maps"), 2)
        assertEquals("Today: 3h 5m on phone, top apps WhatsApp, Chrome, YouTube, focus 2 stretches", text)
    }

    @Test
    fun `today line handles no apps and one stretch`() {
        assertEquals("Today: 40m on phone, focus 1 stretch", RecapText.todayLine(40 * minute, emptyList(), 1))
        assertEquals("Today: 0m on phone, focus 0 stretches", RecapText.todayLine(0L, listOf(" "), 0))
    }

    @Test
    fun `week line shows signed difference`() {
        assertEquals("This week vs last: +1h 20m", RecapText.weekLine(10 * hour + 20 * minute, 9 * hour))
        assertEquals("This week vs last: -2h", RecapText.weekLine(8 * hour, 10 * hour))
    }

    @Test
    fun `week line says same for a tiny change and is null without last week`() {
        assertEquals("This week vs last: about the same", RecapText.weekLine(9 * hour + 2 * minute, 9 * hour))
        assertNull(RecapText.weekLine(9 * hour, 0L))
    }

    @Test
    fun `body adds the week line only on Monday`() {
        val monday = RecapText.body(hour, listOf("A"), 1, true, 10 * hour, 8 * hour)
        assertEquals("Today: 1h on phone, top apps A, focus 1 stretch\nThis week vs last: +2h", monday)
        val tuesday = RecapText.body(hour, listOf("A"), 1, false, 10 * hour, 8 * hour)
        assertFalse(tuesday.contains("This week"))
    }

    @Test
    fun `body on Monday without last week data has no week line`() {
        assertEquals("Today: 1h on phone, focus 0 stretches", RecapText.body(hour, emptyList(), 0, true, hour, 0L))
    }

    @Test
    fun `recap time is nine pm by default and half an hour after the reminder`() {
        assertEquals(21 to 0, RecapText.recapTime(false, 7, 15))
        assertEquals(19 to 45, RecapText.recapTime(true, 19, 15))
        assertEquals(22 to 0, RecapText.recapTime(true, 21, 30))
        assertEquals(0 to 10, RecapText.recapTime(true, 23, 40))
    }
}
