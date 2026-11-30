package com.example.util.simpletimetracker.feature_phone_insights.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceInsightsTest {

    private val min = 60_000L

    @Test
    fun `app time is split between the places where it was used`() {
        val segments = listOf(PlaceSegment(0, 60 * min, 1L), PlaceSegment(60 * min, 120 * min, null))
        val sessions = listOf(
            AppSession("insta", 10 * min, 30 * min),
            AppSession("insta", 50 * min, 70 * min),
        )
        val result = PlaceInsights.appTimePerPlace(sessions, segments)
        assertEquals(30 * min, result[1L]?.get("insta"))
        assertEquals(10 * min, result[null]?.get("insta"))
    }

    @Test
    fun `context totals separate place, moving and away-still time`() {
        val home = SavedPlace(1, "Home", 18.5204, 73.8567, 100f)
        fun fix(t: Long, lat: Double, lon: Double, speed: Float = 0f) = Fix(t, lat, lon, 30f, speed, false, true)
        val fixes = listOf(
            fix(0, 18.5204, 73.8567),
            fix(10 * min, 18.5204, 73.8567),
            fix(20 * min, 18.7, 73.9, speed = 3f),
            fix(30 * min, 18.7, 73.9),
            fix(40 * min, 18.7, 73.9),
        )
        val totals = PlaceInsights.contextTotals(fixes, listOf(home), emptyList())
        assertEquals(20 * min, totals.perContextMs[PlaceContext.AT_SAVED_PLACE])
        assertEquals(10 * min, totals.perContextMs[PlaceContext.MOVING])
        assertEquals(10 * min, totals.perContextMs[PlaceContext.AWAY_STILL])
    }
}
