package com.example.util.simpletimetracker.ui

import android.view.LayoutInflater
import com.example.util.simpletimetracker.core.utils.SHORTCUT_NAVIGATION_KEY
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity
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
    }

    override fun initViewModel() = with(viewModel) {
        progressVisibility.observe { binding.mainProgress.visible = it }
    }
}
