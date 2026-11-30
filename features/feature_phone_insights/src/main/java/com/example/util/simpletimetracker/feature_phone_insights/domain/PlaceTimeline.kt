package com.example.util.simpletimetracker.feature_phone_insights.domain

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {

    private const val EARTH_RADIUS_M = 6_371_000.0

    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(a))
    }
}

/** Groups location fixes into per-place time and stays. All logic is local and pure. */
object PlaceTimeline {

    const val MIN_STAY_MS = 10 * 60_000L
    const val MAX_GAP_MS = 30 * 60_000L
    const val AWAY_CLUSTER_M = 150.0

    /** Id of the nearest saved place whose radius contains the fix, or null (away). */
    fun placeIdFor(fix: Fix, places: List<SavedPlace>): Long? {
        return places
            .map { it to Geo.distanceM(fix.lat, fix.lon, it.lat, it.lon) }
            .filter { (place, dist) -> dist <= place.radiusM }
            .minByOrNull { it.second }
            ?.first?.id
    }

    /**
     * Label time between consecutive fixes. A gap longer than [maxGapMs] is treated as
     * "no data" (tracking was off) and is not counted anywhere.
     */
    fun segments(
        fixes: List<Fix>,
        places: List<SavedPlace>,
        maxGapMs: Long = MAX_GAP_MS,
    ): List<PlaceSegment> {
        val sorted = fixes.sortedBy { it.timeMs }
        val result = mutableListOf<PlaceSegment>()
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (b.timeMs - a.timeMs > maxGapMs || b.timeMs <= a.timeMs) continue
            val idA = placeIdFor(a, places)
            val idB = placeIdFor(b, places)
            if (idA == idB) {
                result.add(PlaceSegment(a.timeMs, b.timeMs, idA))
            } else {
                val mid = (a.timeMs + b.timeMs) / 2
                result.add(PlaceSegment(a.timeMs, mid, idA))
                result.add(PlaceSegment(mid, b.timeMs, idB))
            }
        }
        return mergeAdjacent(result)
    }

    private fun mergeAdjacent(list: List<PlaceSegment>): List<PlaceSegment> {
        val out = mutableListOf<PlaceSegment>()
        for (s in list) {
            val last = out.lastOrNull()
            if (last != null && last.placeId == s.placeId && last.endMs == s.startMs) {
                out[out.lastIndex] = last.copy(endMs = s.endMs)
            } else {
                out.add(s)
            }
        }
        return out
    }

    /** Milliseconds per place id (null key = Away), clipped to [fromMs, toMs). */
    fun timePerPlace(segments: List<PlaceSegment>, fromMs: Long, toMs: Long): Map<Long?, Long> {
        val result = LinkedHashMap<Long?, Long>()
        for (s in segments) {
            val start = maxOf(s.startMs, fromMs)
            val end = minOf(s.endMs, toMs)
            if (end > start) result[s.placeId] = (result[s.placeId] ?: 0L) + (end - start)
        }
        return result
    }

    /** Stays of at least [minStayMs]: same saved place, or fixes within [AWAY_CLUSTER_M] of the first one. */
    fun stays(
        fixes: List<Fix>,
        places: List<SavedPlace>,
        minStayMs: Long = MIN_STAY_MS,
        maxGapMs: Long = MAX_GAP_MS,
    ): List<Stay> {
        val sorted = fixes.sortedBy { it.timeMs }
        val result = mutableListOf<Stay>()
        var group = mutableListOf<Fix>()
        var groupPlace: Long? = null

        fun flush() {
            val first = group.firstOrNull() ?: return
            val last = group.last()
            if (last.timeMs - first.timeMs >= minStayMs) {
                result.add(Stay(first.timeMs, last.timeMs, groupPlace, first.lat, first.lon))
            }
            group = mutableListOf()
        }

        for (fix in sorted) {
            val place = placeIdFor(fix, places)
            val first = group.firstOrNull()
            val belongs = first != null &&
                fix.timeMs - group.last().timeMs <= maxGapMs &&
                place == groupPlace &&
                (place != null || Geo.distanceM(first.lat, first.lon, fix.lat, fix.lon) <= AWAY_CLUSTER_M)
            if (!belongs) {
                flush()
                groupPlace = place
            }
            group.add(fix)
        }
        flush()
        return result
    }
}
