package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs

/** Last setup step: Sutra is recording. Pick activities, then go to Today. */
class ReadyFragment : Fragment() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Motion.applyScreenTransitions(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ui = Ui(requireContext())
        val column = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        val hero = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(ui.dp(24), ui.dp(Ui.SPACE_3 * 2), ui.dp(24), ui.dp(Ui.SPACE_3 * 2))
            background = ui.heroGradient().apply {
                val r = ui.dp(28).toFloat()
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
            }
        }
        hero.addView(ui.stepBar(STEP, TOTAL))
        hero.addView(ui.badge(R.drawable.ic_check_circle_24px, Color.WHITE, 80))
        hero.addView(ui.spacer(Ui.SPACE_3))
        hero.addView(ui.text("Sutra is recording", Ui.TITLE + 4, bold = true, color = Color.WHITE).apply { gravity = Gravity.CENTER })
        column.addView(hero)
        val body = ui.card(column)
        body.addView(
            ui.text(
                "Your phone use is now recorded on this phone only. Choose the activities you do " +
                    "(Office Work, Study, Gym). Then Today shows your whole day in order, and you can share it on WhatsApp.",
                Ui.BODY + 1,
            ),
        )
        body.addView(ui.spacer(Ui.SPACE_3))
        body.addView(ui.primaryButton("Pick my activities") { finish { it.replaceRoot(ActivityPickerFragment()) } })
        body.addView(ui.textButton("Go to Today") { finish { it.showRoot() } })
        return ScrollView(requireContext()).apply { addView(column) }
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle("")
    }

    private fun finish(next: (PhoneInsightsActivity) -> Unit) {
        InsightsPrefs.get(requireContext().applicationContext).onboardingDone = true
        (activity as? PhoneInsightsActivity)?.let(next)
    }

    private companion object {
        const val STEP = 4
        const val TOTAL = 4
    }
}
