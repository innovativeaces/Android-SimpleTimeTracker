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
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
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
 * Runs right after the person agreed on the consent screen, so there is no page per permission:
 * 1. every normal runtime permission of the features that are ON, in one request (system dialogs back to back);
 * 2. the Settings pages (usage access, notification access, battery) one after another, each opened automatically
 *    and checked when the person comes back, with only a one-line hint. The App Info unlock guide opens only when
 *    Android really blocked the switch. A "no" is skipped silently and can be turned on later in Settings.
 */
class SetupChainFragment : Fragment() {

    private enum class Step { RUNTIME, USAGE_ACCESS, NOTIFICATION_ACCESS, BATTERY }

    private lateinit var checker: PermissionChecker
    private lateinit var ui: Ui
    private lateinit var holder: LinearLayout
    private val handler = Handler(Looper.getMainLooper())

    private var steps: List<Step> = emptyList()
    private var index = 0
    private var attempt = 0
    private var awaitingReturn = false
    private var finished = false

    private val runtimeRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (isAdded) nextStep()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        index = savedInstanceState?.getInt(STATE_INDEX) ?: 0
        attempt = savedInstanceState?.getInt(STATE_ATTEMPT) ?: 0
        awaitingReturn = savedInstanceState?.getBoolean(STATE_AWAITING) ?: false
        Motion.applyScreenTransitions(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_INDEX, index)
        outState.putInt(STATE_ATTEMPT, attempt)
        outState.putBoolean(STATE_AWAITING, awaitingReturn)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ui = Ui(requireContext())
        checker = PermissionChecker(requireContext())
        holder = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        return ScrollView(requireContext()).apply {
            isFillViewport = true
            addView(holder)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        steps = buildSteps()
        if (steps.isEmpty()) {
            // Everything is already granted: never ask again, go straight to the dashboard.
            startReadyFeatures()
            InsightsPrefs.get(requireContext().applicationContext).onboardingDone = true
            finished = true
            handler.post { afterSetup() }
            return
        }
        drawProgress()
        if (savedInstanceState == null) handler.post { runStep() }
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle("")
        if (awaitingReturn && !finished) {
            awaitingReturn = false
            // A short beat so the system has recorded the switch before it is read.
            handler.postDelayed({ if (isAdded) onReturned() }, RETURN_DELAY_MS)
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroyView()
    }

    private fun enabledFlags(): Set<FeatureFlag> = InsightsPrefs.get(requireContext()).gate.enabledFlags()

    private fun buildSteps(): List<Step> {
        val queue = FeatureFlags.consentQueue(enabledFlags(), checker::isGranted)
        val result = mutableListOf<Step>()
        if (queue.any { it in RUNTIME_ITEMS }) result += Step.RUNTIME
        if (PermissionItem.USAGE_ACCESS in queue) result += Step.USAGE_ACCESS
        if (PermissionItem.NOTIFICATION_ACCESS in queue) result += Step.NOTIFICATION_ACCESS
        if (PermissionItem.BATTERY in queue) result += Step.BATTERY
        return result
    }

    private fun drawProgress() {
        holder.removeAllViews()
        val hero = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(ui.dp(24), ui.dp(Ui.SPACE_3 * 2), ui.dp(24), ui.dp(Ui.SPACE_3 * 2))
            background = ui.heroGradient().apply {
                val r = ui.dp(28).toFloat()
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
            }
        }
        hero.addView(ui.stepBar((index + 1).coerceAtMost(steps.size), steps.size, "Setup"))
        hero.addView(ui.badge(R.drawable.ic_security_24px, Color.WHITE, 80))
        hero.addView(ui.spacer(Ui.SPACE_3))
        hero.addView(ui.text(hintFor(steps.getOrNull(index)), Ui.HEADLINE, bold = true, color = Color.WHITE).apply { gravity = Gravity.CENTER })
        holder.addView(hero)
    }

    private fun hintFor(step: Step?): String = when (step) {
        Step.RUNTIME -> "Tap Allow on each question"
        Step.USAGE_ACCESS -> "Turn ON Sutra, then come back"
        Step.NOTIFICATION_ACCESS -> "Turn ON Sutra, then come back"
        Step.BATTERY -> "Allow it to run without limits, then come back"
        null -> "Almost done"
    }

    private fun runStep() {
        if (finished || !isAdded) return
        val step = steps.getOrNull(index)
        if (step == null) {
            finishSetup()
            return
        }
        drawProgress()
        when (step) {
            Step.RUNTIME -> requestRuntime()
            Step.USAGE_ACCESS -> openSpecial(PermissionItem.USAGE_ACCESS)
            Step.NOTIFICATION_ACCESS -> openSpecial(PermissionItem.NOTIFICATION_ACCESS)
            Step.BATTERY -> openSpecial(PermissionItem.BATTERY)
        }
    }

    private fun nextStep() {
        index++
        attempt = 0
        if (index >= steps.size) finishSetup() else runStep()
    }

    private fun requestRuntime() {
        val wanted = mutableListOf<String>()
        val flags = enabledFlags()
        if (FeatureFlag.PLACES in flags && !checker.isGranted(PermissionItem.LOCATION)) {
            wanted += Manifest.permission.ACCESS_FINE_LOCATION
            wanted += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        val needsActivity = FeatureFlag.ACTIVITY in flags || FeatureFlag.STEPS in flags
        if (needsActivity && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !checker.isGranted(PermissionItem.ACTIVITY_RECOGNITION)) {
            wanted += Manifest.permission.ACTIVITY_RECOGNITION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !checker.isGranted(PermissionItem.NOTIFICATIONS)) {
            wanted += Manifest.permission.POST_NOTIFICATIONS
        }
        if (wanted.isEmpty()) nextStep() else runtimeRequest.launch(wanted.toTypedArray())
    }

    private fun openSpecial(item: PermissionItem) {
        if (checker.isGranted(item)) {
            nextStep()
            return
        }
        // Blocked by Android (restricted settings)? Show the App Info guide first, and only in that case.
        if (attempt == 0 && checker.needsRestrictedUnlock(item)) {
            attempt = 1
            hint("On the next screen tap the three dots at the top right, then Allow restricted settings")
            open(listOf(checker.appDetailsIntent()))
            return
        }
        hint(hintFor(steps.getOrNull(index)))
        open(checker.settingsChain(item))
    }

    private fun open(chain: List<Intent>) {
        for (intent in chain) {
            try {
                startActivity(intent)
                awaitingReturn = true
                return
            } catch (e: ActivityNotFoundException) {
                // Try the next page.
            } catch (e: SecurityException) {
                // Phone maker blocks this page: try the next one.
            } catch (e: RuntimeException) {
                // Some builds throw other errors for protected pages.
            }
        }
        nextStep()
    }

    private fun onReturned() {
        val item = when (steps.getOrNull(index)) {
            Step.USAGE_ACCESS -> PermissionItem.USAGE_ACCESS
            Step.NOTIFICATION_ACCESS -> PermissionItem.NOTIFICATION_ACCESS
            Step.BATTERY -> PermissionItem.BATTERY
            else -> return
        }
        if (checker.isGranted(item)) {
            if (checker.isSpecialAccess(item)) checker.confirmUnlocked()
            nextStep()
            return
        }
        // Back from the unlock guide: open the real switch page now. Otherwise the person said no: skip silently.
        if (attempt == 1) {
            attempt = 2
            openSpecial(item)
        } else if (attempt == 0 && checker.needsRestrictedUnlock(item)) {
            openSpecial(item)
        } else {
            nextStep()
        }
    }

    private fun hint(text: String) {
        if (isAdded) Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show()
    }

    /** Start whatever can now run; anything still missing stays on and shows a small Fix card on the dashboard. */
    private fun startReadyFeatures() {
        val ctx = requireContext().applicationContext
        val checkerNow = PermissionChecker(ctx)
        val on = enabledFlags()
        FeatureFlag.values().filter { it in on && FeatureFlags.isUsable(it, checkerNow::isGranted) }
            .forEach { FeatureController.apply(ctx, it, true) }
    }

    /** First setup ends on the activity picker; later runs go straight to Today. */
    private fun afterSetup() {
        val host = activity as? PhoneInsightsActivity ?: return
        if (InsightsPrefs.get(requireContext().applicationContext).activitiesPicked) host.showRoot() else host.replaceRoot(ActivityPickerFragment())
    }

    private fun finishSetup() {
        if (finished) return
        finished = true
        val ctx = requireContext().applicationContext
        startReadyFeatures()
        InsightsPrefs.get(ctx).onboardingDone = true
        holder.removeAllViews()
        val box = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.dp(24), ui.dp(120), ui.dp(24), ui.dp(24))
        }
        val badge = ui.badge(R.drawable.ic_check_circle_24px, ui.good, 96)
        box.addView(badge)
        box.addView(ui.spacer(Ui.SPACE_3))
        box.addView(ui.text("Sutra is ready", Ui.TITLE, bold = true).apply { gravity = Gravity.CENTER })
        holder.addView(box)
        if (!Motion.reduced(requireContext())) {
            badge.scaleX = 0f
            badge.scaleY = 0f
            badge.animate().scaleX(1f).scaleY(1f).setDuration(SUCCESS_MS).setInterpolator(OvershootInterpolator()).start()
        }
        handler.postDelayed({ afterSetup() }, SUCCESS_HOLD_MS)
    }

    private companion object {
        const val STATE_INDEX = "index"
        const val STATE_ATTEMPT = "attempt"
        const val STATE_AWAITING = "awaiting"
        const val RETURN_DELAY_MS = 350L
        const val SUCCESS_MS = 420L
        const val SUCCESS_HOLD_MS = 1100L
        val RUNTIME_ITEMS = setOf(PermissionItem.LOCATION, PermissionItem.ACTIVITY_RECOGNITION, PermissionItem.NOTIFICATIONS)
    }
}
