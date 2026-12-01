package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.habit.ReminderWorker
import com.google.android.material.switchmaterial.SwitchMaterial

/** Two friendly first-open screens: what the app gives you, and the daily habit. */
class OnboardingFragment : Fragment() {

    private var page = 0
    private var reminderOn = false
    private lateinit var holder: LinearLayout

    // Asked at the moment the reminder switch is turned on, never at the end of setup.
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            reminderOn = false
            if (isAdded) render(animate = false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getInt(STATE_PAGE) ?: 0
        reminderOn = savedInstanceState?.getBoolean(STATE_REMINDER) ?: false
        Motion.applyScreenTransitions(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_PAGE, page)
        outState.putBoolean(STATE_REMINDER, reminderOn)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        holder = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        return ScrollView(requireContext()).apply {
            isFillViewport = true
            addView(holder)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        render(animate = savedInstanceState == null)
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle("")
    }

    private fun render(animate: Boolean) {
        val ui = Ui(requireContext())
        holder.removeAllViews()
        holder.addView(hero(ui))
        val body = ui.card(holder)
        if (page == 0) pageOne(ui, body) else pageTwo(ui, body)
        holder.addView(dots(ui))
        holder.addView(buttons(ui))
        if (animate) ui.staggerIn(holder)
    }

    private fun hero(ui: Ui): View {
        val box = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(ui.dp(24), ui.dp(Ui.SPACE_3 * 2), ui.dp(24), ui.dp(Ui.SPACE_3 * 2))
            background = ui.heroGradient().apply {
                val r = ui.dp(28).toFloat()
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
            }
        }
        val icon = if (page == 0) R.drawable.ic_insights_sutra else R.drawable.ic_whatshot_24px
        box.addView(ui.badge(icon, Color.WHITE, 80))
        box.addView(ui.spacer(Ui.SPACE_3))
        val title = if (page == 0) R.string.pi_onb_title_1 else R.string.pi_onb_title_2
        box.addView(ui.text(getString(title), Ui.TITLE + 4, bold = true, color = Color.WHITE).apply { gravity = Gravity.CENTER })
        return box
    }

    private fun pageOne(ui: Ui, body: LinearLayout) {
        body.addView(ui.text(getString(R.string.pi_onb_body_1), Ui.BODY + 1))
    }

    private fun pageTwo(ui: Ui, body: LinearLayout) {
        body.addView(ui.text(getString(R.string.pi_onb_body_2), Ui.BODY + 1))
        body.addView(ui.spacer(Ui.SPACE_3))
        body.addView(
            SwitchMaterial(requireContext()).apply {
                Ui(context).tintSwitch(this)
                text = getString(R.string.pi_onb_reminder)
                textSize = Ui.BODY
                setTextColor(ui.textPrimary)
                isChecked = reminderOn
                minHeight = ui.dp(48)
                setOnCheckedChangeListener { v, checked ->
                    Motion.haptic(v)
                    reminderOn = checked
                    if (checked && needsNotificationPermission()) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
        )
        body.addView(ui.muted(getString(R.string.pi_onb_reminder_hint)))
    }

    private fun dots(ui: Ui): View {
        val row = LinearLayout(requireContext()).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(Ui.SPACE_2), 0, ui.dp(Ui.SPACE_2))
        }
        repeat(PAGES) { index ->
            val size = ui.dp(if (index == page) 10 else 8)
            row.addView(
                View(requireContext()).apply {
                    background = ui.rounded(if (index == page) ui.accent else ui.textMuted, 5)
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        marginStart = ui.dp(4)
                        marginEnd = ui.dp(4)
                    }
                },
            )
        }
        return row
    }

    private fun buttons(ui: Ui): View {
        val box = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(Ui.SPACE_3), 0, ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_3))
        }
        val last = page == PAGES - 1
        box.addView(
            ui.primaryButton(getString(if (last) R.string.pi_onb_start else R.string.pi_onb_next)) {
                if (last) {
                    onFinishClicked()
                } else {
                    page++
                    render(animate = true)
                }
            },
        )
        if (!last) {
            box.addView(
                ui.textButton(getString(R.string.pi_onb_skip)) {
                    reminderOn = false
                    finish()
                },
            )
        }
        return box
    }

    private fun onFinishClicked() = finish()

    private fun needsNotificationPermission(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        requireContext().checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun finish() {
        val ctx = requireContext().applicationContext
        InsightsPrefs.get(ctx).apply {
            reminderEnabled = reminderOn
            onboardingDone = true
        }
        // WorkManager setup touches disk, so keep it off the main thread.
        Thread { ReminderWorker.sync(ctx, restart = true) }.start()
        (activity as? PhoneInsightsActivity)?.showRoot()
    }

    private companion object {
        const val PAGES = 2
        const val STATE_PAGE = "page"
        const val STATE_REMINDER = "reminder"
    }
}
