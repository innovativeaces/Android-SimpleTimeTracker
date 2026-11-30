package com.example.util.simpletimetracker.feature_phone_insights

import android.content.Context
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.location.PlaceTrackingService
import com.example.util.simpletimetracker.feature_phone_insights.motion.ActivityRecognitionRegistrar

/** Starts or stops the background pieces of a feature when its switch changes. */
object FeatureController {

    fun apply(context: Context, flag: FeatureFlag, enabled: Boolean) {
        when (flag) {
            FeatureFlag.PLACES -> if (enabled) PlaceTrackingService.ensureRunning(context) else PlaceTrackingService.stop(context)
            FeatureFlag.ACTIVITY ->
                if (enabled) ActivityRecognitionRegistrar.register(context) else ActivityRecognitionRegistrar.unregister(context)
            else -> Unit
        }
    }
}
