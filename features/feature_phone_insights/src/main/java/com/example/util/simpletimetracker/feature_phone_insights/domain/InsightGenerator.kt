package com.example.util.simpletimetracker.feature_phone_insights.domain

data class WeekSummary(
    val totalMs: Long,
    val unlocks: Int,
    /** Display name to milliseconds. */
    val perAppMs: Map<String, Long>,
    /** Screen-on milliseconds per hour of day (24 entries). */
    val hourlyMs: List<Long>,
    val longestGapMs: Long,
)

/** Short plain-language sentences for the weekly report. No judging, no scores. */
object InsightGenerator {

    private const val MAX_INSIGHTS = 6
    private const val MIN_TOTAL_CHANGE_PERCENT = 5
    private const val MIN_APP_CHANGE_PERCENT = 25
    private const val MIN_APP_CHANGE_MS = 10 * 60_000L
    private const val MIN_NIGHT_MS = 10 * 60_000L
    private const val MIN_GAP_MS = 3_600_000L
    private val NIGHT_HOURS = listOf(23, 0, 1)

    fun generate(thisWeek: WeekSummary, lastWeek: WeekSummary?): List<String> {
        val out = mutableListOf<String>()
        if (thisWeek.totalMs <= 0L) return listOf("Not enough data yet. Insights appear after a day or two of tracking.")
        if (lastWeek != null) {
            totalChange(thisWeek, lastWeek)?.let(out::add)
            out.addAll(appChanges(thisWeek, lastWeek))
        }
        nightUse(thisWeek)?.let(out::add)
        if (thisWeek.longestGapMs >= MIN_GAP_MS) {
            out.add("Longest phone-free gap: ${Formatters.duration(thisWeek.longestGapMs)}.")
        }
        topApp(thisWeek)?.let(out::add)
        return out.take(MAX_INSIGHTS)
    }

    private fun totalChange(a: WeekSummary, b: WeekSummary): String? {
        val pct = Formatters.percentChange(a.totalMs, b.totalMs) ?: return null
        if (kotlin.math.abs(pct) < MIN_TOTAL_CHANGE_PERCENT) return "Screen time is about the same as last week."
        val dir = if (pct > 0) "higher" else "lower"
        return "Screen time is ${kotlin.math.abs(pct)}% $dir than last week " +
            "(${Formatters.duration(a.totalMs)} vs ${Formatters.duration(b.totalMs)})."
    }

    private fun appChanges(a: WeekSummary, b: WeekSummary): List<String> {
        return a.perAppMs.entries
            .sortedByDescending { it.value }
            .take(5)
            .mapNotNull { (name, ms) ->
                val prev = b.perAppMs[name] ?: return@mapNotNull null
                val pct = Formatters.percentChange(ms, prev) ?: return@mapNotNull null
                val enough = kotlin.math.abs(ms - prev) >= MIN_APP_CHANGE_MS
                if (enough && kotlin.math.abs(pct) >= MIN_APP_CHANGE_PERCENT) {
                    "$name ${Formatters.signedPercent(pct)} vs last week."
                } else {
                    null
                }
            }
            .take(2)
    }

    private fun nightUse(week: WeekSummary): String? {
        if (week.hourlyMs.size < UsageAggregator.HOURS_IN_DAY) return null
        val night = NIGHT_HOURS.sumOf { week.hourlyMs[it] }
        if (night < MIN_NIGHT_MS) return null
        return "Night use 11pm-2am: ${Formatters.duration(night)}."
    }

    private fun topApp(week: WeekSummary): String? {
        val top = week.perAppMs.maxByOrNull { it.value } ?: return null
        return "Most-used app: ${top.key} (${Formatters.duration(top.value)})."
    }
}
