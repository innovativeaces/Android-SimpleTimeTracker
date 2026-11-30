package com.example.util.simpletimetracker.feature_phone_insights.domain

/** Turns raw usage events into per-app foreground sessions. */
object SessionBuilder {

    const val MERGE_GAP_MS = 2_000L
    private const val IDLE_LOOKBACK_MS = 60_000L

    data class Result(
        /** Sessions closed by a pause / screen-off / shutdown event. */
        val closed: List<AppSession>,
        /** Sessions still running at "now"; end is provisional. */
        val open: List<AppSession>,
        val lastEventMs: Long,
    ) {
        /** Time from which the next collection must re-read events. */
        fun nextCheckpoint(previous: Long, nowMs: Long): Long {
            val earliestOpen = open.minOfOrNull { it.startMs }
            return when {
                earliestOpen != null -> earliestOpen
                lastEventMs > 0 -> lastEventMs
                else -> maxOf(previous, nowMs - IDLE_LOOKBACK_MS)
            }
        }
    }

    fun build(events: List<RawEvent>, nowMs: Long): Result {
        val open = LinkedHashMap<String, Long>()
        val closed = mutableListOf<AppSession>()
        var lastEvent = 0L

        fun close(pkg: String, end: Long) {
            val start = open.remove(pkg) ?: return
            if (end > start) closed += AppSession(pkg, start, end)
        }

        fun closeAll(end: Long, except: String? = null) {
            open.keys.filter { it != except }.forEach { close(it, end) }
        }

        for (event in events.sortedBy { it.timeMs }) {
            lastEvent = maxOf(lastEvent, event.timeMs)
            when (event.type) {
                RawEventType.RESUMED -> {
                    // A resume implies every other app left the foreground (covers a missing pause).
                    closeAll(event.timeMs, except = event.packageName)
                    if (!open.containsKey(event.packageName)) open[event.packageName] = event.timeMs
                }
                RawEventType.PAUSED -> close(event.packageName, event.timeMs)
                RawEventType.SCREEN_OFF, RawEventType.SHUTDOWN -> closeAll(event.timeMs)
                RawEventType.SCREEN_ON, RawEventType.UNLOCK -> Unit
            }
        }

        val openSessions = open.map { (pkg, start) -> AppSession(pkg, start, maxOf(start, nowMs)) }
        return Result(SessionMerger.merge(closed), openSessions, lastEvent)
    }
}

object SessionMerger {

    /** Merges same-app sessions separated by a tiny gap (activity switches inside one app). */
    fun merge(sessions: List<AppSession>, gapMs: Long = SessionBuilder.MERGE_GAP_MS): List<AppSession> {
        val result = mutableListOf<AppSession>()
        sessions.groupBy { it.packageName }.forEach { (_, list) ->
            var current: AppSession? = null
            for (s in list.sortedBy { it.startMs }) {
                val c = current
                current = when {
                    c == null -> s
                    s.startMs - c.endMs <= gapMs -> c.copy(endMs = maxOf(c.endMs, s.endMs))
                    else -> {
                        result += c
                        s
                    }
                }
            }
            current?.let { result += it }
        }
        return result.sortedBy { it.startMs }
    }
}
