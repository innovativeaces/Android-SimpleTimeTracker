package com.example.util.simpletimetracker.feature_phone_insights.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecapTextTest {

    private val hour = 3_600_000L

    @Test
    fun `comparison reports up down and same`() {
        assertEquals("Up 50% from your usual", RecapText.comparison(3 * hour, 2 * hour))
        assertEquals("Down 50% from your usual", RecapText.comparison(hour, 2 * hour))
        assertEquals("About the same as your usual", RecapText.comparison(hour, hour + 1_000))
        assertNull(RecapText.comparison(hour, 0L))
    }

    @Test
    fun `body lists totals top apps and share hint`() {
        val text = RecapText.body(2 * hour, 40, listOf("WhatsApp" to hour, "Chrome" to 30 * 60_000L), hour)
        assertTrue(text.contains("Phone time 2h, 40 unlocks"))
        assertTrue(text.contains("Top: WhatsApp 1h, Chrome 30m"))
        assertTrue(text.contains("share it on WhatsApp"))
    }
}
