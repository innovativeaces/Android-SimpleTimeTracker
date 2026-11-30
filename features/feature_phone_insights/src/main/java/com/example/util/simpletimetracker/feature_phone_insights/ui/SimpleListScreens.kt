package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.DataUsageEntity
import com.example.util.simpletimetracker.feature_phone_insights.data.NotificationEntity
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppUsage
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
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
            ui.emptyState(ui.card(container), R.drawable.ic_pie_chart_24px, "No app usage in this period yet.")
            return
        }
        val grouped = data.apps.groupBy { data.info.category(it.packageName) }
        Widgets.categoryDonut(ui, ui.card(container, "Time per category"), grouped.mapValues { (_, l) -> l.sumOf { it.totalMs } })
        grouped.entries.sortedByDescending { e -> e.value.sumOf { it.totalMs } }.forEach { (category, apps) ->
            categoryCard(container, data, category, apps)
        }
    }

    private fun categoryCard(container: LinearLayout, data: CategoriesData, category: AppCategory, apps: List<AppUsage>) {
        val body = ui.card(container, category.label, Formatters.duration(apps.sumOf { it.totalMs }))
        body.setPadding(0, body.paddingTop, 0, body.paddingBottom)
        apps.take(TOP).forEach { app ->
            body.addView(Widgets.simpleAppRow(
                ui, data.info, viewLifecycleOwner.lifecycleScope, app.packageName,
                "${app.opens} opens", Formatters.duration(app.totalMs),
            ) { (activity as PhoneInsightsActivity).open(AppDetailFragment.of(app.packageName)) })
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
        val rows: List<DataUsageEntity> = repo.dataUsage(fromMs, toMs)
        val perApp = rows.groupBy { it.packageName }
            .map { (pkg, list) -> Triple(pkg, list.sumOf { it.mobileBytes }, list.sumOf { it.wifiBytes }) }
            .filter { it.second + it.third > 0 }
            .sortedByDescending { it.second + it.third }
        return DataUsageData(perApp, AppInfoProvider.create(requireContext().applicationContext, repo))
    }

    override fun render(data: DataUsageData, container: LinearLayout) {
        if (data.rows.isEmpty()) {
            ui.emptyState(ui.card(container), R.drawable.ic_data_usage_24px, "No data numbers yet. Allow usage access and check back soon.")
            return
        }
        val totals = ui.card(container)
        totals.addView(Widgets.tileRow(
            ui,
            Widgets.statTile(ui, "Mobile", Formatters.bytes(data.rows.sumOf { it.second })),
            Widgets.statTile(ui, "Wi-Fi", Formatters.bytes(data.rows.sumOf { it.third })),
        ))
        val body = ui.card(container, "Per app")
        body.setPadding(0, body.paddingTop, 0, body.paddingBottom)
        data.rows.take(MAX_ROWS).forEachIndexed { i, (pkg, mobile, wifi) ->
            if (i > 0) body.addView(ui.divider())
            body.addView(Widgets.simpleAppRow(
                ui, data.info, viewLifecycleOwner.lifecycleScope, pkg,
                "Mobile ${Formatters.bytes(mobile)}  ·  Wi-Fi ${Formatters.bytes(wifi)}", Formatters.bytes(mobile + wifi),
            ) { (activity as PhoneInsightsActivity).open(AppDetailFragment.of(pkg)) })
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
            val body = ui.card(container, "Turn on notification counts", "Optional. Only the app name and time are saved, never the message.")
            body.addView(ui.primaryButton("Open settings") {
                (activity as PhoneInsightsActivity).open(WizardFragment.focusOn(PermissionItem.NOTIFICATION_ACCESS))
            })
        }
        if (data.items.isEmpty()) {
            if (data.listenerOn) ui.emptyState(ui.card(container), R.drawable.ic_notifications_24px, "No notifications counted in this period yet.")
            return
        }
        val hourly = LongArray(HOURS)
        data.items.forEach { hourly[Instant.ofEpochMilli(it.timeMs).atZone(zone).hour]++ }
        val chart = ui.card(container, "By hour of day", "${data.items.size} notifications")
        Widgets.barChart(ui, chart, hourly.mapIndexed { h, c -> Widgets.Bar(h.toLong(), c.toFloat(), h.toString()) }, suffix = "")
        val body = ui.card(container, "By app")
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
