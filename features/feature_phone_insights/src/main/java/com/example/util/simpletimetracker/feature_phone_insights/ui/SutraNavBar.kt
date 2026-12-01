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
        elevation = ui.dp(8).toFloat()
        background = ui.rounded(ui.cardColor, 0)
        layoutParams = ui.lp()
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
        row.addView(ui.icon(icon, ICON_DP, ui.textMuted))
        row.addView(ui.text(activity.getString(label), Ui.CAPTION, bold = true, color = ui.textMuted).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
        })
        ui.makeTappable(row, onClick)
        items += row
        return row
    }

    private fun tint(row: LinearLayout, active: Boolean) {
        val color = if (active) ui.accent else ui.textMuted
        (row.getChildAt(0) as android.widget.ImageView).imageTintList = android.content.res.ColorStateList.valueOf(color)
        (row.getChildAt(1) as android.widget.TextView).setTextColor(color)
    }

    companion object {
        const val TODAY = 0
        const val REPORT = 2
        const val SETTINGS = 3
        private const val ITEM_HEIGHT_DP = 60
        private const val ICON_DP = 24
    }
}
