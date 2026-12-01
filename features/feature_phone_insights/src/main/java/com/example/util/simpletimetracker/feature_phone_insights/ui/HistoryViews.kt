package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.graphics.ColorUtils
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import com.example.util.simpletimetracker.feature_phone_insights.domain.UsageHistory
import java.time.format.TextStyle
import java.util.Locale

/** Our own history charts: a rounded week bar strip and an hour-by-day heatmap. */
object HistoryViews {

    fun weekStrip(ui: Ui, history: UsageHistory): View = WeekStripView(ui, history)

    fun heatmap(ui: Ui, history: UsageHistory): View = HeatmapView(ui, history)

    private fun dayLetter(startMs: Long): String =
        IndiaTime.toLocalDate(startMs).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).take(1)

    private fun dayName(startMs: Long): String =
        IndiaTime.toLocalDate(startMs).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

    private fun labelPaint(ui: Ui, sizeSp: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sizeSp, ui.context.resources.displayMetrics)
        this.color = color
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun grow(view: View, onValue: (Float) -> Unit) {
        if (Motion.reduced(view.context)) {
            onValue(1f)
            return
        }
        onValue(0f)
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = GROW_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                onValue(it.animatedValue as Float)
                view.invalidate()
            }
            start()
        }
    }

    private class WeekStripView(private val ui: Ui, private val history: UsageHistory) : View(ui.context as Context) {
        private var progress = 1f
        private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        private val letters = labelPaint(ui, CAPTION_SP, ui.textMuted).apply { textAlign = Paint.Align.CENTER }
        private val value = labelPaint(ui, VALUE_SP, ui.textPrimary).apply { textAlign = Paint.Align.CENTER }
        private val rect = RectF()

        init {
            contentDescription = "Last ${history.days} days of phone use. Average " + Formatters.duration(history.averageMs) + " a day."
            grow(this) { progress = it }
        }

        override fun onMeasure(w: Int, h: Int) {
            setMeasuredDimension(MeasureSpec.getSize(w), ui.dp(HEIGHT_DP))
        }

        override fun onDraw(canvas: Canvas) {
            val n = history.days.coerceAtLeast(1)
            val slot = width.toFloat() / n
            val barW = slot * BAR_FRACTION
            val top = ui.dp(VALUE_PAD_DP).toFloat()
            val bottom = height - ui.dp(LABEL_PAD_DP).toFloat()
            val maxMs = history.maxDayMs.coerceAtLeast(1L)
            for (i in 0 until history.days) {
                val cx = slot * i + slot / 2
                val isToday = i == history.days - 1
                val h = ((bottom - top) * history.dayTotals[i] / maxMs * progress).coerceAtLeast(ui.dp(MIN_BAR_DP).toFloat())
                bar.color = if (isToday) ui.accent else ColorUtils.setAlphaComponent(ui.accent, FADED_ALPHA)
                rect.set(cx - barW / 2, bottom - h, cx + barW / 2, bottom)
                val r = ui.dp(BAR_RADIUS_DP).toFloat()
                canvas.drawRoundRect(rect, r, r, bar)
                if (history.dayTotals[i] > 0) canvas.drawText(shortDuration(history.dayTotals[i]), cx, bottom - h - ui.dp(4), value)
                val lp = if (isToday) value else letters
                canvas.drawText(dayLetter(history.firstDayStartMs + i * DAY_MS), cx, height - ui.dp(4).toFloat(), lp)
            }
        }
    }

    private class HeatmapView(private val ui: Ui, private val history: UsageHistory) : View(ui.context as Context) {
        private var progress = 1f
        private val cell = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = labelPaint(ui, CAPTION_SP, ui.textMuted)
        private val rect = RectF()
        private val labelW = ui.dp(LEFT_LABEL_DP)
        private val hourLabels = mapOf(0 to "4A", 6 to "10A", 12 to "4P", 18 to "10P")

        init {
            contentDescription = "Heatmap of phone use by day and hour"
            grow(this) { progress = it }
        }

        override fun onMeasure(w: Int, h: Int) {
            val width = MeasureSpec.getSize(w)
            val gap = ui.dp(GAP_DP)
            val cellH = ui.dp(CELL_H_DP)
            val rows = history.days
            setMeasuredDimension(width, rows * (cellH + gap) + ui.dp(AXIS_DP))
        }

        override fun onDraw(canvas: Canvas) {
            val gap = ui.dp(GAP_DP).toFloat()
            val cols = UsageHistory.HOURS
            val cellW = (width - labelW - gap * (cols - 1)) / cols
            val cellH = ui.dp(CELL_H_DP).toFloat()
            val radius = ui.dp(CELL_RADIUS_DP).toFloat()
            val maxMs = history.maxCellMs
            for (d in 0 until history.days) {
                val y = d * (cellH + gap)
                canvas.drawText(dayName(history.firstDayStartMs + d * DAY_MS), 0f, y + cellH * 0.75f, text)
                for (h in 0 until cols) {
                    val level = UsageHistory.level(history.heat[d][h], maxMs)
                    cell.color = if (level == 0) {
                        ColorUtils.setAlphaComponent(ui.textPrimary, EMPTY_ALPHA)
                    } else {
                        ColorUtils.setAlphaComponent(ui.accent, (LEVEL_ALPHA[level] * progress).toInt().coerceAtLeast(EMPTY_ALPHA))
                    }
                    val x = labelW + h * (cellW + gap)
                    rect.set(x, y, x + cellW, y + cellH)
                    canvas.drawRoundRect(rect, radius, radius, cell)
                }
            }
            val axisY = history.days * (cellH + gap) + ui.dp(AXIS_DP) * 0.7f
            hourLabels.forEach { (h, label) -> canvas.drawText(label, labelW + h * (cellW + gap), axisY, text) }
        }
    }

    private fun shortDuration(ms: Long): String {
        val min = (ms / MIN_MS).toInt()
        return if (min >= 60) "${min / 60}h" + (if (min % 60 >= 10) "${min % 60}" else "") else "${min}m"
    }

    private val LEVEL_ALPHA = intArrayOf(0, 90, 150, 205, 255)
    private const val MIN_MS = 60_000L
    private const val DAY_MS = 86_400_000L
    private const val GROW_MS = 450L
    private const val HEIGHT_DP = 150
    private const val VALUE_PAD_DP = 20
    private const val LABEL_PAD_DP = 22
    private const val MIN_BAR_DP = 6
    private const val BAR_RADIUS_DP = 10
    private const val BAR_FRACTION = 0.56f
    private const val FADED_ALPHA = 110
    private const val CAPTION_SP = 11f
    private const val VALUE_SP = 11f
    private const val LEFT_LABEL_DP = 34
    private const val GAP_DP = 2
    private const val CELL_H_DP = 22
    private const val CELL_RADIUS_DP = 5
    private const val AXIS_DP = 22
    private const val EMPTY_ALPHA = 22
}
