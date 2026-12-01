package com.example.util.simpletimetracker.feature_phone_insights.habit

import com.example.util.simpletimetracker.feature_phone_insights.domain.Retention
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimerBlock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetentionPurgeTest {

    private class FakeSource(val ends: MutableList<Long>) : HabitDataSource {
        var failing = false
        override suspend fun spans(fromMs: Long, toMs: Long): List<HabitSpan> = emptyList()
        override suspend fun blocks(fromMs: Long, toMs: Long): List<TimerBlock> = emptyList()
        override suspend fun deleteTimerRecords() {
            ends.clear()
        }
        override suspend fun pickerActivities(): List<PickerActivity> = emptyList()
        override suspend fun removeActivities(ids: List<Long>) = Unit
        override suspend fun deleteTimerRecordsBefore(beforeMs: Long) {
            if (failing) error("tracker unreachable")
            ends.removeAll { it < beforeMs }
        }
    }

    private val day = 86_400_000L

    @Test
    fun `retention cutoff removes timer records older than the chosen days`() = runBlocking {
        val now = 1_000 * day
        val source = FakeSource(mutableListOf(now - 100 * day, now - 31 * day, now - 5 * day))
        HabitBridge.install { source }
        val ok = HabitBridge.purgeTimerRecordsBefore(Retention.cutoffMs(now, 30))
        assertTrue(ok)
        assertEquals(listOf(now - 5 * day), source.ends)
    }

    @Test
    fun `a tracker that cannot be reached never breaks the collection run`() = runBlocking {
        val source = FakeSource(mutableListOf(1L)).apply { failing = true }
        HabitBridge.install { source }
        assertFalse(HabitBridge.purgeTimerRecordsBefore(10L))
    }
}
