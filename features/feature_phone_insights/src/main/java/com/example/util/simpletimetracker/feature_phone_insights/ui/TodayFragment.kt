package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.view.Gravity
import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.domain.EntryKind
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import com.example.util.simpletimetracker.feature_phone_insights.report.DayReport
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportLoader
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportSettings
import com.example.util.simpletimetracker.feature_phone_insights.report.Redactor

data class TodayData(val report: DayReport, val missingSetup: Int, val revoked: List<FeatureFlag> = emptyList(), val history: com.example.util.simpletimetracker.feature_phone_insights.domain.UsageHistory? = null)

/** The Today tab: the day so far as a timeline (apps, timers, places, gaps), updated whenever it is opened. */
class TodayFragment : ScreenFragment<TodayData>() {

    override val screenTitle: String get() = getString(R.string.pi_nav_today)
    override val usesRange: Boolean = false

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): TodayData {
        val ctx = requireContext().applicationContext
        val report = ReportLoader.load(ctx, ReportLoader.windowFor(nowMs, nowMs), nowMs)
        val missing = FeatureFlags.onboardingMissing(PermissionChecker(ctx)::isGranted).size
        val checker = PermissionChecker(ctx)
        val gate = com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs.get(ctx).gate
        // Only features that are on and lost a permission they need: granted items are never mentioned.
        val revoked = FeatureFlag.values().filter {
            gate.isEnabled(it) && it.required.isNotEmpty() && !FeatureFlags.isUsable(it, checker::isGranted)
        }
        val history = runCatching { ReportLoader.history(ctx, nowMs) }.getOrNull()
        return TodayData(report, missing, revoked, history)
    }

    override fun render(data: TodayData, container: LinearLayout) {
        val host = activity as? PhoneInsightsActivity ?: return
        if (data.missingSetup > 0) setupCard(container, data.missingSetup, host)
        if (data.missingSetup == 0 && data.revoked.isNotEmpty()) fixCard(container, data.revoked, host)
        val report = Redactor.apply(data.report, ReportSettings())

        val hero = ui.card(container)
        hero.addView(ui.text(report.title, Ui.HEADLINE, bold = true))
        report.updatedText?.let { hero.addView(ui.muted(it)) }
        hero.addView(ui.spacer(Ui.SPACE_3))
        hero.addView(TimelineViews.statsRow(ui, report))
        hero.addView(ui.spacer(Ui.SPACE_3))
        hero.addView(ui.primaryButton("Preview and share report") { host.open(PreviewFragment.today()) })

        data.history?.let { history ->
            val week = ui.card(container, "Last 7 days", "Average " + Formatters.duration(history.averageMs) + " of phone use a day")
            week.addView(HistoryViews.weekStrip(ui, history))
        }

        val timeline = ui.card(container, "Timeline", "Timers, phone use, places and gaps, in order")
        if (!report.hasContent) {
            ui.emptyState(timeline, R.drawable.ic_smartphone_24px, "Nothing recorded yet today. Use your phone and it will appear here.")
        } else {
            report.timeline.forEachIndexed { index, entry ->
                if (index > 0) timeline.addView(ui.divider())
                timeline.addView(TimelineViews.entryRow(ui, entry, report.showTimes))
            }
            if (report.unaccountedMs > 0L && report.timeline.none { it.kind == EntryKind.NO_DATA }) {
                timeline.addView(ui.muted("Not recorded: " + Formatters.duration(report.unaccountedMs)))
            }
        }
        if (report.alsoOpened.isNotEmpty()) {
            val also = ui.card(container, "Also opened", "Used for under a minute")
            also.addView(ui.text(report.alsoOpened.joinToString(", ") { it.name }, Ui.BODY))
        }
        val more = ui.card(container)
        more.addView(ui.textButton("Phone details and charts") { host.open(HomeFragment()) })
    }

    /** One small, non-blocking notice: a permission was taken away, one tap goes to exactly that page. */
    private fun fixCard(container: LinearLayout, flags: List<FeatureFlag>, host: PhoneInsightsActivity) {
        val checker = PermissionChecker(requireContext())
        val first = flags.first()
        val item = first.required.firstOrNull { !checker.isGranted(it) } ?: return
        val body = ui.card(container, "Needs a permission", flags.joinToString(", ") { it.title } + " stopped because a permission was turned off.")
        body.addView(ui.textButton("Fix") { host.openStep(PermissionStepFragment.of(item, first)) })
    }

    private fun setupCard(container: LinearLayout, missing: Int, host: PhoneInsightsActivity) {
        val body = ui.card(container)
        val row = LinearLayout(requireContext()).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(ui.badge(R.drawable.ic_security_24px, ui.accent, 44))
        val texts = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(Ui.SPACE_3) }
        }
        texts.addView(ui.text(getString(R.string.pi_t_finish_setup), Ui.HEADLINE, bold = true))
        texts.addView(ui.muted("$missing quick step${if (missing > 1) "s" else ""} left. Sutra cannot see app use until then."))
        row.addView(texts)
        body.addView(row)
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(ui.primaryButton(getString(R.string.pi_t_continue_setup)) {
            host.openStep(PermissionStepFragment.of(PermissionItem.USAGE_ACCESS))
        })
    }
}
