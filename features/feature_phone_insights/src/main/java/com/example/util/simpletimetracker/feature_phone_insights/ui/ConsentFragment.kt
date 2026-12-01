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
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import com.example.util.simpletimetracker.feature_phone_insights.collector.CollectWorker
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.google.android.material.checkbox.MaterialCheckBox

/** Consent text shown before anything is tracked. Bump [InsightsPrefs.CONSENT_VERSION] when it changes. */
object ConsentText {
    val tracked = listOf(
        Triple(R.drawable.ic_smartphone_24px, "App usage", "Which apps you open, for how long, and when."),
        Triple(R.drawable.ic_schedule_24px, "Screen time and unlocks", "When the screen is on and how often you unlock."),
        Triple(R.drawable.ic_timer_24px, "Your timers", "The activities you time in the Timers tab, so the report can show your whole day in order."),
        Triple(
            R.drawable.ic_place_24px,
            "Places (optional, off until you turn it on)",
            "Saves your position on this phone every few minutes and keeps it for the days you choose. " +
                "Only the time at places you named, like Home and Office, can appear in a report.",
        ),
        Triple(R.drawable.ic_directions_walk_24px, "Activity and steps (optional, off until you turn it on)", "Walking, sitting and daily steps."),
        Triple(R.drawable.ic_notifications_24px, "Notification counts (optional, off until you turn it on)", "How many each app sends. Only the app name and time, never the message."),
    )
    val promises = listOf(
        "Everything is stored only on this phone. Sutra has no internet access at all.",
        "Nothing leaves this phone unless you share a report yourself. You pick the chat and tap Send.",
        "Before sharing you can hide any app, the times, places and notes.",
        "Notification text, GPS coordinates and data usage never appear in a report.",
        "You can pause, or delete everything, at any time in Settings. Uninstalling removes it all.",
    )
}

/** First-launch consent. Also reused read-only from Settings. */
class ConsentFragment : Fragment() {

    private val readOnly: Boolean get() = arguments?.getBoolean(ARG_READ_ONLY) == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Motion.applyScreenTransitions(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ui = Ui(requireContext())
        val prefs = InsightsPrefs.get(requireContext())
        val scroll = ScrollView(requireContext()).apply { clipToPadding = false }
        val column = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(column)
        column.addView(header(ui))
        val tracked = ui.card(column, getString(R.string.pi_t_what_sutra_notes_on_this_phone))
        ConsentText.tracked.forEachIndexed { i, (icon, title, text) ->
            if (i > 0) tracked.addView(ui.spacer(Ui.SPACE_3))
            tracked.addView(row(ui, icon, title, text))
        }
        val promise = ui.card(column, getString(R.string.pi_t_your_data_stays_with_you))
        ConsentText.promises.forEachIndexed { i, line ->
            if (i > 0) promise.addView(ui.spacer(Ui.SPACE_2))
            promise.addView(row(ui, R.drawable.ic_check_circle_24px, null, line, ui.good))
        }
        if (!readOnly) FeatureToggles.render(this, ui, column, beforeConsent = true) { }
        if (readOnly) {
            val info = ui.card(column)
            val whenText = if (prefs.consentTimeMs > 0) Formatters.date(prefs.consentTimeMs) + " " + Formatters.time(prefs.consentTimeMs) else "not given"
            info.addView(ui.muted("Consent given: $whenText  ·  text version ${prefs.consentVersion}"))
        } else {
            actions(ui, column)
        }
        return scroll
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle(if (readOnly) getString(R.string.pi_t_your_consent) else "")
    }

    private fun header(ui: Ui): View {
        val box = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(ui.dp(24), ui.dp(Ui.SPACE_3 * 2), ui.dp(24), ui.dp(Ui.SPACE_3 * 2))
            background = ui.heroGradient().apply { cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, ui.dp(28).toFloat(), ui.dp(28).toFloat(), ui.dp(28).toFloat(), ui.dp(28).toFloat()) }
        }
        if (!readOnly) box.addView(ui.stepBar(1, 4))
        box.addView(ui.badge(R.drawable.ic_insights_sutra, Color.WHITE, 72))
        box.addView(ui.spacer(Ui.SPACE_3))
        box.addView(ui.text(getString(R.string.pi_app_name), Ui.DISPLAY - 8, bold = true, color = Color.WHITE))
        box.addView(ui.spacer(Ui.SPACE_2))
        box.addView(ui.text(getString(R.string.pi_t_understand_your_phone_habits_privately), Ui.HEADLINE, color = Color.argb(220, 255, 255, 255)).apply { gravity = Gravity.CENTER })
        return box
    }

    private fun row(ui: Ui, icon: Int, title: String?, text: String, tint: Int = ui.accent): View {
        val row = LinearLayout(requireContext()).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(ui.badge(icon, tint, 40))
        val col = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(Ui.SPACE_3) }
        }
        if (title != null) col.addView(ui.text(title, Ui.BODY, bold = true))
        col.addView(if (title != null) ui.muted(text, Ui.BODY) else ui.text(text, Ui.BODY))
        row.addView(col)
        return row
    }

    private fun actions(ui: Ui, column: LinearLayout) {
        val box = ui.card(column)
        val check = MaterialCheckBox(requireContext()).apply {
            text = getString(R.string.pi_t_i_understand_and_agree)
            textSize = Ui.BODY
            setTextColor(ui.textPrimary)
            minHeight = ui.dp(48)
        }
        val start = ui.primaryButton(getString(R.string.pi_t_start)) { accept() }.apply { isEnabled = false; alpha = DISABLED_ALPHA }
        check.setOnCheckedChangeListener { v, checked ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            start.isEnabled = checked
            start.animate().alpha(if (checked) 1f else DISABLED_ALPHA).setDuration(ANIM_MS).start()
        }
        box.addView(check)
        box.addView(ui.spacer(Ui.SPACE_2))
        box.addView(start)
    }

    private fun accept() {
        val ctx = requireContext()
        InsightsPrefs.get(ctx).apply {
            consentTimeMs = System.currentTimeMillis()
            consentVersion = InsightsPrefs.CONSENT_VERSION
            isPaused = false
            wizardAutoShown = true
        }
        CollectWorker.schedule(ctx)
        // Setup asks for the one core permission only. Everything else is asked later, when a feature is turned on.
        val host = activity as PhoneInsightsActivity
        val missing = FeatureFlags.onboardingMissing(PermissionChecker(ctx)::isGranted).firstOrNull()
        if (missing != null) {
            host.replaceRoot(PermissionStepFragment.of(missing, root = true))
            return
        }
        // Usage access is already on: carry on with the guided setup (battery, then ready).
        val prefs = InsightsPrefs.get(ctx)
        val batteryDone = PermissionChecker(ctx).isGranted(PermissionItem.BATTERY) || PermissionItem.BATTERY.name in prefs.wizardSkipped
        host.replaceRoot(if (batteryDone) ReadyFragment() else PermissionStepFragment.of(PermissionItem.BATTERY, root = true))
    }

    companion object {
        private const val ARG_READ_ONLY = "read_only"
        private const val DISABLED_ALPHA = 0.4f
        private const val ANIM_MS = 200L

        fun readOnly() = ConsentFragment().apply { arguments = Bundle().apply { putBoolean(ARG_READ_ONLY, true) } }
    }
}
