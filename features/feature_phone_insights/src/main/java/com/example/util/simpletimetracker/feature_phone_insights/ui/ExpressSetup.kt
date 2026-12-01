package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import com.example.util.simpletimetracker.feature_phone_insights.FeatureController
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem

/** What is left of an express walk: the pages after the current one, this page's number, and the total. */
data class ExpressPlan(val after: List<PermissionItem>, val index: Int, val total: Int)

object ExpressSetup {

    /** After a page in the express walk: switch on the features this permission now makes possible. */
    fun applyGranted(context: Context, item: PermissionItem) {
        val checker = PermissionChecker(context)
        if (!checker.isGranted(item)) return
        if (checker.isSpecialAccess(item)) checker.confirmUnlocked()
        val gate = InsightsPrefs.get(context).gate
        FeatureFlags.expressFlags(item)
            .filter { FeatureFlags.isUsable(it, checker::isGranted) }
            .forEach {
                gate.setEnabled(it, true)
                FeatureController.apply(context, it, true)
            }
    }

    /** First page of the walk, or null when everything is already granted. */
    fun firstStep(context: Context, root: Boolean): Fragment? {
        val checker = PermissionChecker(context)
        // Permissions granted earlier still need their feature switched on.
        FeatureFlags.EXPRESS_ORDER.filter { checker.isGranted(it) }.forEach { applyGranted(context, it) }
        val pending = FeatureFlags.expressPending(checker::isGranted)
        if (pending.isEmpty()) return null
        return PermissionStepFragment.of(pending.first(), root = root, express = ExpressPlan(pending.drop(1), 1, pending.size))
    }
}

/** Honest explainer before the walk: Sutra cannot grant anything itself. Skippable, never forced. */
class ExpressIntroFragment : Fragment() {

    private val isRoot: Boolean get() = requireArguments().getBoolean(ARG_ROOT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Motion.applyScreenTransitions(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ui = Ui(requireContext())
        val column = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        column.addView(header(ui))
        val body = ui.card(column)
        val count = FeatureFlags.expressPending(PermissionChecker(requireContext())::isGranted).size
        body.addView(ui.text(getString(R.string.pi_t_set_up_everything_in_one_sitting), Ui.BODY + 1, bold = true))
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(
            ui.muted(
                "Sutra will walk you through $count permission${if (count == 1) "" else "s"}, one page at a time: usage access, battery, " +
                    "places, activity and notification counts. Each page explains one thing and asks once.",
                Ui.BODY,
            ),
        )
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(ui.muted(PermissionStepFragment.EXPRESS_NOTE + " Anything you skip stays off. Everything stays on this phone.", Ui.BODY))
        body.addView(ui.spacer(Ui.SPACE_3))
        body.addView(ui.primaryButton(getString(R.string.pi_t_set_up_everything_now)) { start() })
        body.addView(ui.textButton(if (isRoot) getString(R.string.pi_t_skip_start_with_the_basics) else getString(R.string.pi_t_not_now)) { leave() })
        ui.staggerIn(column)
        return ScrollView(requireContext()).apply {
            isFillViewport = true
            addView(column)
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle("")
    }

    private fun header(ui: Ui): View = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(ui.dp(24), ui.dp(Ui.SPACE_3 * 2), ui.dp(24), ui.dp(Ui.SPACE_3 * 2))
        background = ui.heroGradient().apply {
            val r = ui.dp(28).toFloat()
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        }
        addView(ui.badge(R.drawable.ic_security_24px, Color.WHITE, 80))
        addView(ui.spacer(Ui.SPACE_3))
        addView(ui.text(getString(R.string.pi_t_turn_on_full_tracking), Ui.TITLE + 4, bold = true, color = Color.WHITE).apply { gravity = Gravity.CENTER })
    }

    private fun start() {
        val host = activity as? PhoneInsightsActivity ?: return
        val first = ExpressSetup.firstStep(requireContext().applicationContext, isRoot)
        host.openStep(first ?: ExpressSummaryFragment.of(isRoot))
    }

    private fun leave() {
        val host = activity as? PhoneInsightsActivity ?: return
        if (isRoot) host.showRoot() else host.closeSteps()
    }

    companion object {
        private const val ARG_ROOT = "root"

        fun of(root: Boolean) = ExpressIntroFragment().apply {
            arguments = Bundle().apply { putBoolean(ARG_ROOT, root) }
        }
    }
}

/** End of the walk: what is on, and a tap-to-fix for anything still off. */
class ExpressSummaryFragment : Fragment() {

    private val isRoot: Boolean get() = requireArguments().getBoolean(ARG_ROOT)
    private lateinit var column: LinearLayout
    private lateinit var ui: Ui

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Motion.applyScreenTransitions(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ui = Ui(requireContext())
        column = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        return ScrollView(requireContext()).apply { addView(column) }
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle(getString(R.string.pi_t_summary))
        render()
    }

    private fun render() {
        column.removeAllViews()
        val checker = PermissionChecker(requireContext())
        val on = FeatureFlags.EXPRESS_ORDER.count { checker.isGranted(it) }
        val body = ui.card(column, getString(R.string.pi_t_setup_summary), "$on of ${FeatureFlags.EXPRESS_ORDER.size} permissions on. Anything off simply stays off.")
        FeatureFlags.EXPRESS_ORDER.forEach { item ->
            val granted = checker.isGranted(item)
            val row = LinearLayout(requireContext()).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ui.dp(48)
            }
            row.addView(
                ui.text("${item.title}: ${if (granted) "On" else getString(R.string.pi_t_needs_permission)}", Ui.BODY, bold = !granted).apply {
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                },
            )
            if (granted) {
                row.addView(ui.icon(R.drawable.ic_check_circle_24px, 24, ui.good).apply { contentDescription = "On" })
            } else {
                row.addView(
                    ui.textButton(getString(R.string.pi_t_fix)) {
                        val flag = FeatureFlags.expressFlags(item).firstOrNull { it.permissions.contains(item) }
                        (activity as? PhoneInsightsActivity)?.openStep(PermissionStepFragment.of(item, flag))
                    },
                )
            }
            body.addView(row)
        }
        val actions = ui.card(column)
        actions.addView(
            ui.primaryButton(getString(R.string.pi_t_done_2)) {
                val host = activity as? PhoneInsightsActivity
                if (host != null) {
                    if (isRoot) host.showRoot() else host.closeSteps()
                }
            },
        )
        ui.staggerIn(column)
    }

    companion object {
        private const val ARG_ROOT = "root"

        fun of(root: Boolean) = ExpressSummaryFragment().apply {
            arguments = Bundle().apply { putBoolean(ARG_ROOT, root) }
        }
    }
}
