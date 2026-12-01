package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.domain.ActivitySegmenter
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.MotionFromFixes
import com.example.util.simpletimetracker.feature_phone_insights.domain.MotionType
import com.example.util.simpletimetracker.feature_phone_insights.motion.ActivityRecognitionRegistrar
import java.time.Instant
import java.util.Locale

data class ActivityData(
    val stepsPerDay: List<Pair<Long, Long>>,
    val perMotion: Map<MotionType, Long>,
    val estimated: Boolean,
)

/** Steps per day and time spent still / walking / running / cycling / in a vehicle. */
class ActivityFragment : ScreenFragment<ActivityData>() {

    override val screenTitle: String = "Activity and steps"

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): ActivityData {
        val steps = repo.stepDays(fromMs, toMs).map { it.dayStartMs to it.steps }
        var events = repo.activityEvents(fromMs, toMs)
        var estimated = false
        if (events.isEmpty()) {
            events = MotionFromFixes.estimate(repo.fixes(fromMs, toMs))
            estimated = true
        }
        return ActivityData(steps, ActivitySegmenter.timePerMotion(events, fromMs, toMs, nowMs), estimated)
    }

    override fun render(data: ActivityData, container: LinearLayout) {
        val totalSteps = data.stepsPerDay.sumOf { it.second }
        val hero = ui.card(container, getString(R.string.pi_t_steps))
        hero.addView(ui.text(String.format(com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.LOCALE, "%,d", totalSteps), Ui.DISPLAY, bold = true, color = ui.accent))
        hero.addView(ui.muted(if (data.stepsPerDay.isEmpty()) getString(R.string.pi_t_no_steps_counted_yet_allow_physical) else "in this period"))
        if (data.stepsPerDay.size > 1) {
            hero.addView(ui.spacer(Ui.SPACE_3))
            Widgets.barChart(
                ui, hero,
                data.stepsPerDay.map { (day, steps) ->
                    Widgets.Bar(day, steps / THOUSAND, Instant.ofEpochMilli(day).atZone(zone).dayOfMonth.toString())
                },
                suffix = "k",
            )
        }
        val motion = ui.card(
            container, getString(R.string.pi_t_time_by_activity),
            if (data.estimated) getString(R.string.pi_t_estimated_from_your_location_it_is) else getString(R.string.pi_t_from_your_phone_s_activity_recognition),
        )
        val sorted = data.perMotion.filterKeys { it != MotionType.UNKNOWN }.entries.sortedByDescending { it.value }
        if (sorted.isEmpty()) {
            ui.emptyState(motion, R.drawable.ic_directions_walk_24px, getString(R.string.pi_t_nothing_recorded_yet_turn_on_places))
            return
        }
        val max = sorted.first().value
        sorted.forEachIndexed { i, (type, ms) ->
            if (i > 0) motion.addView(ui.spacer(Ui.SPACE_2))
            motion.addView(Widgets.labelValueRow(ui, type.label, Formatters.duration(ms)))
            motion.addView(ui.progressBar(ms.toFloat() / max, ui.accent))
        }
        if (!ActivityRecognitionRegistrar.isSupported) {
            motion.addView(ui.spacer(Ui.SPACE_3))
            motion.addView(ui.muted(getString(R.string.pi_t_this_build_has_no_google_play)))
        }
    }

    private companion object {
        const val THOUSAND = 1000f
    }
}
