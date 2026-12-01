package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.graphics.Color
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.LifecycleCoroutineScope
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppUsage
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_views.barChart.BarChartView
import com.example.util.simpletimetracker.feature_views.pieChart.PieChartView
import com.example.util.simpletimetracker.feature_views.pieChart.PiePortion

/** Reuses Simple Time Tracker's own BarChartView / PieChartView so charts look native. */
object Widgets {

    data class Bar(val id: Long, val valueHours: Float, val legend: String, val highlight: Boolean = false)

    fun barChart(
        ui: Ui,
        parent: ViewGroup,
        bars: List<Bar>,
        suffix: String = "h",
        onSelect: ((Int) -> Unit)? = null,
    ): BarChartView {
        val chart = LayoutInflater.from(ui.context).inflate(R.layout.pi_bar_chart, parent, false) as BarChartView
        chart.setLegendTextSuffix(suffix)
        chart.shouldAddLegendToSelectedBar(true)
        chart.setSingleColor(null)
        val muted = ui.accent
        chart.setBars(
            data = bars.map {
                BarChartView.ViewData(
                    id = it.id,
                    value = listOf(it.valueHours to (if (it.highlight) muted else withAlpha(muted, FADED_ALPHA))),
                    legend = it.legend,
                )
            },
            selectedBarPosition = bars.indexOfFirst { it.highlight }.takeIf { it >= 0 },
            animate = true,
        )
        onSelect?.let { cb -> chart.setOnBarClickListener { id -> id?.let { cb(it.toInt()) } } }
        chart.contentDescription = "Bar chart with ${bars.size} bars"
        parent.addView(chart)
        return chart
    }

    /** Donut plus a legend with colour dots, percent and time. */
    fun categoryDonut(ui: Ui, parent: LinearLayout, totals: Map<AppCategory, Long>) {
        val sum = totals.values.sum().coerceAtLeast(1L)
        val sorted = totals.entries.sortedByDescending { it.value }
        val pie = LayoutInflater.from(ui.context).inflate(R.layout.pi_pie_chart, parent, false) as PieChartView
        pie.setSegments(
            data = sorted.mapIndexed { i, e -> PiePortion(i.toLong(), e.value, ui.categoryColor(e.key)) },
            selectedPiePosition = null,
            piesAreClickable = false,
            animateOpen = true,
        )
        pie.layoutParams = LinearLayout.LayoutParams(ui.dp(DONUT_DP), ui.dp(DONUT_DP)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        pie.contentDescription = "Time per category"
        parent.addView(pie)
        parent.addView(ui.spacer(Ui.SPACE_3))
        sorted.forEach { (category, ms) ->
            val percent = (ms * PERCENT / sum).toInt()
            parent.addView(legendRow(ui, ui.categoryColor(category), category.label, "$percent%", Formatters.duration(ms)))
        }
    }

    private fun legendRow(ui: Ui, color: Int, name: String, percent: String, time: String): View {
        val row = LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ui.dp(Ui.SPACE_1 + 2), 0, ui.dp(Ui.SPACE_1 + 2))
        }
        row.addView(
            View(ui.context).apply {
                layoutParams = LinearLayout.LayoutParams(ui.dp(10), ui.dp(10)).apply { marginEnd = ui.dp(Ui.SPACE_3) }
                background = ui.rounded(color, 5)
            },
        )
        row.addView(ui.text(name, Ui.BODY).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        row.addView(ui.muted(percent, Ui.BODY).apply { setPadding(0, 0, ui.dp(Ui.SPACE_3), 0) })
        row.addView(ui.text(time, Ui.BODY, bold = true))
        return row
    }

    /** One app: icon, name, category dot, opens, time on the right and a share bar. */
    fun appRow(
        ui: Ui,
        info: AppInfoProvider,
        scope: LifecycleCoroutineScope,
        app: AppUsage,
        maxMs: Long,
        onClick: (View) -> Unit,
    ): View {
        val category = info.category(app.packageName)
        val root = LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_2 + 2), ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_2 + 2))
            minimumHeight = ui.dp(MIN_ROW_DP)
        }
        ui.makeTappable(root) { onClick(root) }
        val top = LinearLayout(ui.context).apply { gravity = Gravity.CENTER_VERTICAL }
        val icon = ImageView(ui.context).apply { layoutParams = LinearLayout.LayoutParams(ui.dp(ICON_DP), ui.dp(ICON_DP)) }
        info.bindIcon(icon, app.packageName, scope)
        val names = LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = ui.dp(Ui.SPACE_3)
                marginEnd = ui.dp(Ui.SPACE_2)
            }
        }
        names.addView(
            ui.text(info.label(app.packageName), Ui.BODY, bold = true).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            },
        )
        names.addView(categoryLine(ui, category, "${app.opens} opens"))
        top.addView(icon)
        top.addView(names)
        top.addView(ui.text(Formatters.duration(app.totalMs), Ui.BODY, bold = true))
        root.addView(top)
        root.addView(ui.spacer(Ui.SPACE_2))
        root.addView(ui.progressBar(app.totalMs.toFloat() / maxMs.coerceAtLeast(1L), ui.categoryColor(category)))
        root.contentDescription = "${info.label(app.packageName)}, ${Formatters.duration(app.totalMs)}, ${app.opens} opens"
        return root
    }

    private fun categoryLine(ui: Ui, category: AppCategory, extra: String): View {
        val row = LinearLayout(ui.context).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(
            View(ui.context).apply {
                layoutParams = LinearLayout.LayoutParams(ui.dp(8), ui.dp(8)).apply {
                    marginEnd = ui.dp(6)
                    topMargin = ui.dp(1)
                }
                background = ui.rounded(ui.categoryColor(category), 4)
            },
        )
        row.addView(ui.muted("${category.label}  ·  $extra"))
        return row
    }

    /** Icon, name and two lines of text, with a value on the right. */
    fun simpleAppRow(
        ui: Ui,
        info: AppInfoProvider,
        scope: LifecycleCoroutineScope,
        packageName: String,
        secondary: String,
        right: String,
        onClick: (() -> Unit)? = null,
    ): View {
        val row = LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ui.dp(MIN_ROW_DP)
            setPadding(ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_2), ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_2))
        }
        if (onClick != null) ui.makeTappable(row, onClick)
        val icon = ImageView(ui.context).apply { layoutParams = LinearLayout.LayoutParams(ui.dp(ICON_DP), ui.dp(ICON_DP)) }
        info.bindIcon(icon, packageName, scope)
        val names = LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = ui.dp(Ui.SPACE_3)
                marginEnd = ui.dp(Ui.SPACE_2)
            }
        }
        names.addView(
            ui.text(info.label(packageName), Ui.BODY, bold = true).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            },
        )
        names.addView(ui.muted(secondary))
        row.addView(icon)
        row.addView(names)
        row.addView(ui.text(right, Ui.BODY, bold = true))
        return row
    }

    /** Tonal tile (Material 3 Expressive): rounded container, big number, small label. */
    fun statTile(ui: Ui, label: String, value: String, tone: Int = 0): View {
        val fill = if (tone % 2 == 0) ui.primaryContainer else ui.secondaryContainer
        val ink = if (tone % 2 == 0) ui.onPrimaryContainer else ui.textPrimary
        val box = LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_3))
            background = ui.rounded(fill, TILE_RADIUS_DP)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = ui.dp(Ui.SPACE_1)
                marginEnd = ui.dp(Ui.SPACE_1)
            }
        }
        box.addView(ui.text(label, Ui.CAPTION, color = ink))
        box.addView(ui.spacer(Ui.SPACE_1))
        box.addView(ui.text(value, Ui.TITLE, bold = true, color = ink))
        return box
    }

    fun tileRow(ui: Ui, vararg tiles: View): View {
        val row = LinearLayout(ui.context).apply { weightSum = tiles.size.toFloat() }
        tiles.forEachIndexed { i, tile -> row.addView(tile.also { if (i % 2 == 1) (it.background as? android.graphics.drawable.GradientDrawable)?.setColor(ui.secondaryContainer) }) }
        return row
    }

    fun labelValueRow(ui: Ui, label: String, value: String): View {
        val row = LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ui.dp(Ui.SPACE_2), 0, ui.dp(Ui.SPACE_2))
        }
        row.addView(ui.text(label, Ui.BODY).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        row.addView(ui.text(value, Ui.BODY, bold = true))
        return row
    }

    fun trendChip(ui: Ui, percent: Int?, goodWhenDown: Boolean = true, darkBackground: Boolean = false): TextView? {
        percent ?: return null
        val down = percent < 0
        val positive = if (goodWhenDown) down else !down
        val arrow = if (down) "↓" else "↑"
        val color = if (darkBackground) Color.WHITE else if (positive) ui.good else ui.bad
        val surface = if (darkBackground) androidx.core.content.ContextCompat.getColor(ui.context, R.color.pi_blue_indigo) else ui.cardColor
        return ui.chip("$arrow ${kotlin.math.abs(percent)}%", color, surface)
    }

    private fun withAlpha(color: Int, alpha: Int) = androidx.core.graphics.ColorUtils.setAlphaComponent(color, alpha)

    private const val TILE_RADIUS_DP = 20
    private const val FADED_ALPHA = 120
    private const val DONUT_DP = 180
    private const val PERCENT = 100
    private const val ICON_DP = 40
    private const val MIN_ROW_DP = 64
}
