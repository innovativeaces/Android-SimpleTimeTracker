package com.example.util.simpletimetracker.feature_phone_insights.habit

import com.example.util.simpletimetracker.feature_phone_insights.domain.TimerBlock

/** One activity in the setup picker. */
data class PickerActivity(val id: Long, val name: String, val colorArgb: Int)

/** Gives Sutra read access to the time tracker's records without a code dependency on the tracker. */
interface HabitDataSource {
    /** Tracked blocks between the two times, including a timer that is still running. Called off the main thread. */
    suspend fun spans(fromMs: Long, toMs: Long): List<HabitSpan>

    /** Same range as [spans] but with colour, tags, comment and running state. Called off the main thread. */
    suspend fun blocks(fromMs: Long, toMs: Long): List<TimerBlock>

    /** Removes every timer record and running timer (activity types stay). Used by "Delete everything". */
    suspend fun deleteTimerRecords()

    /** Removes finished timer records that ended before [beforeMs]. Running timers are never touched. Retention uses this. */
    suspend fun deleteTimerRecordsBefore(beforeMs: Long)

    /** Activities the person can keep or drop during setup. Makes sure the ready-made set exists first. */
    suspend fun pickerActivities(): List<PickerActivity>

    /** Removes the given activities (and their records). Only used by the setup picker. */
    suspend fun removeActivities(ids: List<Long>)

    /** Stops every running timer and starts [typeId] (single-activity switch, ignores the multitasking setting). */
    suspend fun switchTo(typeId: Long) {}

    /** Stops every running timer. */
    suspend fun stopAll() {}

    /** Saves a finished record. The caller already trimmed it so it does not overlap anything. */
    suspend fun saveRecord(typeId: Long, startMs: Long, endMs: Long) {}

    /** Id of the activity called [name] (case-insensitive), created with a neutral colour when it does not exist yet. */
    suspend fun findOrCreateActivity(name: String): Long = 0L

    /** Changes the activity and times of a finished record. */
    suspend fun updateRecord(recordId: Long, typeId: Long, startMs: Long, endMs: Long) {}
}

object HabitBridge {

    @Volatile
    private var provider: (() -> HabitDataSource)? = null

    /** True once the tracker is connected, even when it has no activities yet. */
    val isConnected: Boolean get() = provider != null

    fun install(provider: () -> HabitDataSource) {
        this.provider = provider
    }

    suspend fun summary(nowMs: Long, zone: java.time.ZoneId): HabitSummary? {
        val source = runCatching { provider?.invoke() }.getOrNull() ?: return null
        val from = nowMs - LOOKBACK_DAYS * DAY_MS
        val spans = try {
            source.spans(from, nowMs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        return HabitMath.summarize(spans, nowMs, zone)
    }

    /** Timer blocks for a report. Empty when the tracker is not reachable, so a report still builds. */
    suspend fun blocks(fromMs: Long, toMs: Long): List<TimerBlock> {
        val source = runCatching { provider?.invoke() }.getOrNull() ?: return emptyList()
        return try {
            source.blocks(fromMs, toMs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Clears timer records. Returns false when the tracker could not be reached. */
    suspend fun deleteTimerRecords(): Boolean {
        val source = runCatching { provider?.invoke() }.getOrNull() ?: return false
        return try {
            source.deleteTimerRecords()
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /** Retention: drops finished timer records older than the cutoff. Returns false when the tracker is not reachable. */
    suspend fun purgeTimerRecordsBefore(beforeMs: Long): Boolean {
        val source = runCatching { provider?.invoke() }.getOrNull() ?: return false
        return try {
            source.deleteTimerRecordsBefore(beforeMs)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    suspend fun pickerActivities(): List<PickerActivity> {
        val source = runCatching { provider?.invoke() }.getOrNull() ?: return emptyList()
        return try {
            source.pickerActivities()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun removeActivities(ids: List<Long>): Boolean {
        if (ids.isEmpty()) return true
        val source = runCatching { provider?.invoke() }.getOrNull() ?: return false
        return try {
            source.removeActivities(ids)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun <T> guarded(default: T, block: suspend (HabitDataSource) -> T): T {
        val source = runCatching { provider?.invoke() }.getOrNull() ?: return default
        return try {
            block(source)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            default
        }
    }

    suspend fun switchTo(typeId: Long): Boolean = guarded(false) {
        it.switchTo(typeId)
        true
    }

    suspend fun stopAll(): Boolean = guarded(false) {
        it.stopAll()
        true
    }

    /**
     * Saves [startMs, endMs) as [typeId] without overlapping the manual blocks in [existing]: only the free parts are
     * saved. Returns the saved spans (empty when everything was already recorded).
     */
    suspend fun saveRange(
        typeId: Long,
        startMs: Long,
        endMs: Long,
        existing: List<TimerBlock>,
        nowMs: Long,
    ): List<com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSpan> {
        val wanted = com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSpan(startMs, minOf(endMs, nowMs))
        // The caller's list can be stale (double tap, Enter twice), so the stored blocks are read again too.
        val taken = (existing + blocks(startMs, wanted.endMs)).map {
            com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSpan(it.startMs, if (it.running) nowMs else it.endMs)
        }
        val parts = com.example.util.simpletimetracker.feature_phone_insights.domain.OffPhone.freeParts(wanted, taken)
        val saved = guarded(false) { source ->
            parts.forEach { source.saveRecord(typeId, it.startMs, it.endMs) }
            true
        }
        return if (saved) parts else emptyList()
    }

    /** Activity id for a typed name, or 0 when the name is not usable or the tracker is not reachable. */
    suspend fun activityForTypedName(input: String): Long {
        val name = com.example.util.simpletimetracker.feature_phone_insights.domain.ActivityNames.clean(input) ?: return 0L
        return guarded(0L) { it.findOrCreateActivity(name) }
    }

    suspend fun updateRecord(recordId: Long, typeId: Long, startMs: Long, endMs: Long): Boolean =
        guarded(false) {
            it.updateRecord(recordId, typeId, startMs, endMs)
            true
        }

    private const val LOOKBACK_DAYS = 60L
    private const val DAY_MS = 86_400_000L
}
