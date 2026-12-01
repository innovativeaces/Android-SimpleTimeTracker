package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import android.view.View
import com.google.android.material.transition.MaterialContainerTransform
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.collector.CollectWorker
import com.example.util.simpletimetracker.feature_phone_insights.collector.InsightsCollection
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.habit.RecapWorker
import com.example.util.simpletimetracker.feature_phone_insights.habit.ReminderWorker
import com.example.util.simpletimetracker.feature_phone_insights.location.PlaceTrackingService
import com.google.android.material.appbar.MaterialToolbar
import kotlinx.coroutines.launch

/** Single-activity host for every Phone Insights ("Sutra") screen. */
class PhoneInsightsActivity : AppCompatActivity() {

    private lateinit var toolbar: MaterialToolbar
    private lateinit var navBar: SutraNavBar

    override fun attachBaseContext(newBase: Context?) {
        // AppCompat reads its stored per-app language file here on Android below 13; that is a known, tiny read.
        com.example.util.simpletimetracker.feature_phone_insights.data.DiskAccess.allowSmallRead {
            com.example.util.simpletimetracker.feature_phone_insights.data.DiskAccess.allowSmallWrite { super.attachBaseContext(newBase) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (isDarkTheme(this)) R.style.AppThemeDark else R.style.AppTheme)
        com.example.util.simpletimetracker.feature_phone_insights.data.DiskAccess.allowSmallRead { super.onCreate(savedInstanceState) }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.pi_activity)
        val root = findViewById<android.view.View>(R.id.piRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        WindowCompat.getInsetsController(window, root).apply {
            isAppearanceLightStatusBars = !isDarkTheme(this@PhoneInsightsActivity)
            isAppearanceLightNavigationBars = !isDarkTheme(this@PhoneInsightsActivity)
        }
        toolbar = findViewById(R.id.piToolbar)
        Ui(this).backgroundColor.let { bg ->
            root.setBackgroundColor(bg)
            toolbar.setBackgroundColor(bg)
        }
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        supportFragmentManager.addOnBackStackChangedListener { updateBackIcon() }
        navBar = SutraNavBar(this, onToday = ::goToday, onTimers = ::openTimers, onReport = ::goReport, onSettings = ::goSettings)
        (root as android.view.ViewGroup).addView(navBar.view)
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentResumed(fm: androidx.fragment.app.FragmentManager, f: Fragment) = updateNavBar(f)
            },
            false,
        )
        if (savedInstanceState == null) showRoot()
    }

    /** A tap on the daily recap while Sutra is already open lands on the Report tab (Today). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_REPORT, false) && InsightsPrefs.get(this).hasConsent) {
            replaceRoot(ReportTabFragment())
        }
    }

    override fun onResume() {
        super.onResume()
        val appContext = applicationContext
        // Everything below touches disk, the database or system services, so none of it runs on the main thread.
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (!InsightsPrefs.get(appContext).hasConsent) return@launch
            CollectWorker.schedule(appContext)
            // A feature starts by itself as soon as its permission is present. Never asks, never shows a page.
            val checker = com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker(appContext)
            val gate = InsightsPrefs.get(appContext).gate
            com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag.values()
                .filter { gate.isEnabled(it) && FeatureFlags.isUsable(it, checker::isGranted) }
                .forEach { runCatching { com.example.util.simpletimetracker.feature_phone_insights.FeatureController.apply(appContext, it, true) } }
            // Runs on app open too, so numbers are fresh without waiting for the 15 minute job.
            runCatching { InsightsCollection.runAll(appContext) }
            PlaceTrackingService.ensureRunning(appContext)
        }
        // Keeps the daily reminder in step with the saved choice (needs no consent).
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { ReminderWorker.sync(appContext) }
            runCatching { RecapWorker.sync(appContext) }
        }
    }

    fun showRoot() {
        supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val prefs = InsightsPrefs.get(this)
        val first: Fragment = when {
            !prefs.onboardingDone -> OnboardingFragment()
            prefs.hasConsent && intent?.getBooleanExtra(EXTRA_OPEN_REPORT, false) == true -> ReportTabFragment()
            prefs.hasConsent -> TodayFragment()
            else -> ConsentFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.piContainer, first)
            .commit()
    }

    /** Swaps the whole screen without adding to the back stack (consent to setup to home). */
    fun replaceRoot(fragment: Fragment) {
        supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.piContainer, fragment)
            .commit()
    }

    /** Opens one permission page. Pages of one feature stack under a shared name so [closeSteps] removes them together. */
    fun openStep(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.piContainer, fragment)
            .addToBackStack(STEP_STACK)
            .commit()
    }

    /** Leaves every permission page and returns to the screen that opened the first one. */
    fun closeSteps() {
        supportFragmentManager.popBackStack(STEP_STACK, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
    }

    /** Opens [fragment]. With a [sharedView], the view grows into the new screen (container transform). */
    fun open(fragment: Fragment, sharedView: View? = null) {
        val tx = supportFragmentManager.beginTransaction().setReorderingAllowed(true)
        if (sharedView != null && !Motion.reduced(this)) {
            sharedView.transitionName = ScreenFragment.SHARED_CONTAINER
            fragment.sharedElementEnterTransition = containerTransform()
            fragment.sharedElementReturnTransition = containerTransform()
            tx.addSharedElement(sharedView, ScreenFragment.SHARED_CONTAINER)
        }
        tx.replace(R.id.piContainer, fragment).addToBackStack(null).commit()
    }

    private fun containerTransform() = MaterialContainerTransform().apply {
        drawingViewId = R.id.piContainer
        scrimColor = android.graphics.Color.TRANSPARENT
        setAllContainerColors(Ui(this@PhoneInsightsActivity).cardColor)
        duration = TRANSFORM_MS
    }

    /** Brings the time tracker (timers) to the front. It always sits underneath this screen. */
    fun openTimers() {
        // The launcher entry of this app is the timers screen. Its action and category are dropped so the
        // timers screen does not treat this as a fresh home-screen launch and bounce back here.
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        val intent = Intent(launch).apply {
            action = null
            removeCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
        finish()
    }

    fun setScreenTitle(title: String) {
        toolbar.title = title
        updateBackIcon()
    }

    /** The bottom bar only shows on the four top-level tabs (Timers is a different screen). */
    private fun updateNavBar(current: Fragment) {
        when (current) {
            is TodayFragment -> navBar.show(SutraNavBar.TODAY)
            is ReportTabFragment -> navBar.show(SutraNavBar.REPORT)
            is SettingsFragment -> navBar.show(SutraNavBar.SETTINGS)
            is ScreenFragment<*>, is ReadyFragment, is ActivityPickerFragment, is SetupChainFragment, is OnboardingFragment, is ConsentFragment, is PermissionStepFragment, is PermissionListFragment, is ExpressIntroFragment, is ExpressSummaryFragment -> navBar.hide()
            else -> Unit
        }
    }

    private fun goToday() {
        if (supportFragmentManager.findFragmentById(R.id.piContainer) !is TodayFragment) showRoot()
    }

    private fun goReport() {
        if (supportFragmentManager.findFragmentById(R.id.piContainer) !is ReportTabFragment) replaceRoot(ReportTabFragment())
    }

    private fun goSettings() {
        if (supportFragmentManager.findFragmentById(R.id.piContainer) !is SettingsFragment) replaceRoot(SettingsFragment())
    }

    private fun updateBackIcon() {
        val canGoBack = supportFragmentManager.backStackEntryCount > 0
        toolbar.navigationIcon = if (canGoBack) {
            androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_arrow_back_24px)?.mutate()?.apply {
                setTint(Ui(this@PhoneInsightsActivity).textPrimary)
            }
        } else {
            null
        }
        toolbar.navigationContentDescription = if (canGoBack) "Back" else null
    }

    companion object {
        /** Set by the daily recap notification: open on the Report tab, Today. */
        const val EXTRA_OPEN_REPORT = "sutra_open_report"
        private const val TRANSFORM_MS = 350L
        private const val STEP_STACK = "permission_steps"
        private const val STT_PREFS = "prefs_simple_time_tracker"
        private const val STT_KEY_DARK_MODE = "darkMode2"
        private const val DARK_ENABLED = 1
        private const val DARK_DISABLED = 2

        fun intent(context: Context): Intent = Intent(context, PhoneInsightsActivity::class.java)

        /** Follows the Simple Time Tracker dark-mode setting (system / on / off). */
        fun isDarkTheme(context: Context): Boolean {
            val stored = com.example.util.simpletimetracker.feature_phone_insights.data.DiskAccess.allowSmallRead {
                context.getSharedPreferences(STT_PREFS, Context.MODE_PRIVATE).getInt(STT_KEY_DARK_MODE, 0)
            }
            return when (stored) {
                DARK_ENABLED -> true
                DARK_DISABLED -> false
                else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            }
        }
    }
}
