package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitBridge
import com.example.util.simpletimetracker.feature_phone_insights.habit.PickerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Setup step: choose which ready-made activities to keep. Everything starts checked, so "Keep these" with
 * no taps keeps the full set. Unchecked ones are removed from the timers. Needs no permission.
 */
class ActivityPickerFragment : Fragment() {

    private lateinit var ui: Ui
    private lateinit var list: LinearLayout
    private val unchecked = HashSet<Long>()
    private var shown: List<PickerActivity> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Motion.applyScreenTransitions(this)
        savedInstanceState?.getLongArray(STATE_UNCHECKED)?.let { unchecked.addAll(it.toList()) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLongArray(STATE_UNCHECKED, unchecked.toLongArray())
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ui = Ui(requireContext())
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
        hero.addView(ui.text("Pick your activities", Ui.TITLE, bold = true, color = Color.WHITE).apply { gravity = Gravity.CENTER })
        hero.addView(ui.spacer(Ui.SPACE_3))
        hero.addView(ui.text("Untick what you do not do. You can add your own any time in Timers.", Ui.BODY, color = Color.WHITE).apply { gravity = Gravity.CENTER })
        column.addView(hero)
        val body = ui.card(column)
        list = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        body.addView(ui.spacer(Ui.SPACE_3))
        body.addView(ui.primaryButton("Keep these") { save() }.apply { contentDescription = "Keep these activities" })
        body.addView(ui.textButton("Skip, keep all") { finish() })
        return ScrollView(requireContext()).apply { addView(column) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        ui.skeleton(list, 3)
        viewLifecycleOwner.lifecycleScope.launch {
            val items = withContext(Dispatchers.IO) { HabitBridge.pickerActivities() }
            if (items.isEmpty()) {
                // Nothing to choose from (tracker not reachable, or the person already has their own set).
                finish()
                return@launch
            }
            shown = items
            draw()
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle("")
    }

    private fun draw() {
        list.removeAllViews()
        shown.forEach { item ->
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ui.dp(48)
            }
            row.addView(
                View(requireContext()).apply {
                    background = ui.rounded(item.colorArgb or ALPHA_OPAQUE, 6)
                    layoutParams = LinearLayout.LayoutParams(ui.dp(12), ui.dp(12)).apply { marginEnd = ui.dp(12) }
                },
            )
            row.addView(
                CheckBox(requireContext()).apply {
                    buttonTintList = android.content.res.ColorStateList.valueOf(Ui(context).accent)
                    text = item.name
                    textSize = Ui.BODY
                    setTextColor(ui.textPrimary)
                    isChecked = item.id !in unchecked
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnCheckedChangeListener { v, on ->
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        if (on) unchecked.remove(item.id) else unchecked.add(item.id)
                    }
                },
            )
            list.addView(row)
        }
        ui.staggerIn(list)
    }

    private fun save() {
        val remove = unchecked.toList()
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) { HabitBridge.removeActivities(remove) }
            finish()
        }
    }

    private fun finish() {
        InsightsPrefs.get(requireContext().applicationContext).activitiesPicked = true
        (activity as? PhoneInsightsActivity)?.showRoot()
    }

    private companion object {
        const val STATE_UNCHECKED = "unchecked"
        const val ALPHA_OPAQUE = 0xFF000000.toInt()
    }
}
