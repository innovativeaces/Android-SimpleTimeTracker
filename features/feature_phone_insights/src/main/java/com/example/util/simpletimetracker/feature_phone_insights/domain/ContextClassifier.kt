package com.example.util.simpletimetracker.feature_phone_insights.domain

enum class PlaceContext(val label: String) {
    AT_SAVED_PLACE("At saved place"),
    AWAY_STILL("Away and still"),
    MOVING("Moving"),
}

data class ContextSample(
    val atSavedPlace: Boolean,
    val motion: MotionType,
    val speedMps: Float,
    val onWifi: Boolean,
    val accuracyM: Float,
    val isGps: Boolean,
)

data class ContextResult(
    val context: PlaceContext,
    /** An estimate only, never shown as a fact. */
    val probablyOutdoor: Boolean,
)

/** Honest "indoor / outdoor" view: place context plus a clearly-labelled outdoor estimate. */
object ContextClassifier {

    private const val MOVING_SPEED_MPS = 1.0f
    private const val GOOD_GNSS_ACCURACY_M = 20f
    private val ON_FOOT_OR_BIKE = setOf(MotionType.WALKING, MotionType.RUNNING, MotionType.CYCLING)
    private val MOVING_TYPES = ON_FOOT_OR_BIKE + MotionType.VEHICLE

    fun classify(s: ContextSample): ContextResult {
        val moving = s.motion in MOVING_TYPES ||
            (s.motion == MotionType.UNKNOWN && s.speedMps >= MOVING_SPEED_MPS)
        val context = when {
            s.atSavedPlace && s.motion != MotionType.VEHICLE -> PlaceContext.AT_SAVED_PLACE
            moving -> PlaceContext.MOVING
            else -> PlaceContext.AWAY_STILL
        }
        val goodGnss = s.isGps && s.accuracyM > 0f && s.accuracyM <= GOOD_GNSS_ACCURACY_M
        val outdoor = !s.atSavedPlace && s.motion != MotionType.VEHICLE &&
            ((!s.onWifi && s.motion in ON_FOOT_OR_BIKE) || goodGnss)
        return ContextResult(context, outdoor)
    }
}

/** Fallback when Play Services activity recognition is not available. */
object MotionFromFixes {

    private const val MAX_PAIR_GAP_MS = 10 * 60_000L

    fun estimate(fixes: List<Fix>): List<ActivityEvent> {
        val sorted = fixes.sortedBy { it.timeMs }
        val result = mutableListOf<ActivityEvent>()
        for (i in 1 until sorted.size) {
            val a = sorted[i - 1]
            val b = sorted[i]
            val dt = b.timeMs - a.timeMs
            if (dt <= 0 || dt > MAX_PAIR_GAP_MS) continue
            val speed = Geo.distanceM(a.lat, a.lon, b.lat, b.lon) / (dt / 1000.0)
            val type = when {
                speed < 0.5 -> MotionType.STILL
                speed < 2.2 -> MotionType.WALKING
                speed < 5.5 -> MotionType.CYCLING
                else -> MotionType.VEHICLE
            }
            result.add(ActivityEvent(a.timeMs, type))
        }
        return result
    }
}

object ActivitySegmenter {

    private const val MAX_SEGMENT_MS = 12 * 3_600_000L

    /** Milliseconds per motion type inside [fromMs, toMs). Each event lasts until the next one. */
    fun timePerMotion(
        events: List<ActivityEvent>,
        fromMs: Long,
        toMs: Long,
        nowMs: Long,
    ): Map<MotionType, Long> {
        val sorted = events.sortedBy { it.timeMs }
        val result = LinkedHashMap<MotionType, Long>()
        for (i in sorted.indices) {
            val e = sorted[i]
            val naturalEnd = sorted.getOrNull(i + 1)?.timeMs ?: nowMs
            val end = minOf(naturalEnd, e.timeMs + MAX_SEGMENT_MS, toMs)
            val start = maxOf(e.timeMs, fromMs)
            if (end > start) result[e.motion] = (result[e.motion] ?: 0L) + (end - start)
        }
        return result
    }

    fun motionAt(events: List<ActivityEvent>, timeMs: Long): MotionType {
        val e = events.lastOrNull { it.timeMs <= timeMs } ?: return MotionType.UNKNOWN
        return if (timeMs - e.timeMs > MAX_SEGMENT_MS) MotionType.UNKNOWN else e.motion
    }
}

/** Daily steps from the cumulative-since-boot step counter. */
object StepAccumulator {

    data class State(val steps: Long, val lastRaw: Long)

    /**
     * First reading of a new day. The counter keeps counting across midnight, so steps are
     * measured from yesterday's last raw value when we have it, otherwise from now (zero steps).
     */
    fun startOfDay(yesterday: State?, raw: Long): State {
        if (yesterday == null) return State(0L, raw)
        return apply(State(0L, yesterday.lastRaw), raw)
    }

    fun apply(previous: State?, raw: Long): State {
        if (previous == null || previous.lastRaw < 0) return State(previous?.steps ?: 0L, raw)
        val delta = if (raw >= previous.lastRaw) raw - previous.lastRaw else raw
        return State(previous.steps + delta, raw)
    }
}
