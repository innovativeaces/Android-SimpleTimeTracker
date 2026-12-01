package com.example.util.simpletimetracker.sutra

import android.app.Activity
import com.example.util.simpletimetracker.core.launcher.SutraLauncher
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity
import javax.inject.Inject

class SutraLauncherImpl @Inject constructor() : SutraLauncher {

    override fun iconRes(): Int = R.drawable.ic_insights_sutra

    override fun open(activity: Activity) {
        activity.startActivity(PhoneInsightsActivity.intent(activity))
    }
}
