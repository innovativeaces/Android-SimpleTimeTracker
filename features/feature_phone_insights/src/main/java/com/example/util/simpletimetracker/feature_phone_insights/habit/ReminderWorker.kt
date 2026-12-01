package com.example.util.simpletimetracker.feature_phone_insights.habit

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.DiskAccess
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * One nudge a day, at a time the user picks, to preview and share the day report.
 * It stays silent once today's report has been shared, so it never nags.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!InsightsPrefs.get(ctx).reminderEnabled) return Result.success()
        val prefs = InsightsPrefs.get(ctx)
        val today = IndiaTime.startOfDay(System.currentTimeMillis())
        // Silent once today's report has been shared, and when Sutra is not recording at all.
        if (prefs.lastSharedDayStartMs == today || !prefs.hasConsent) return Result.success()
        notify(ctx)
        return Result.success()
    }

    private fun notify(ctx: Context) {
        if (!canNotify(ctx)) return
        val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Report reminder", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = Intent(ctx, PhoneInsightsActivity::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val body = "Your day is recorded. Open Sutra to preview it and share it on WhatsApp."
        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications_24px)
            .setContentTitle("Your Sutra report is ready")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(PendingIntent.getActivity(ctx, 0, open, flags))
            .build()
        NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, notification)
    }

    private fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    companion object {
        private const val UNIQUE_NAME = "sutra_daily_reminder"
        private const val CHANNEL_ID = "sutra_daily_reminder"
        private const val NOTIFICATION_ID = 7301

        /** Schedules (or cancels) the daily reminder. [restart] re-times it after the user changed the hour or switch. */
        fun sync(context: Context, restart: Boolean = false) {
            val appContext = context.applicationContext
            val prefs = InsightsPrefs.get(appContext)
            val manager = DiskAccess.allowSmallWrite { WorkManager.getInstance(appContext) }
            if (!prefs.reminderEnabled) {
                manager.cancelUniqueWork(UNIQUE_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(
                    delayUntilHour(prefs.reminderHour, LocalDateTime.now(IndiaTime.ZONE), prefs.reminderMinute).toMillis(),
                    TimeUnit.MILLISECONDS,
                )
                .build()
            manager.enqueueUniquePeriodicWork(UNIQUE_NAME, if (restart) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP, request)
        }

        internal fun delayUntilHour(hour: Int, now: LocalDateTime, minute: Int = 0): Duration {
            var next = now.toLocalDate().atTime(hour, minute)
            if (!next.isAfter(now)) next = next.plusDays(1)
            return Duration.between(now, next)
        }
    }
}
