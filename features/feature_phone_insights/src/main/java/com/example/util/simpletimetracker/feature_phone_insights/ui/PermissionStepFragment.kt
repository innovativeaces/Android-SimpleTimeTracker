package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.example.util.simpletimetracker.feature_phone_insights.FeatureController
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem

/**
 * One permission, one full page: icon, one-line benefit, "Continue" and "Not now".
 * "Continue" fires exactly ONE system request or opens ONE settings page. Two system prompts are never chained:
 * a feature that needs a second permission shows it as a new page the user opens with a new tap.
 *
 * For Usage Access and notification access on a sideloaded Android 13+ install, a 3-step unlock page comes first,
 * so the user never meets the greyed-out switch without knowing why.
 */
class PermissionStepFragment : Fragment() {

    private lateinit var ui: Ui
    private lateinit var checker: PermissionChecker
    private lateinit var holder: LinearLayout
    private val handler = Handler(Looper.getMainLooper())

    private val item: PermissionItem get() = PermissionItem.valueOf(requireArguments().getString(ARG_ITEM).orEmpty())
    private val flag: FeatureFlag? get() = requireArguments().getString(ARG_FLAG)?.let(FeatureFlag::valueOf)
    private val isRoot: Boolean get() = requireArguments().getBoolean(ARG_ROOT)
    private val isExpress: Boolean get() = requireArguments().getBoolean(ARG_EXPRESS)
    private val expressQueue: List<PermissionItem>
        get() = requireArguments().getString(ARG_QUEUE).orEmpty().split(',').filter { it.isNotEmpty() }.map(PermissionItem::valueOf)

    /** 0 = normal page, 1..3 = the restricted-settings unlock steps. */
    private var unlockStep = 0
    private var awaitingReturn = false
    private var finished = false

    private val singleRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { onRequestDone() }
    private val locationRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onRequestDone() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        unlockStep = savedInstanceState?.getInt(STATE_STEP) ?: 0
        awaitingReturn = savedInstanceState?.getBoolean(STATE_AWAITING) ?: false
        Motion.applyScreenTransitions(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, unlockStep)
        outState.putBoolean(STATE_AWAITING, awaitingReturn)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ui = Ui(requireContext())
        checker = PermissionChecker(requireContext())
        holder = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        return ScrollView(requireContext()).apply {
            isFillViewport = true
            clipToPadding = false
            addView(holder)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        render()
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle("")
        if (!awaitingReturn) return
        awaitingReturn = false
        // Settings can report the new state a moment after the page closes, so look again shortly.
        handler.postDelayed({ if (isAdded) onReturnedFromSettings() }, RETURN_DELAY_MS)
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroyView()
    }

    // ---- UI ----

    private fun render() {
        holder.removeAllViews()
        holder.addView(hero())
        val body = ui.card(holder)
        if (unlockStep > 0) renderUnlock(body) else renderExplainer(body)
        ui.staggerIn(holder)
    }

    private fun hero(): View {
        val box = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(ui.dp(24), ui.dp(Ui.SPACE_3 * 2), ui.dp(24), ui.dp(Ui.SPACE_3 * 2))
            background = ui.heroGradient().apply {
                val r = ui.dp(28).toFloat()
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
            }
        }
        if (isExpress) {
            val args = requireArguments()
            box.addView(ui.text("Step ${args.getInt(ARG_INDEX)} of ${args.getInt(ARG_TOTAL)}", Ui.CAPTION, bold = true, color = Color.WHITE))
            box.addView(ui.spacer(Ui.SPACE_2))
        } else if (isRoot && setupStep() > 0) {
            box.addView(ui.stepBar(setupStep(), SETUP_TOTAL))
        }
        box.addView(ui.badge(iconFor(item), Color.WHITE, 80))
        box.addView(ui.spacer(Ui.SPACE_3))
        val title = if (unlockStep > 0) getString(R.string.pi_t_android_blocks_this_for_apps_installed) else titleFor(item, flag)
        box.addView(ui.text(title, Ui.TITLE + 4, bold = true, color = Color.WHITE).apply { gravity = Gravity.CENTER })
        if (unlockStep > 0) {
            box.addView(ui.spacer(Ui.SPACE_2))
            box.addView(ui.text(getString(R.string.pi_t_one_time_unlock_3_steps), Ui.BODY, color = Color.argb(215, 255, 255, 255)).apply { gravity = Gravity.CENTER })
        }
        return box
    }

    private fun renderExplainer(body: LinearLayout) {
        body.addView(ui.text(benefitFor(item, flag), Ui.BODY + 1, bold = true))
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(ui.muted(item.reason, Ui.BODY))
        if (item == PermissionItem.USAGE_ACCESS) {
            body.addView(ui.spacer(Ui.SPACE_2))
            body.addView(ui.text("Tap Allow usage access, then tap Sutra. If it says Restricted, tap OK.", Ui.BODY, bold = true))
        }
        body.addView(ui.spacer(Ui.SPACE_3))
        if (item == PermissionItem.NOTIFICATION_ACCESS) disclosure(body)
        if (isExpress) body.addView(ui.muted(EXPRESS_NOTE, Ui.CAPTION))
        body.addView(ui.primaryButton(if (item == PermissionItem.NOTIFICATION_ACCESS) getString(R.string.pi_t_i_understand_continue) else continueLabel()) { onContinue() })
        body.addView(ui.textButton(if (isExpress) getString(R.string.pi_t_skip_this_one) else getString(R.string.pi_t_not_now)) { onNotNow() })
        if (checker.isSpecialAccess(item)) {
            body.addView(
                ui.textButton(getString(R.string.pi_t_the_switch_is_greyed_out)) {
                    unlockStep = 2
                    render()
                },
            )
        }
    }

    /** Prominent disclosure shown before the system page for notification access. */
    private fun disclosure(body: LinearLayout) {
        body.addView(ui.text(getString(R.string.pi_t_before_you_continue), Ui.BODY + 1, bold = true))
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(ui.text(NOTIFICATION_DISCLOSURE, Ui.BODY))
        body.addView(ui.spacer(Ui.SPACE_3))
    }

    private fun continueLabel(): String =
        if (item == PermissionItem.USAGE_ACCESS) "Allow usage access" else getString(R.string.pi_t_continue)

    private fun renderUnlock(body: LinearLayout) {
        body.addView(ui.muted(UNLOCK_INTRO, Ui.BODY))
        body.addView(ui.spacer(Ui.SPACE_3))
        UNLOCK_STEPS.forEachIndexed { index, text ->
            if (index == 0) return@forEachIndexed
            val number = index + 1
            val active = number == unlockStep
            val done = number < unlockStep
            body.addView(
                ui.text("${if (done) "Done  " else ""}Tap ${number - 1}: ${UNLOCK_TITLES[index]}", Ui.BODY, bold = active, color = if (active) ui.textPrimary else ui.textMuted),
            )
            if (active) body.addView(ui.muted(text, Ui.BODY))
            body.addView(ui.spacer(Ui.SPACE_2))
        }
        body.addView(ui.primaryButton(UNLOCK_BUTTONS[unlockStep - 1]) { onUnlockClicked() })
        body.addView(ui.textButton(getString(R.string.pi_t_not_now)) { onNotNow() })
    }

    // ---- actions ----

    private fun onContinue() {
        when (item) {
            PermissionItem.LOCATION -> locationRequest.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            PermissionItem.NOTIFICATIONS -> requestOne(Manifest.permission.POST_NOTIFICATIONS, Build.VERSION_CODES.TIRAMISU)
            PermissionItem.ACTIVITY_RECOGNITION -> requestOne(Manifest.permission.ACTIVITY_RECOGNITION, Build.VERSION_CODES.Q)
            PermissionItem.BACKGROUND_LOCATION -> continueBackgroundLocation()
            PermissionItem.USAGE_ACCESS, PermissionItem.NOTIFICATION_ACCESS, PermissionItem.BATTERY -> openSettingsPage()
        }
    }

    /** Below the Android version that has the permission it is already granted, so just move on. */
    private fun requestOne(permission: String, sinceSdk: Int) {
        if (Build.VERSION.SDK_INT < sinceSdk) onRequestDone() else singleRequest.launch(permission)
    }

    private fun continueBackgroundLocation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ has no popup for "All the time": the user picks it on the app's Location page.
            toast(getString(R.string.pi_t_choose_permissions_then_location_then_al))
            startFirst(listOf(checker.appDetailsIntent()))
        } else {
            requestOne(Manifest.permission.ACCESS_BACKGROUND_LOCATION, Build.VERSION_CODES.Q)
        }
    }

    private fun openSettingsPage() {
        startFirst(checker.settingsChain(item))
    }

    private fun onUnlockClicked() {
        when (unlockStep) {
            1, 3 -> openSettingsPage()
            else -> startFirst(listOf(checker.appDetailsIntent()))
        }
    }

    private fun onReturnedFromSettings() {
        if (checker.isGranted(item)) {
            if (checker.isSpecialAccess(item)) checker.confirmUnlocked()
            complete()
            return
        }
        if (unlockStep in 1..2) {
            unlockStep += 1
            render()
        } else if (unlockStep == 0 && checker.isSpecialAccess(item)) {
            // Came back without the permission: most likely the switch was greyed out.
            unlockStep = 2
            render()
        } else if (unlockStep == 3) {
            toast(getString(R.string.pi_t_still_off_turn_the_sutra_switch))
        }
    }

    private fun onRequestDone() {
        if (isAdded) complete()
    }

    private fun onNotNow() {
        if (isExpress) {
            advanceExpress()
            return
        }
        // A feature that cannot work without this permission goes back to OFF, so the switch never lies.
        val f = flag
        if (f != null && item in f.required) switchFlagOff(f)
        close()
    }

    /** The step is over: start the feature if it can work, offer the next page of the same feature, or close. */
    private fun complete() {
        if (finished) return
        if (isExpress) {
            ExpressSetup.applyGranted(requireContext().applicationContext, item)
            advanceExpress()
            return
        }
        val f = flag
        if (f != null) {
            val next = FeatureFlags.nextStep(f, item, checker::isGranted)
            if (FeatureFlags.isUsable(f, checker::isGranted)) {
                FeatureController.apply(requireContext().applicationContext, f, true)
                if (next != null) {
                    openNext(next, f)
                    return
                }
            } else {
                switchFlagOff(f)
            }
        }
        close()
    }

    private fun switchFlagOff(f: FeatureFlag) {
        InsightsPrefs.get(requireContext()).gate.setEnabled(f, false)
        FeatureController.apply(requireContext().applicationContext, f, false)
    }

    private fun openNext(next: PermissionItem, f: FeatureFlag) {
        finished = true
        (activity as? PhoneInsightsActivity)?.openStep(of(next, f))
    }

    /** Express walk: next page, or the summary after the last one. A skipped item just stays off. */
    private fun advanceExpress() {
        if (finished) return
        finished = true
        val host = activity as? PhoneInsightsActivity ?: return
        val rest = expressQueue
        val args = requireArguments()
        if (rest.isEmpty()) {
            host.openStep(ExpressSummaryFragment.of(isRoot))
            return
        }
        host.openStep(of(rest.first(), root = isRoot, express = ExpressPlan(rest.drop(1), args.getInt(ARG_INDEX) + 1, args.getInt(ARG_TOTAL))))
    }

    /** Guided setup: consent (1), usage access (2), battery (3), ready (4). 0 outside that path. */
    private fun setupStep(): Int = when (item) {
        PermissionItem.USAGE_ACCESS -> 2
        PermissionItem.BATTERY -> 3
        else -> 0
    }

    private fun close() {
        finished = true
        val host = activity as? PhoneInsightsActivity ?: return
        if (isRoot && !isExpress) {
            val prefs = InsightsPrefs.get(requireContext())
            when {
                item == PermissionItem.USAGE_ACCESS && checker.isGranted(item) -> {
                    val skipBattery = checker.isGranted(PermissionItem.BATTERY) || PermissionItem.BATTERY.name in prefs.wizardSkipped
                    host.replaceRoot(if (skipBattery) ReadyFragment() else of(PermissionItem.BATTERY, root = true))
                    return
                }
                item == PermissionItem.BATTERY -> {
                    prefs.wizardSkipped = prefs.wizardSkipped + PermissionItem.BATTERY.name
                    host.replaceRoot(ReadyFragment())
                    return
                }
            }
        }
        if (isRoot) host.showRoot() else host.closeSteps()
    }

    private fun startFirst(chain: List<Intent>) {
        chain.forEachIndexed { index, intent ->
            try {
                startActivity(intent)
                awaitingReturn = true
                if (index > 0) toast(checker.fallbackHint(item))
                return
            } catch (e: ActivityNotFoundException) {
                // Page missing on this phone: try the next one.
            } catch (e: SecurityException) {
                // Phone maker blocks this page: try the next one.
            } catch (e: RuntimeException) {
                // Some builds throw other errors for protected pages.
            }
        }
        toast(getString(R.string.pi_t_could_not_open_the_settings_page))
    }

    private fun toast(text: String) {
        if (isAdded) android.widget.Toast.makeText(requireContext(), text, android.widget.Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val ARG_ITEM = "item"
        private const val ARG_FLAG = "flag"
        private const val ARG_ROOT = "root"
        private const val ARG_EXPRESS = "express"
        private const val ARG_QUEUE = "queue"
        private const val ARG_INDEX = "index"
        private const val ARG_TOTAL = "total"
        const val EXPRESS_NOTE = "Sutra cannot turn this on by itself. It is your own tap, and you can skip it."
        private const val STATE_STEP = "unlock_step"
        private const val STATE_AWAITING = "awaiting"
        private const val RETURN_DELAY_MS = 350L
        private const val SETUP_TOTAL = 4

        const val NOTIFICATION_DISCLOSURE = "Sutra only counts that a notification arrived: the app name and the time. " +
            "It never reads the title, the message, the sender or any attachment, and nothing leaves this phone. " +
            "Android will warn that apps with this access can read notifications; Sutra does not. " +
            "You can switch it off any time in Settings."
        const val UNLOCK_INTRO = "Android blocked this for safety. 2 quick taps:"
        val UNLOCK_TITLES = listOf("", "Open App Info", "Turn Sutra ON")
        val UNLOCK_STEPS = listOf(
            "",
            "Tap Open App Info. Tap \u22EE at the top right, then Allow restricted settings, and confirm with your PIN.",
            "Go back and turn Sutra ON.",
        )
        val UNLOCK_BUTTONS = listOf("", "Open App Info", "Now turn Sutra ON")

        /** [flag] is the feature being switched on (null for setup). [root] replaces the whole screen instead of stacking. */
        fun of(
            item: PermissionItem,
            flag: FeatureFlag? = null,
            root: Boolean = false,
            express: ExpressPlan? = null,
        ) = PermissionStepFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_ITEM, item.name)
                flag?.let { putString(ARG_FLAG, it.name) }
                putBoolean(ARG_ROOT, root)
                express?.let {
                    putBoolean(ARG_EXPRESS, true)
                    putString(ARG_QUEUE, it.after.joinToString(",") { p -> p.name })
                    putInt(ARG_INDEX, it.index)
                    putInt(ARG_TOTAL, it.total)
                }
            }
        }

        fun iconFor(item: PermissionItem): Int = when (item) {
            PermissionItem.NOTIFICATIONS, PermissionItem.NOTIFICATION_ACCESS -> R.drawable.ic_notifications_24px
            PermissionItem.LOCATION, PermissionItem.BACKGROUND_LOCATION -> R.drawable.ic_place_24px
            PermissionItem.ACTIVITY_RECOGNITION -> R.drawable.ic_directions_walk_24px
            PermissionItem.USAGE_ACCESS -> R.drawable.ic_analytics_24px
            PermissionItem.BATTERY -> R.drawable.ic_battery_full_24px
        }

        fun titleFor(item: PermissionItem, flag: FeatureFlag? = null): String = when (item) {
            PermissionItem.USAGE_ACCESS -> "See your screen time"
            PermissionItem.NOTIFICATIONS -> if (flag == FeatureFlag.PLACES) "Show the tracking note" else "Allow notifications"
            PermissionItem.LOCATION -> "Turn on Places"
            PermissionItem.BACKGROUND_LOCATION -> "Keep Places running in the background"
            PermissionItem.ACTIVITY_RECOGNITION -> "Count your steps"
            PermissionItem.BATTERY -> "Keep Sutra running"
            PermissionItem.NOTIFICATION_ACCESS -> "Count notifications per app"
        }

        fun benefitFor(item: PermissionItem, flag: FeatureFlag? = null): String = when (item) {
            PermissionItem.USAGE_ACCESS -> "Sutra reads which apps you used and for how long. This is what powers your day timeline and report."
            PermissionItem.NOTIFICATIONS -> if (flag == FeatureFlag.PLACES) {
                "A small note shows while Places runs, so you always know it is on."
            } else {
                "Lets Sutra show your daily reminder."
            }
            PermissionItem.LOCATION -> "See how long you spend at Home, Office and other places. Stays on this phone."
            PermissionItem.BACKGROUND_LOCATION -> "Places keeps working when the app is closed. Choose \"Allow all the time\"."
            PermissionItem.ACTIVITY_RECOGNITION -> "Counts your steps and tells walking from sitting. Stays on this phone."
            PermissionItem.BATTERY -> "Stops the phone from putting Sutra to sleep, so your day has no gaps."
            PermissionItem.NOTIFICATION_ACCESS -> "See which apps send the most notifications. Only the app name and time are kept, never the message."
        }
    }
}
