package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.app.DatePickerDialog
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import java.time.LocalDate

data class ReportTabData(val nowMs: Long, val history: com.example.util.simpletimetracker.feature_phone_insights.domain.UsageHistory?)

/**
 * The Report tab. A [Today] [Yesterday] [Weekly] switch at the top picks the report; whichever is selected is the one
 * that opens in Preview and edit and goes to WhatsApp. It always starts on Today (the choice is never saved).
 * Weekly is the last 7 Sutra days ending today. Any other date is a small option below.
 */
class ReportTabFragment : ScreenFragment<ReportTabData>() {

    private enum class Choice(val label: String) { TODAY("Today"), YESTERDAY("Yesterday"), WEEKLY("Weekly") }

    override val screenTitle: String get() = getString(R.string.pi_nav_report)
    override val usesRange: Boolean = false

    private var choice = Choice.TODAY
    private var holder: LinearLayout? = null
    private var nowMs = 0L

    private var history: com.example.util.simpletimetracker.feature_phone_insights.domain.UsageHistory? = null

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): ReportTabData = ReportTabData(
        nowMs,
        runCatching { com.example.util.simpletimetracker.feature_phone_insights.report.ReportLoader.history(requireContext().applicationContext, nowMs) }.getOrNull(),
    )

    override fun onDestroyView() {
        holder = null
        super.onDestroyView()
    }

    override fun render(data: ReportTabData, container: LinearLayout) {
        holder = container
        nowMs = data.nowMs
        history = data.history
        draw(container)
    }

    private fun draw(container: LinearLayout) {
        container.removeAllViews()
        val host = activity as? PhoneInsightsActivity ?: return
        container.addView(switch())
        val today = IndiaTime.startOfDay(nowMs)
        val yesterday = IndiaTime.startOfDay(IndiaTime.toLocalDate(today).minusDays(1))
        val (title, subtitle, note) = when (choice) {
            Choice.TODAY -> Triple(
                "Today so far",
                IndiaTime.todaySoFarTitle(nowMs).removePrefix("Today so far — "),
                "Fresh numbers are collected when you open the preview. Share it whenever you like.",
            )
            Choice.YESTERDAY -> Triple("Yesterday", IndiaTime.dayLabel(yesterday), "The whole Sutra day, 4:00 AM to 4:00 AM.")
            Choice.WEEKLY -> Triple(
                "Weekly report",
                IndiaTime.date(IndiaTime.startOfDay(IndiaTime.toLocalDate(today).minusDays(WEEK_BACK))) + " to " + IndiaTime.date(today),
                "The last 7 Sutra days: totals for each day and your top apps for the week.",
            )
        }
        val card = ui.card(container, title, subtitle)
        card.addView(ui.muted(note))
        card.addView(ui.spacer(Ui.SPACE_3))
        card.addView(
            ui.primaryButton("Share report") {
                host.open(
                    when (choice) {
                        Choice.TODAY -> PreviewFragment.today()
                        Choice.YESTERDAY -> PreviewFragment.day(yesterday)
                        Choice.WEEKLY -> PreviewFragment.week()
                    },
                )
            },
        )
        if (choice == Choice.WEEKLY) {
            history?.let { h ->
                val week = ui.card(container, "Phone use per day", "Average " + com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters.duration(h.averageMs) + " a day")
                week.addView(HistoryViews.weekStrip(ui, h))
                val heat = ui.card(container, "When you use your phone", "Darker means more use. Each row is a day, each column an hour from 4 AM")
                heat.addView(HistoryViews.heatmap(ui, h))
            }
        }
        container.addView(ui.textButton("Pick another date") { pickDay(host) })
    }

    /** Three-part switch. Tapping redraws this screen only; nothing is stored. */
    private fun switch(): View {
        val track = LinearLayout(requireContext()).apply {
            gravity = Gravity.CENTER
            setPadding(ui.dp(Ui.SPACE_1), ui.dp(Ui.SPACE_1), ui.dp(Ui.SPACE_1), ui.dp(Ui.SPACE_1))
            background = ui.rounded(ui.secondaryContainer, TRACK_RADIUS_DP)
        }
        Choice.values().forEach { option ->
            val selected = choice == option
            track.addView(
                ui.text(option.label, Ui.BODY, bold = true, color = if (selected) ui.onAccent else ui.textPrimary).apply {
                    gravity = Gravity.CENTER
                    minHeight = ui.dp(44)
                    if (selected) background = ui.rounded(ui.accent, TRACK_RADIUS_DP)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    isClickable = true
                    contentDescription = option.label
                    setOnClickListener {
                        Motion.haptic(it)
                        if (choice != option) {
                            choice = option
                            holder?.let(::draw)
                        }
                    }
                },
            )
        }
        return LinearLayout(requireContext()).apply {
            setPadding(ui.dp(Ui.SPACE_2), ui.dp(Ui.SPACE_2), ui.dp(Ui.SPACE_2), ui.dp(Ui.SPACE_2))
            addView(track, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun pickDay(host: PhoneInsightsActivity) {
        val keepDays = InsightsPrefs.get(requireContext()).retentionDays
        val today = IndiaTime.toLocalDate(nowMs)
        DatePickerDialog(
            requireContext(),
            { _, y, m, d -> host.open(PreviewFragment.day(IndiaTime.startOfDay(LocalDate.of(y, m + 1, d)))) },
            today.year, today.monthValue - 1, today.dayOfMonth,
        ).apply {
            datePicker.maxDate = nowMs
            datePicker.minDate = nowMs - keepDays * DAY_MS
            setTitle("Pick a day")
            show()
        }
    }

    private companion object {
        const val DAY_MS = 86_400_000L
        const val WEEK_BACK = 6L
        const val TRACK_ALPHA = 20
        const val TRACK_RADIUS_DP = 22
    }
}
