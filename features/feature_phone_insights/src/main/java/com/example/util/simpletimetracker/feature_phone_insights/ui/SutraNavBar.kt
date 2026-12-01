package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.R

/** Bottom bar: Today, Timers, Report, Settings. Four equal tabs, one line of label each. */
class SutraNavBar(
    private val activity: PhoneInsightsActivity,
    onToday: () -> Unit,
    onTimers: () -> Unit,
    onReport: () -> Unit,
    onSettings: () -> Unit,
) {

    private val ui = Ui(activity)
    private val items = ArrayList<LinearLayout>()

    val view: LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        visibility = View.GONE
        elevation = ui.dp(10).toFloat()
        setPadding(ui.dp(Ui.SPACE_2), ui.dp(Ui.SPACE_1), ui.dp(Ui.SPACE_2), ui.dp(Ui.SPACE_1))
        background = ui.rounded(ui.navColor, BAR_RADIUS_DP)
        // Floating pill: inset from the screen edges with a soft shadow, Material 3 Expressive style.
        layoutParams = ui.lp().apply {
            marginStart = ui.dp(Ui.SPACE_3)
            marginEnd = ui.dp(Ui.SPACE_3)
            bottomMargin = ui.dp(Ui.SPACE_2 + Ui.SPACE_1)
            topMargin = ui.dp(Ui.SPACE_1)
        }
        addView(item(R.drawable.ic_today_24px, R.string.pi_nav_today, onToday))
        addView(item(R.drawable.ic_timer_24px, R.string.pi_nav_timers, onTimers))
        addView(item(R.drawable.ic_description_24px, R.string.pi_nav_report, onReport))
        addView(item(R.drawable.ic_settings_24px, R.string.pi_nav_settings, onSettings))
    }

    fun show(active: Int) {
        view.visibility = View.VISIBLE
        items.forEachIndexed { index, row -> tint(row, index == active) }
    }

    fun hide() {
        view.visibility = View.GONE
    }

    private fun item(icon: Int, label: Int, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ui.dp(ITEM_HEIGHT_DP), 1f)
            contentDescription = activity.getString(label)
        }
        val pill = LinearLayout(activity).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ui.dp(PILL_W_DP), ui.dp(PILL_H_DP))
            addView(ui.icon(icon, ICON_DP, ui.textMuted))
        }
        row.addView(pill)
        row.addView(
            ui.text(activity.getString(label), Ui.CAPTION, bold = true, color = ui.textMuted).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
            },
        )
        ui.makeTappable(row, onClick)
        items += row
        return row
    }

    private fun tint(row: LinearLayout, active: Boolean) {
        val color = if (active) ui.onPrimaryContainer else ui.textMuted
        val pill = row.getChildAt(0) as LinearLayout
        (pill.getChildAt(0) as android.widget.ImageView).imageTintList = android.content.res.ColorStateList.valueOf(color)
        (row.getChildAt(1) as android.widget.TextView).setTextColor(if (active) ui.accent else ui.textMuted)
        val wasActive = pill.background != null
        pill.background = if (active) ui.rounded(ui.primaryContainer, PILL_H_DP / 2) else null
        if (active && !wasActive && !Motion.reduced(activity)) {
            pill.scaleX = PILL_FROM_SCALE
            pill.animate().scaleX(1f).setDuration(PILL_MS).setInterpolator(android.view.animation.OvershootInterpolator()).start()
        }
    }

    companion object {
        const val TODAY = 0
        const val REPORT = 2
        const val SETTINGS = 3
        private const val ITEM_HEIGHT_DP = 64
        private const val ICON_DP = 24
        private const val BAR_RADIUS_DP = 32
        private const val PILL_W_DP = 64
        private const val PILL_H_DP = 32
        private const val PILL_FROM_SCALE = 0.6f
        private const val PILL_MS = 260L
    }
}
