package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.NotificationEntity
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppUsage
import com.example.util.simpletimetracker.feature_phone_insights.domain.DataUsageAggregator
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import java.time.Instant

data class CategoriesData(val apps: List<AppUsage>, val info: AppInfoProvider)

/** Time per category (Social, Work, ...) with the biggest apps of each. */
class CategoriesFragment : ScreenFragment<CategoriesData>() {

    override val screenTitle: String = "Categories"

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): CategoriesData {
        val snap = repo.snapshot(fromMs, toMs, nowMs, zone)
        return CategoriesData(snap.apps, AppInfoProvider.create(requireContext().applicationContext, repo))
    }

    override fun render(data: CategoriesData, container: LinearLayout) {
        if (data.apps.isEmpty()) {
            ui.emptyState(ui.card(container), R.drawable.ic_pie_chart_24px, getString(R.string.pi_t_no_app_usage_in_this_period_2))
            return
        }
        val grouped = data.apps.groupBy { data.info.category(it.packageName) }
        Widgets.categoryDonut(ui, ui.card(container, getString(R.string.pi_t_time_per_category)), grouped.mapValues { (_, l) -> l.sumOf { it.totalMs } })
        grouped.entries.sortedByDescending { e -> e.value.sumOf { it.totalMs } }.forEach { (category, apps) ->
            categoryCard(container, data, category, apps)
        }
    }

    private fun categoryCard(container: LinearLayout, data: CategoriesData, category: AppCategory, apps: List<AppUsage>) {
        val body = ui.card(container, category.label, Formatters.duration(apps.sumOf { it.totalMs }))
        body.setPadding(0, body.paddingTop, 0, body.paddingBottom)
        apps.take(TOP).forEach { app ->
            body.addView(
                Widgets.simpleAppRow(
                    ui, data.info, viewLifecycleOwner.lifecycleScope, app.packageName,
                    "${app.opens} opens", Formatters.duration(app.totalMs),
                ) { (activity as PhoneInsightsActivity).open(AppDetailFragment.of(app.packageName)) },
            )
        }
        if (apps.size > TOP) body.addView(ui.muted("+ ${apps.size - TOP} more in All apps").apply { setPadding(ui.dp(Ui.SPACE_3), 0, 0, ui.dp(Ui.SPACE_2)) })
    }

    private companion object {
        const val TOP = 3
    }
}

data class DataUsageData(val rows: List<Triple<String, Long, Long>>, val info: AppInfoProvider)

/** Mobile and Wi-Fi data per app, summed over the range. */
class DataUsageFragment : ScreenFragment<DataUsageData>() {

    override val screenTitle: String = "Data usage"

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): DataUsageData {
        val perApp = DataUsageAggregator.perApp(repo.dataUsageRows(fromMs, toMs))
            .map { Triple(it.packageName, it.mobileBytes, it.wifiBytes) }
        return DataUsageData(perApp, AppInfoProvider.create(requireContext().applicationContext, repo))
    }

    override fun render(data: DataUsageData, container: LinearLayout) {
        if (data.rows.isEmpty()) {
            ui.emptyState(ui.card(container), R.drawable.ic_data_usage_24px, getString(R.string.pi_t_no_data_numbers_yet_allow_usage))
            return
        }
        val totals = ui.card(container)
        totals.addView(
            Widgets.tileRow(
                ui,
                Widgets.statTile(ui, getString(R.string.pi_t_mobile), Formatters.bytes(data.rows.sumOf { it.second })),
                Widgets.statTile(ui, getString(R.string.pi_t_wi_fi), Formatters.bytes(data.rows.sumOf { it.third })),
            ),
        )
        val body = ui.card(container, getString(R.string.pi_t_per_app))
        body.setPadding(0, body.paddingTop, 0, body.paddingBottom)
        data.rows.take(MAX_ROWS).forEachIndexed { i, (pkg, mobile, wifi) ->
            if (i > 0) body.addView(ui.divider())
            body.addView(
                Widgets.simpleAppRow(
                    ui, data.info, viewLifecycleOwner.lifecycleScope, pkg,
                    "Mobile ${Formatters.bytes(mobile)}  ·  Wi-Fi ${Formatters.bytes(wifi)}", Formatters.bytes(mobile + wifi),
                ) { (activity as PhoneInsightsActivity).open(AppDetailFragment.of(pkg)) },
            )
        }
    }

    private companion object {
        const val MAX_ROWS = 60
    }
}

data class NotificationsData(val items: List<NotificationEntity>, val info: AppInfoProvider, val listenerOn: Boolean)

/** Notification counts per app and per hour. Only app and time are stored, never the text. */
class NotificationsFragment : ScreenFragment<NotificationsData>() {

    override val screenTitle: String = "Notifications"

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): NotificationsData {
        val ctx = requireContext().applicationContext
        return NotificationsData(
            repo.notifications(fromMs, toMs),
            AppInfoProvider.create(ctx, repo),
            PermissionChecker(ctx).isGranted(PermissionItem.NOTIFICATION_ACCESS),
        )
    }

    override fun render(data: NotificationsData, container: LinearLayout) {
        if (!data.listenerOn) {
            val body = ui.card(container, getString(R.string.pi_t_turn_on_notification_counts), getString(R.string.pi_t_optional_only_the_app_name_and))
            body.addView(
                ui.primaryButton(getString(R.string.pi_t_turn_on)) {
                    InsightsPrefs.get(requireContext()).gate.setEnabled(FeatureFlag.NOTIFICATION_COUNTS, true)
                    (activity as PhoneInsightsActivity).openStep(
                        PermissionStepFragment.of(PermissionItem.NOTIFICATION_ACCESS, FeatureFlag.NOTIFICATION_COUNTS),
                    )
                },
            )
        }
        if (data.items.isEmpty()) {
            if (data.listenerOn) ui.emptyState(ui.card(container), R.drawable.ic_notifications_24px, getString(R.string.pi_t_no_notifications_counted_in_this_period))
            return
        }
        val hourly = LongArray(HOURS)
        data.items.forEach { hourly[Instant.ofEpochMilli(it.timeMs).atZone(zone).hour]++ }
        val chart = ui.card(container, getString(R.string.pi_t_by_hour_of_day), "${data.items.size} notifications")
        Widgets.barChart(ui, chart, hourly.mapIndexed { h, c -> Widgets.Bar(h.toLong(), c.toFloat(), h.toString()) }, suffix = "")
        val body = ui.card(container, getString(R.string.pi_t_by_app))
        body.setPadding(0, body.paddingTop, 0, body.paddingBottom)
        data.items.groupingBy { it.packageName }.eachCount().entries.sortedByDescending { it.value }.take(MAX_ROWS)
            .forEachIndexed { i, (pkg, count) ->
                if (i > 0) body.addView(ui.divider())
                body.addView(Widgets.simpleAppRow(ui, data.info, viewLifecycleOwner.lifecycleScope, pkg, "notifications", count.toString()))
            }
    }

    private companion object {
        const val HOURS = 24
        const val MAX_ROWS = 40
    }
}
