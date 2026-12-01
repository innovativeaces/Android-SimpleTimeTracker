package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppUsage
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters

data class AppsData(val apps: List<AppUsage>, val info: AppInfoProvider, val totalMs: Long)

/** Every app used in the range: search, sort by time / opens / name, tap for history. */
class AppsFragment : ScreenFragment<AppsData>() {

    override val screenTitle: String = "All apps"

    private enum class Sort(val label: String) { TIME("Time"), OPENS("Opens"), NAME("Name") }

    private var sort = Sort.TIME
    private var query = ""
    private var shown = PAGE

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): AppsData {
        val snap = repo.snapshot(fromMs, toMs, nowMs, zone)
        val info = AppInfoProvider.create(requireContext().applicationContext, repo)
        return AppsData(snap.apps, info, snap.apps.sumOf { it.totalMs })
    }

    override fun render(data: AppsData, container: LinearLayout) {
        if (data.apps.isEmpty()) {
            ui.emptyState(container, R.drawable.ic_apps_24px, getString(R.string.pi_t_no_apps_used_in_this_period))
            return
        }
        val head = ui.card(container)
        head.addView(ui.muted("${data.apps.size} apps · ${Formatters.duration(data.totalMs)} in total"))
        head.addView(ui.spacer(Ui.SPACE_2))
        val list = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        head.addView(
            searchField { text ->
                query = text
                shown = PAGE
                fill(list, data)
            },
        )
        head.addView(ui.spacer(Ui.SPACE_2))
        head.addView(
            sortChips { s ->
                sort = s
                shown = PAGE
                fill(list, data)
            },
        )
        val listCard = ui.card(container)
        listCard.setPadding(0, listCard.paddingTop, 0, listCard.paddingBottom)
        listCard.addView(list)
        fill(list, data)
    }

    private fun searchField(onChange: (String) -> Unit): View {
        return EditText(requireContext()).apply {
            hint = getString(R.string.pi_t_search_apps)
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
            setTextColor(ui.textPrimary)
            setHintTextColor(ui.textMuted)
            textSize = Ui.BODY
            minimumHeight = ui.dp(48)
            setPadding(ui.dp(Ui.SPACE_3), 0, ui.dp(Ui.SPACE_3), 0)
            background = ui.rounded(ColorUtils.setAlphaComponent(ui.textPrimary, FIELD_ALPHA), FIELD_RADIUS)
            contentDescription = getString(R.string.pi_t_search_apps)
            doAfterTextChanged { onChange(it?.toString().orEmpty().trim()) }
        }
    }

    private fun sortChips(onPick: (Sort) -> Unit): View {
        val row = LinearLayout(requireContext()).apply { gravity = Gravity.CENTER_VERTICAL }
        val chips = Sort.values().map { s ->
            ui.text(s.label, Ui.BODY, bold = true).apply {
                setPadding(ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_2), ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_2))
                minimumHeight = ui.dp(40)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(Ui.SPACE_2) }
            }
        }
        fun paint() = chips.forEachIndexed { i, tv ->
            val active = Sort.values()[i] == sort
            tv.setTextColor(if (active) ui.onAccent else ui.textPrimary)
            tv.background = ui.rounded(if (active) ui.accent else ColorUtils.setAlphaComponent(ui.textPrimary, FIELD_ALPHA), FIELD_RADIUS)
        }
        chips.forEachIndexed { i, tv ->
            tv.setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                onPick(Sort.values()[i])
                paint()
            }
            row.addView(tv)
        }
        paint()
        return row
    }

    private fun fill(list: LinearLayout, data: AppsData) {
        list.removeAllViews()
        val filtered = data.apps
            .filter { query.isEmpty() || data.info.label(it.packageName).contains(query, ignoreCase = true) }
        val sorted = when (sort) {
            Sort.TIME -> filtered.sortedByDescending { it.totalMs }
            Sort.OPENS -> filtered.sortedByDescending { it.opens }
            Sort.NAME -> filtered.sortedBy { data.info.label(it.packageName).lowercase() }
        }
        if (sorted.isEmpty()) {
            ui.emptyState(list, R.drawable.ic_search_24px, getString(R.string.pi_apps_no_match, query))
            return
        }
        val max = data.apps.firstOrNull()?.totalMs ?: 1L
        sorted.take(shown).forEachIndexed { index, app ->
            if (index > 0) list.addView(ui.divider())
            list.addView(
                Widgets.appRow(ui, data.info, viewLifecycleOwner.lifecycleScope, app, max) {
                    (activity as PhoneInsightsActivity).open(AppDetailFragment.of(app.packageName), it)
                },
            )
        }
        if (sorted.size > shown) {
            list.addView(
                ui.textButton("Show more (${sorted.size - shown} left)") {
                    shown += PAGE
                    fill(list, data)
                },
            )
        }
    }

    private companion object {
        const val PAGE = 40
        const val FIELD_ALPHA = 20
        const val FIELD_RADIUS = 14
    }
}
