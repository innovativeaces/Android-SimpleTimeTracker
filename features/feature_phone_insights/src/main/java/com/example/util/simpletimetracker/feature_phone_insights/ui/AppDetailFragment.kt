package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppUsage
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.UsageAggregator
import kotlinx.coroutines.launch

data class AppDetailData(
    val packageName: String,
    val usage: AppUsage?,
    val info: AppInfoProvider,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val notifications: Int,
)

/** One app: per-day history, hourly chart, data and notification counts, editable category. */
class AppDetailFragment : ScreenFragment<AppDetailData>() {

    private val packageName: String get() = requireArguments().getString(ARG_PACKAGE).orEmpty()

    override val screenTitle: String = "App details"

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): AppDetailData {
        val sessions = repo.sessions(fromMs, toMs).filter { it.packageName == packageName }
        val usage = UsageAggregator.perApp(sessions, fromMs, toMs, zone).firstOrNull()
        val data = repo.dataUsage(fromMs, toMs).filter { it.packageName == packageName }
        val notes = repo.notifications(fromMs, toMs).count { it.packageName == packageName }
        return AppDetailData(
            packageName, usage, AppInfoProvider.create(requireContext().applicationContext, repo),
            data.sumOf { it.mobileBytes }, data.sumOf { it.wifiBytes }, notes,
        )
    }

    override fun render(data: AppDetailData, container: LinearLayout) {
        header(container, data)
        val usage = data.usage
        if (usage == null) {
            ui.emptyState(ui.card(container), R.drawable.ic_hourglass_empty_24px, getString(R.string.pi_t_this_app_was_not_used_in))
            return
        }
        val stats = ui.card(container)
        stats.addView(
            Widgets.tileRow(
                ui,
                Widgets.statTile(ui, getString(R.string.pi_t_time), Formatters.duration(usage.totalMs)),
                Widgets.statTile(ui, getString(R.string.pi_t_opens), usage.opens.toString()),
                Widgets.statTile(ui, getString(R.string.pi_t_last_used), Formatters.time(usage.lastUsedMs)),
            ),
        )
        hourly(container, usage)
        history(container, usage)
        extras(container, data)
    }

    private fun header(container: LinearLayout, data: AppDetailData) {
        val body = ui.card(container)
        val row = LinearLayout(requireContext()).apply { gravity = Gravity.CENTER_VERTICAL }
        val icon = ImageView(requireContext()).apply { layoutParams = LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)) }
        data.info.bindIcon(icon, data.packageName, viewLifecycleOwner.lifecycleScope)
        row.addView(icon)
        val names = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(Ui.SPACE_3) }
        }
        names.addView(ui.text(data.info.label(data.packageName), Ui.TITLE, bold = true))
        val category = data.info.category(data.packageName)
        names.addView(ui.spacer(Ui.SPACE_1))
        names.addView(
            ui.chip("${category.label}  ·  change", ui.categoryColor(category)).apply {
                minimumHeight = ui.dp(32)
                setOnClickListener {
                    Motion.haptic(it)
                    pickCategory(data.packageName, data.info.hasOverride(data.packageName))
                }
            },
        )
        row.addView(names)
        body.addView(row)
    }

    private fun pickCategory(pkg: String, hasOverride: Boolean) {
        val categories = AppCategory.values()
        val labels = categories.map { it.label } + if (hasOverride) listOf(getString(R.string.pi_t_back_to_automatic)) else emptyList()
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.pi_t_category))
            .setItems(labels.toTypedArray()) { _, which ->
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.setCategory(pkg, categories.getOrNull(which))
                    refresh()
                }
            }
            .show()
    }

    private fun hourly(container: LinearLayout, usage: AppUsage) {
        val body = ui.card(container, getString(R.string.pi_t_hour_by_hour), getString(R.string.pi_t_minutes_per_hour_of_the_day))
        Widgets.barChart(
            ui, body,
            usage.hourlyMs.mapIndexed { h, ms -> Widgets.Bar(h.toLong(), ms / MIN_MS, h.toString()) },
            suffix = "m",
        )
    }

    private fun history(container: LinearLayout, usage: AppUsage) {
        val body = ui.card(container, getString(R.string.pi_t_day_by_day))
        val max = usage.perDayMs.values.maxOrNull() ?: 1L
        usage.perDayMs.entries.sortedByDescending { it.key }.forEachIndexed { i, (day, ms) ->
            if (i > 0) body.addView(ui.spacer(Ui.SPACE_2))
            val ms0 = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.startOfDay(day)
            body.addView(Widgets.labelValueRow(ui, Formatters.date(ms0), Formatters.duration(ms)))
            body.addView(ui.progressBar(ms.toFloat() / max, ui.accent))
        }
    }

    private fun extras(container: LinearLayout, data: AppDetailData) {
        val body = ui.card(container, getString(R.string.pi_t_data_and_notifications))
        body.addView(Widgets.labelValueRow(ui, getString(R.string.pi_t_mobile_data), Formatters.bytes(data.mobileBytes)))
        body.addView(ui.divider())
        body.addView(Widgets.labelValueRow(ui, getString(R.string.pi_t_wi_fi_data), Formatters.bytes(data.wifiBytes)))
        body.addView(ui.divider())
        body.addView(Widgets.labelValueRow(ui, getString(R.string.pi_t_notifications_received), data.notifications.toString()))
    }

    companion object {
        private const val ARG_PACKAGE = "package"
        private const val MIN_MS = 60_000f

        fun of(packageName: String) = AppDetailFragment().apply {
            arguments = Bundle().apply { putString(ARG_PACKAGE, packageName) }
        }
    }
}
