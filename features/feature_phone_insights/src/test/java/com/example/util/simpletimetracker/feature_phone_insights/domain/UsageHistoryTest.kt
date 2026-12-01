package com.example.util.simpletimetracker.feature_phone_insights.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageHistoryTest {

    private val hour = 3_600_000L
    private val day = 24 * hour

    @Test
    fun `session crossing an hour is split between both hours`() {
        val start = 1_000_000_000L
        val h = UsageHistory.build(listOf(AppSession("a", start + hour - 600_000, start + hour + 1_200_000)), start, 2)
        assertEquals(600_000L, h.heat[0][0])
        assertEquals(1_200_000L, h.heat[0][1])
        assertEquals(1_800_000L, h.dayTotals[0])
    }

    @Test
    fun `session crossing the day boundary goes to next day`() {
        val start = 0L
        val h = UsageHistory.build(listOf(AppSession("a", day - 1_000, day + 2_000)), start, 2)
        assertEquals(1_000L, h.dayTotals[0])
        assertEquals(2_000L, h.dayTotals[1])
        assertEquals(1_000L, h.heat[0][23])
        assertEquals(2_000L, h.heat[1][0])
    }

    @Test
    fun `sessions outside the range are ignored and levels scale`() {
        val h = UsageHistory.build(listOf(AppSession("a", -5_000, -1_000)), 0L, 1)
        assertEquals(0L, h.dayTotals[0])
        assertEquals(0, UsageHistory.level(0, 100))
        assertEquals(4, UsageHistory.level(100, 100))
        assertEquals(1, UsageHistory.level(10, 100))
        assertEquals(2, UsageHistory.level(30, 100))
    }
}
