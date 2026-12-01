package com.example.util.simpletimetracker.feature_phone_insights.location

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity

/**
 * After a restart or an app update the tracking service is gone. Android does not let a location service start
 * from the background, so this only posts a "Resume Places" note; tapping it opens the app, which restarts Places.
 */
class PlacesResumeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val prefs = InsightsPrefs.get(context)
        if (!prefs.placesEnabled || !prefs.hasConsent || prefs.isPaused) return
        if (!PermissionChecker(context).isGranted(PermissionItem.LOCATION)) return
        PlacesResumeNotification.post(context)
    }
}

object PlacesResumeNotification {

    private const val CHANNEL_ID = "phone_insights_places_resume"
    private const val NOTIFICATION_ID = 7422

    fun post(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Places paused", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(
            context, 0, PhoneInsightsActivity.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_location_on_24px)
            .setContentTitle("Places is paused")
            .setContentText("Tap to resume Places tracking.")
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}
