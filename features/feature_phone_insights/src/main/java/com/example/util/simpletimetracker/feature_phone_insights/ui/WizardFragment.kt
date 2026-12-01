package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.permissions.BrandChecklists
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import com.google.android.material.progressindicator.LinearProgressIndicator

/**
 * One guided flow: "Allow all" walks through every permission one after another and moves on
 * by itself when you come back from each Android settings page. Android does not allow special
 * permissions in a single popup, so this is the shortest possible path.
 */
class WizardFragment : Fragment() {

    private lateinit var ui: Ui
    private lateinit var checker: PermissionChecker
    private lateinit var prefs: InsightsPrefs
    private lateinit var list: LinearLayout
    private lateinit var progress: LinearProgressIndicator
    private lateinit var stepText: android.widget.TextView
    private lateinit var mainButton: com.google.android.material.button.MaterialButton

    private val handler = Handler(Looper.getMainLooper())
    private val attempted = mutableSetOf<PermissionItem>()
    private var running = false
    private var awaitingReturn = false

    private val items: List<PermissionItem> get() = FeatureFlags.wizardItems(InsightsPrefs.get(requireContext()).gate.enabledFlags())

    private val runtimeLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshUi()
        if (running) advance()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Motion.applyScreenTransitions(this)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        ui = Ui(requireContext())
        checker = PermissionChecker(requireContext())
        prefs = InsightsPrefs.get(requireContext())
        val scroll = ScrollView(requireContext()).apply { clipToPadding = false }
        val column = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(column)
        column.addView(header())
        list = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        column.addView(list)
        val bottom = ui.card(column)
        mainButton = ui.primaryButton("Allow all") { onMainClicked() }
        bottom.addView(mainButton)
        bottom.addView(ui.textButton("Not now") { prefs.wizardAutoShown = true; finish() })
        refreshUi()
        return scroll
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle("Set up")
        refreshUi()
        if (awaitingReturn) {
            awaitingReturn = false
            handler.postDelayed({ if (isAdded && running) advance() }, RETURN_DELAY_MS)
        } else if (arguments?.getBoolean(ARG_AUTO_START) == true) {
            arguments?.remove(ARG_AUTO_START)
            startFlow()
        } else {
            arguments?.getString(ARG_FOCUS)?.let {
                arguments?.remove(ARG_FOCUS)
                requestItem(PermissionItem.valueOf(it))
            }
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroyView()
    }

    private fun header(): View {
        val box = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(24), ui.dp(Ui.SPACE_3 * 2), ui.dp(24), ui.dp(Ui.SPACE_3 * 2))
            background = ui.heroGradient().apply {
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, ui.dp(28).toFloat(), ui.dp(28).toFloat(), ui.dp(28).toFloat(), ui.dp(28).toFloat())
            }
        }
        box.addView(ui.text("Almost ready", Ui.TITLE + 4, bold = true, color = Color.WHITE))
        box.addView(ui.spacer(Ui.SPACE_2))
        box.addView(ui.text("A few quick permissions, one after another. You stay in control and can skip any optional one.", Ui.BODY, color = Color.argb(215, 255, 255, 255)))
        box.addView(ui.spacer(Ui.SPACE_3))
        stepText = ui.text("", Ui.CAPTION, bold = true, color = Color.WHITE)
        box.addView(stepText)
        box.addView(ui.spacer(Ui.SPACE_2))
        progress = LinearProgressIndicator(requireContext()).apply {
            trackThickness = ui.dp(8)
            trackCornerRadius = ui.dp(4)
            setIndicatorColor(Color.WHITE)
            trackColor = Color.argb(70, 255, 255, 255)
            max = items.size
        }
        box.addView(progress)
        return box
    }

    private fun refreshUi() {
        if (!this::list.isInitialized) return
        val done = items.count { checker.isGranted(it) }
        progress.setProgressCompat(done, true)
        stepText.text = "$done of ${items.size} done"
        list.removeAllViews()
        items.forEach { list.addView(itemCard(it)) }
        if (done == items.size) {
            list.addView(brandCard())
            mainButton.text = "Finish"
        } else {
            mainButton.text = if (running) "Continue" else "Allow all"
        }
        ui.staggerIn(list)
    }

    private fun itemCard(item: PermissionItem): View {
        val holder = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        val body = ui.card(holder)
        val granted = checker.isGranted(item)
        val row = LinearLayout(requireContext()).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(ui.badge(iconFor(item), if (granted) ui.good else ui.accent, 48))
        val texts = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(Ui.SPACE_3); marginEnd = ui.dp(Ui.SPACE_2) }
        }
        texts.addView(ui.text(item.title + if (item.required) "" else "  (optional)", Ui.BODY, bold = true))
        texts.addView(ui.spacer(Ui.SPACE_1))
        texts.addView(ui.muted(item.reason, Ui.CAPTION))
        row.addView(texts)
        row.addView(if (granted) ui.icon(R.drawable.ic_check_circle_24px, 28, ui.good).apply { contentDescription = "Allowed" } else ui.textButton("Allow") { requestItem(item) })
        body.addView(row)
        if (!granted && !item.required) body.addView(ui.textButton("Skip this one") { skip(item) })
        return holder.getChildAt(0).also { holder.removeView(it) }
    }

    private fun brandCard(): View {
        val holder = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        val brand = BrandChecklists.forManufacturer(Build.MANUFACTURER)
        val body = ui.card(holder, "Keep it running: ${brand.brandName}", "Phone makers stop background apps to save battery. These quick steps prevent gaps in your day.")
        brand.steps.forEachIndexed { i, step ->
            body.addView(Widgets.labelValueRow(ui, "${i + 1}. $step", ""))
        }
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(ui.textButton("Open phone settings for this app") { openAutostart(brand.autostartTargets) })
        return holder.getChildAt(0).also { holder.removeView(it) }
    }

    private fun iconFor(item: PermissionItem): Int = when (item) {
        PermissionItem.NOTIFICATIONS, PermissionItem.NOTIFICATION_ACCESS -> R.drawable.ic_notifications_24px
        PermissionItem.LOCATION, PermissionItem.BACKGROUND_LOCATION -> R.drawable.ic_place_24px
        PermissionItem.ACTIVITY_RECOGNITION -> R.drawable.ic_directions_walk_24px
        PermissionItem.USAGE_ACCESS -> R.drawable.ic_analytics_24px
        PermissionItem.BATTERY -> R.drawable.ic_battery_full_24px
    }

    // ---- flow ----

    private fun onMainClicked() {
        if (items.all { checker.isGranted(it) }) {
            finish()
            return
        }
        startFlow()
    }

    private fun startFlow() {
        running = true
        attempted.clear()
        advance()
    }

    private fun skip(item: PermissionItem) {
        prefs.wizardSkipped = prefs.wizardSkipped + item.name
        refreshUi()
    }

    private fun nextTarget(): PermissionItem? {
        val skipped = prefs.wizardSkipped
        return items.firstOrNull {
            !checker.isGranted(it) && it !in attempted && it.name !in skipped &&
                (it != PermissionItem.BACKGROUND_LOCATION || checker.isGranted(PermissionItem.LOCATION))
        }
    }

    private fun advance() {
        val target = nextTarget()
        if (target == null) {
            running = false
            refreshUi()
            return
        }
        requestItem(target)
    }

    private fun requestItem(item: PermissionItem) {
        attempted += item
        when (item) {
            PermissionItem.NOTIFICATIONS, PermissionItem.LOCATION, PermissionItem.ACTIVITY_RECOGNITION -> requestRuntime(item)
            PermissionItem.BACKGROUND_LOCATION -> if (!checker.isGranted(PermissionItem.LOCATION)) {
                // Android 11+ rejects background location asked together with foreground location.
                requestRuntime(PermissionItem.LOCATION)
            } else explain(
                "Location all the time",
                "On the next page choose Permissions > Location > \"Allow all the time\". This lets Places keep working when the app is closed.",
            ) { openSettings(PermissionItem.BACKGROUND_LOCATION) }
            PermissionItem.USAGE_ACCESS -> explain(
                "Usage access",
                "The next page may show a list of apps. Find \"${getString(R.string.pi_app_name)}\", tap it and switch \"Allow usage access\" on. Then come back, we continue by ourselves.",
            ) { openSettings(item) }
            PermissionItem.BATTERY -> openSettings(item)
            PermissionItem.NOTIFICATION_ACCESS -> explain(
                "Notification counts",
                "Open the next page and switch \"${getString(R.string.pi_app_name)}\" on. If the switch is greyed out: open App info, tap the three dots at the top right, choose \"Allow restricted settings\", then try again. Only the app name and time are kept, never the message.",
            ) { openSettings(item) }
        }
    }

    private fun requestRuntime(item: PermissionItem) {
        // Ask for every missing runtime permission in a single system request.
        val all = checker.runtimePermissionsToRequest().filter { p -> items.any { it.matches(p) } }
        attempted += listOf(PermissionItem.NOTIFICATIONS, PermissionItem.LOCATION, PermissionItem.ACTIVITY_RECOGNITION)
        if (all.isEmpty()) {
            if (running) advance()
            return
        }
        runtimeLauncher.launch(all.toTypedArray())
    }

    private fun PermissionItem.matches(permission: String): Boolean = when (this) {
        PermissionItem.NOTIFICATIONS -> permission == android.Manifest.permission.POST_NOTIFICATIONS
        PermissionItem.LOCATION -> permission.contains("LOCATION")
        PermissionItem.ACTIVITY_RECOGNITION -> permission == android.Manifest.permission.ACTIVITY_RECOGNITION
        else -> false
    }

    private fun explain(title: String, message: String, onGo: () -> Unit) {
        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Open settings") { _, _ -> onGo() }
            .setNegativeButton("Skip") { _, _ -> if (running) advance() }
            .setCancelable(false)
            .show()
    }

    /** Opens the best available settings page; never throws, whatever the phone maker removed. */
    private fun openSettings(item: PermissionItem) {
        val chain = checker.settingsChain(item)
        awaitingReturn = startFirstThatWorks(chain, checker.fallbackHint(item))
    }

    private fun openAppDetails() {
        awaitingReturn = startFirstThatWorks(listOf(checker.appDetailsIntent()), "Open Permissions for this app.")
    }

    private fun startFirstThatWorks(chain: List<Intent>, hint: String): Boolean {
        chain.forEachIndexed { index, intent ->
            try {
                startActivity(intent)
                if (index > 0) toast(hint)
                return true
            } catch (e: ActivityNotFoundException) {
                // Page missing on this phone: try the next one.
            } catch (e: SecurityException) {
                // Phone maker blocks this page: try the next one.
            } catch (e: RuntimeException) {
                // Some builds throw other errors for protected pages.
            }
        }
        toast("Could not open the settings page. Open Settings, Apps, this app, and allow it there.")
        return false
    }

    private fun toast(text: String) {
        if (isAdded) android.widget.Toast.makeText(requireContext(), text, android.widget.Toast.LENGTH_LONG).show()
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
        openAppDetails()
    }

    private fun finish() {
        (activity as? PhoneInsightsActivity)?.showRoot()
    }

    companion object {
        private const val ARG_FOCUS = "focus"
        private const val ARG_AUTO_START = "auto_start"
        private const val RETURN_DELAY_MS = 350L

        /** Opens the wizard already walking through every missing permission in order. */
        fun autoStart() = WizardFragment().apply {
            arguments = Bundle().apply { putBoolean(ARG_AUTO_START, true) }
        }

        fun focusOn(item: PermissionItem) = WizardFragment().apply {
            arguments = Bundle().apply { putString(ARG_FOCUS, item.name) }
        }
    }
}
