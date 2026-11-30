package com.example.util.simpletimetracker.feature_phone_insights.motion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.util.simpletimetracker.feature_phone_insights.data.ActivityEventEntity
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.domain.MotionType
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ActivityTransitionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = InsightsPrefs.get(context)
        if (!prefs.hasConsent || prefs.isPaused || !prefs.gate.isEnabled(FeatureFlag.ACTIVITY)) return
        if (!ActivityTransitionResult.hasResult(intent)) return
        val result = ActivityTransitionResult.extractResult(intent) ?: return
        val appContext = context.applicationContext
        val pending = goAsync()
        val nowMs = System.currentTimeMillis()
        val nowElapsedNs = SystemClock.elapsedRealtimeNanos()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = InsightsGraph.database(appContext).placesDao()
                result.transitionEvents
                    .filter { it.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER }
                    .forEach {
                        val ageMs = (nowElapsedNs - it.elapsedRealTimeNanos) / NANOS_PER_MS
                        dao.insertActivityEvent(ActivityEventEntity(timeMs = nowMs - ageMs, motion = toMotion(it.activityType).name))
                    }
            } catch (e: Exception) {
                // A broken receiver must not crash the app; repeated failures switch the feature off.
                prefs.gate.recordFailure(FeatureFlag.ACTIVITY)
            } finally {
                pending.finish()
            }
        }
    }

    private fun toMotion(type: Int): MotionType = when (type) {
        DetectedActivity.STILL -> MotionType.STILL
        DetectedActivity.WALKING -> MotionType.WALKING
        DetectedActivity.RUNNING -> MotionType.RUNNING
        DetectedActivity.ON_BICYCLE -> MotionType.CYCLING
        DetectedActivity.IN_VEHICLE -> MotionType.VEHICLE
        else -> MotionType.UNKNOWN
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
    }
}
