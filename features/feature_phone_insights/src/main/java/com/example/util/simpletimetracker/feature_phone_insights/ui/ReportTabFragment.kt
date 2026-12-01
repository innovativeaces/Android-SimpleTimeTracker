package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.app.DatePickerDialog
import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import java.time.LocalDate

/**
 * The Report tab. "Today so far" is the default and can be shared at any time. Earlier days (within the saved range)
 * and the weekly report are one tap away.
 */
class ReportTabFragment : ScreenFragment<Long>() {

    override val screenTitle: String get() = getString(R.string.pi_nav_report)
    override val usesRange: Boolean = false

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): Long = nowMs

    override fun render(data: Long, container: LinearLayout) {
        val host = activity as? PhoneInsightsActivity ?: return
        val today = ui.card(container, "Today so far", IndiaTime.todaySoFarTitle(data).removePrefix("Today so far — "))
        today.addView(ui.muted("Fresh numbers are collected when you open the preview. Share it whenever you like."))
        today.addView(ui.spacer(Ui.SPACE_3))
        today.addView(ui.primaryButton("Preview and share today so far") { host.open(PreviewFragment.today()) })

        val earlier = ui.card(container, "An earlier day", "Each Sutra day runs from 4:00 AM to 4:00 AM")
        earlier.addView(ui.textButton("Yesterday") { host.open(PreviewFragment.day(data - DAY_MS)) })
        earlier.addView(ui.textButton("Pick a date") { pickDay(data, host) })

        val weekly = ui.card(container, "Weekly report", "Seven days, with charts. Saved as a picture or PDF.")
        weekly.addView(ui.textButton("Open weekly report") { host.open(ReportFragment()) })
    }

    private fun pickDay(nowMs: Long, host: PhoneInsightsActivity) {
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
    }
}
