package com.example.util.simpletimetracker.feature_phone_insights.collector

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.example.util.simpletimetracker.feature_phone_insights.domain.RawEvent
import com.example.util.simpletimetracker.feature_phone_insights.domain.RawEventType

/** Reads the OS usage event log. Only package names and timestamps are kept. */
class UsageEventReader(context: Context) {

    private val manager = context.applicationContext
        .getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    /** Null means "could not read" (no access, or phone locked), so the caller must not advance. */
    fun read(fromMs: Long, toMs: Long): List<RawEvent>? {
        val usage = manager ?: return null
        val events = try {
            usage.queryEvents(fromMs, toMs)
        } catch (e: SecurityException) {
            return null
        } ?: return null
        val result = mutableListOf<RawEvent>()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val type = mapType(event.eventType) ?: continue
            result += RawEvent(event.timeStamp, type, event.packageName.orEmpty())
        }
        return result
    }

    private fun mapType(code: Int): RawEventType? = when (code) {
        EVENT_FOREGROUND -> RawEventType.RESUMED
        EVENT_BACKGROUND -> RawEventType.PAUSED
        EVENT_SCREEN_INTERACTIVE -> RawEventType.SCREEN_ON
        EVENT_SCREEN_NON_INTERACTIVE -> RawEventType.SCREEN_OFF
        EVENT_KEYGUARD_HIDDEN -> RawEventType.UNLOCK
        EVENT_DEVICE_SHUTDOWN -> RawEventType.SHUTDOWN
        else -> null
    }

    private companion object {
        // Literal values of UsageEvents.Event constants, some of which need a higher API level.
        const val EVENT_FOREGROUND = 1
        const val EVENT_BACKGROUND = 2
        const val EVENT_SCREEN_INTERACTIVE = 15
        const val EVENT_SCREEN_NON_INTERACTIVE = 16
        const val EVENT_KEYGUARD_HIDDEN = 18
        const val EVENT_DEVICE_SHUTDOWN = 26
    }
}
