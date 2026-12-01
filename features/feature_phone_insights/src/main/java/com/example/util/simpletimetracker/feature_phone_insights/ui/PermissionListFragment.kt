package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.permissions.BrandChecklists
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem

/**
 * Settings screen that lists every permission and its state. Nothing is asked here automatically:
 * each "Allow" opens the single-permission page for that one item.
 */
class PermissionListFragment : Fragment() {

    private lateinit var ui: Ui
    private lateinit var checker: PermissionChecker
    private lateinit var column: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Motion.applyScreenTransitions(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ui = Ui(requireContext())
        checker = PermissionChecker(requireContext())
        column = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        return ScrollView(requireContext()).apply {
            clipToPadding = false
            addView(column)
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle(getString(R.string.pi_t_permissions))
        render()
    }

    private fun render() {
        column.removeAllViews()
        val checker = PermissionChecker(requireContext())
        PermissionItem.values().filter(checker::isApplicable).forEach { column.addView(itemCard(it)) }
        column.addView(RestrictedHelp.card(ui, column))
        column.addView(brandCard())
        ui.staggerIn(column)
    }

    private fun itemCard(item: PermissionItem): View {
        val holder = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        val body = ui.card(holder)
        val granted = checker.isGranted(item)
        val row = LinearLayout(requireContext()).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(ui.badge(PermissionStepFragment.iconFor(item), if (granted) ui.good else ui.accent, 48))
        val texts = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = ui.dp(Ui.SPACE_3)
                marginEnd = ui.dp(Ui.SPACE_2)
            }
        }
        texts.addView(ui.text(item.title + if (item.required) "" else "  (optional)", Ui.BODY, bold = true))
        texts.addView(ui.spacer(Ui.SPACE_1))
        texts.addView(ui.muted(item.reason, Ui.CAPTION))
        row.addView(texts)
        row.addView(
            if (granted) {
                ui.icon(R.drawable.ic_check_circle_24px, 28, ui.good).apply { contentDescription = getString(R.string.pi_t_allowed) }
            } else {
                ui.textButton(getString(R.string.pi_t_allow)) { (activity as? PhoneInsightsActivity)?.openStep(PermissionStepFragment.of(item)) }
            },
        )
        body.addView(row)
        return holder.getChildAt(0).also { holder.removeView(it) }
    }

    private fun brandCard(): View {
        val holder = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        val brand = BrandChecklists.forManufacturer(Build.MANUFACTURER)
        val body = ui.card(holder, "Keep it running: ${brand.brandName}", getString(R.string.pi_t_phone_makers_stop_background_apps_to))
        brand.steps.forEachIndexed { i, step ->
            body.addView(Widgets.labelValueRow(ui, "${i + 1}. $step", ""))
        }
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(ui.textButton(getString(R.string.pi_t_open_phone_settings_for_this_app)) { openAutostart(brand.autostartTargets) })
        return holder.getChildAt(0).also { holder.removeView(it) }
    }

    private fun openAutostart(targets: List<Pair<String, String>>) {
        for ((pkg, cls) in targets) {
            try {
                startActivity(Intent().setClassName(pkg, cls))
                return
            } catch (e: ActivityNotFoundException) {
                continue
            } catch (e: SecurityException) {
                continue
            }
        }
        startActivity(checker.appDetailsIntent())
    }
}

/** The "Android blocked a switch" help text, shared by the permission list and Settings. */
object RestrictedHelp {

    fun card(ui: Ui, container: LinearLayout): View {
        val holder = LinearLayout(container.context).apply { orientation = LinearLayout.VERTICAL }
        val body = ui.card(holder, "Switch greyed out or \"App was denied access\"?", PermissionStepFragment.UNLOCK_INTRO)
        PermissionStepFragment.UNLOCK_TITLES.forEachIndexed { i, title ->
            body.addView(ui.text("Step ${i + 1}: $title", Ui.BODY, bold = true))
            body.addView(ui.muted(PermissionStepFragment.UNLOCK_STEPS[i], Ui.BODY))
            body.addView(ui.spacer(Ui.SPACE_2))
        }
        return holder.getChildAt(0).also { holder.removeView(it) }
    }
}
