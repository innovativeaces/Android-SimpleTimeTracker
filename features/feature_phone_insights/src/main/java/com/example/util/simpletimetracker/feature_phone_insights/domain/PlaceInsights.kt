package com.example.util.simpletimetracker.feature_phone_insights.domain

data class ContextTotals(
    val perContextMs: Map<PlaceContext, Long>,
    /** An estimate, always shown with that word. */
    val probablyOutdoorMs: Long,
)

/** Combines places, app sessions and motion into the "combined" insights. */
object PlaceInsights {

    /** Per place id (null = Away): app package to milliseconds used there. */
    fun appTimePerPlace(
        sessions: List<AppSession>,
        segments: List<PlaceSegment>,
    ): Map<Long?, Map<String, Long>> {
        val sorted = segments.sortedBy { it.startMs }
        val result = LinkedHashMap<Long?, MutableMap<String, Long>>()
        for (s in sessions) {
            var i = firstEndingAfter(sorted, s.startMs)
            while (i < sorted.size && sorted[i].startMs < s.endMs) {
                val seg = sorted[i]
                val overlap = minOf(s.endMs, seg.endMs) - maxOf(s.startMs, seg.startMs)
                if (overlap > 0) {
                    val perApp = result.getOrPut(seg.placeId) { LinkedHashMap() }
                    perApp[s.packageName] = (perApp[s.packageName] ?: 0L) + overlap
                }
                i++
            }
        }
        return result
    }

    private fun firstEndingAfter(segments: List<PlaceSegment>, timeMs: Long): Int {
        var lo = 0
        var hi = segments.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (segments[mid].endMs > timeMs) hi = mid else lo = mid + 1
        }
        return lo
    }

    /** At saved place / Away and still / Moving, plus the "probably outdoor" estimate. */
    fun contextTotals(
        fixes: List<Fix>,
        places: List<SavedPlace>,
        motion: List<ActivityEvent>,
        maxGapMs: Long = PlaceTimeline.MAX_GAP_MS,
    ): ContextTotals {
        val sorted = fixes.sortedBy { it.timeMs }
        val totals = LinkedHashMap<PlaceContext, Long>()
        var outdoor = 0L
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val duration = sorted[i + 1].timeMs - a.timeMs
            if (duration <= 0 || duration > maxGapMs) continue
            val result = ContextClassifier.classify(
                ContextSample(
                    atSavedPlace = PlaceTimeline.placeIdFor(a, places) != null,
                    motion = ActivitySegmenter.motionAt(motion, a.timeMs),
                    speedMps = a.speedMps,
                    onWifi = a.onWifi,
                    accuracyM = a.accuracyM,
                    isGps = a.isGps,
                ),
            )
            totals[result.context] = (totals[result.context] ?: 0L) + duration
            if (result.probablyOutdoor) outdoor += duration
        }
        return ContextTotals(totals, outdoor)
    }
}
