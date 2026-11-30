package com.example.util.simpletimetracker.feature_phone_insights.collector

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.data.NotificationEntity
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Counts notifications per app. Only the package name and the time are saved:
 * the title, text and extras of a notification are never read.
 */
class InsightsNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        val prefs = InsightsPrefs.get(applicationContext)
        if (prefs.isPaused || !prefs.hasConsent) return
        if (!prefs.gate.isEnabled(FeatureFlag.NOTIFICATION_COUNTS)) return
        if (item.packageName == packageName || item.isOngoing) return
        val packageName = item.packageName
        val time = item.postTime
        scope.launch {
            prefs.gate.guard(FeatureFlag.NOTIFICATION_COUNTS) {
                InsightsGraph.database(applicationContext).usageDao()
                    .insertNotification(NotificationEntity(packageName = packageName, timeMs = time))
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
