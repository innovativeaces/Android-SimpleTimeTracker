package com.example.util.simpletimetracker.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.viewpager2.widget.ViewPager2
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.fragment.NavHostFragment
import com.example.util.simpletimetracker.core.utils.SHORTCUT_NAVIGATION_KEY
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import androidx.activity.viewModels
import com.example.util.simpletimetracker.R
import com.example.util.simpletimetracker.core.base.BaseActivity
import com.example.util.simpletimetracker.core.manager.ThemeManager
import com.example.util.simpletimetracker.core.provider.ContextProvider
import com.example.util.simpletimetracker.feature_views.extension.visible
import com.example.util.simpletimetracker.navigation.Router
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.example.util.simpletimetracker.databinding.MainActivityBinding as Binding

@AndroidEntryPoint
class MainActivity : BaseActivity<Binding>() {

    override val inflater: (LayoutInflater) -> Binding = Binding::inflate

    @Inject
    override lateinit var themeManager: ThemeManager

    @Inject
    override lateinit var contextProvider: ContextProvider

    @Inject
    lateinit var router: Router

    private val viewModel: MainActivityViewModel by viewModels()

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openSutraFirstIfWanted()
    }

    /** A normal launch from the home screen lands on the Sutra dashboard; widgets and shortcuts go straight to timers. */
    private fun openSutraFirstIfWanted() {
        val launchedFromHome = intent.action == android.content.Intent.ACTION_MAIN &&
            intent.hasCategory(android.content.Intent.CATEGORY_LAUNCHER)
        if (!launchedFromHome || intent.extras?.containsKey(SHORTCUT_NAVIGATION_KEY) == true) return
        if (InsightsPrefs.get(this).openSutraFirst) startActivity(PhoneInsightsActivity.intent(this))
    }

    override fun onResume() {
        super.onResume()
        router.bind(this)
        viewModel.onVisible()
    }

    override fun initUi() {
        router.bind(this)
        router.onCreate(this)
        addInsightsEntry()
    }

    /** Sutra phone insights entry, shown only on the main screen. */
    private fun addInsightsEntry() {
        val margin = (FAB_MARGIN_DP * resources.displayMetrics.density).toInt()
        val fab = ExtendedFloatingActionButton(this).apply {
            text = "Dashboard"
            setIconResource(com.example.util.simpletimetracker.feature_phone_insights.R.drawable.ic_insights_sutra)
            iconTint = null
            contentDescription = "Open the Sutra dashboard"
            backgroundTintList = ColorStateList.valueOf(Color.parseColor(FAB_COLOR))
            setTextColor(Color.WHITE)
            elevation = FAB_ELEVATION
            setOnClickListener { startActivity(PhoneInsightsActivity.intent(this@MainActivity)) }
            visibility = android.view.View.GONE
        }
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START,
        ).apply { setMargins(margin, margin, margin, margin) }
        binding.root.addView(fab, params)
        // Keep the button clear of the status/navigation bars and gesture area on every device.
        ViewCompat.setOnApplyWindowInsetsListener(fab) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            (view.layoutParams as FrameLayout.LayoutParams).setMargins(
                margin + bars.left, margin, margin, margin + bars.bottom,
            )
            view.requestLayout()
            insets
        }
        val host = supportFragmentManager.findFragmentById(R.id.container) as? NavHostFragment ?: return
        host.navController.addOnDestinationChangedListener { _, destination, _ ->
            if (destination.id == R.id.mainFragment) {
                bindFabToRunningTab(fab, host)
            } else {
                fab.visibility = android.view.View.GONE
            }
        }
    }

    /**
     * The button would cover the date selector and bottom tabs on Records and Statistics, so it is only shown on
     * the first (Running records) tab. The pager is not ready yet when the destination changes, so look for it
     * a bounded number of times instead of watching the whole view tree.
     */
    private fun bindFabToRunningTab(fab: View, host: NavHostFragment, attempt: Int = 0) {
        val pager = findPager(host.childFragmentManager.primaryNavigationFragment?.view)
        if (pager == null) {
            fab.visibility = View.GONE
            if (attempt < FAB_BIND_MAX_ATTEMPTS) fab.postDelayed({ bindFabToRunningTab(fab, host, attempt + 1) }, FAB_BIND_RETRY_MS)
            return
        }
        fab.visibility = if (pager.currentItem == RUNNING_TAB_POSITION) View.VISIBLE else View.GONE
        if (boundPager === pager) return
        boundPager = pager
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                fab.visibility = if (position == RUNNING_TAB_POSITION) View.VISIBLE else View.GONE
            }
        })
    }

    private fun findPager(view: View?): ViewPager2? {
        if (view is ViewPager2) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) findPager(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    private var boundPager: ViewPager2? = null

    private companion object {
        const val FAB_MARGIN_DP = 16
        const val FAB_ELEVATION = 4f
        const val FAB_COLOR = "#07162B"
        const val RUNNING_TAB_POSITION = 0
        const val FAB_BIND_MAX_ATTEMPTS = 20
        const val FAB_BIND_RETRY_MS = 100L
    }

    override fun initViewModel() = with(viewModel) {
        progressVisibility.observe { binding.mainProgress.visible = it }
    }
}
