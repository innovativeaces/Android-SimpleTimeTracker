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
import com.example.util.simpletimetracker.feature_phone_insights.domain.RecapText
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportLoader
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * One recap a day, after the report reminder (9:00 PM when the reminder is off): today's phone time,
 * top apps and focus stretches, plus a weekly comparison on Mondays. Built from stored numbers on the phone.
 * It never asks for a permission: without notification permission (or consent) it quietly does nothing.
 */
class RecapWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        postNow(applicationContext)
        return Result.success()
    }

    companion object {
        const val NOTIFICATION_ID = 7302

        /** Builds and posts today's recap. False (and nothing posted) when it is off, there is no consent or no notification permission. */
        suspend fun postNow(ctx: Context): Boolean {
            val prefs = InsightsPrefs.get(ctx)
            if (!prefs.recapEnabled || !prefs.hasConsent || !canNotify(ctx)) return false
            val body = runCatching { buildBody(ctx) }.getOrNull() ?: return false
            notify(ctx, body)
            return true
        }

        private suspend fun buildBody(ctx: Context): String {
            val now = System.currentTimeMillis()
            val report = ReportLoader.load(ctx, ReportLoader.windowFor(now, now), now)
            val isMonday = IndiaTime.toLocalDate(now).dayOfWeek == DayOfWeek.MONDAY
            var thisWeek = 0L
            var lastWeek = 0L
            if (isMonday) {
                val totals = ReportLoader.history(ctx, now, days = WEEK_DAYS * 2).dayTotals
                thisWeek = totals.takeLast(WEEK_DAYS).sum()
                lastWeek = totals.dropLast(WEEK_DAYS).sum()
            }
            return RecapText.body(
                screenMs = report.screenMs,
                topApps = report.apps.map { it.name },
                focusStretches = report.focus.stretches,
                isMonday = isMonday,
                thisWeekMs = thisWeek,
                lastWeekMs = lastWeek,
            )
        }

        private fun notify(ctx: Context, body: String) {
            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Daily recap", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val open = Intent(ctx, PhoneInsightsActivity::class.java)
                .putExtra(PhoneInsightsActivity.EXTRA_OPEN_REPORT, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            // The numbers are private: the lock screen only shows that a recap is ready.
            val publicVersion = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notifications_24px)
                .setContentTitle(RecapText.LOCK_SCREEN_TITLE)
                .build()
            val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notifications_24px)
                .setContentTitle(RecapText.TITLE)
                .setContentText(body.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(PendingIntent.getActivity(ctx, REQUEST_CODE, open, flags))
                .build()
            runCatching { NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, notification) }
        }

        private fun canNotify(ctx: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }

        private const val UNIQUE_NAME = "sutra_daily_recap"
        private const val CHANNEL_ID = "sutra_daily_recap"
        private const val REQUEST_CODE = 7302
        private const val WEEK_DAYS = 7

        /** Schedules (or cancels) the daily recap. [restart] re-times it after the switch or the reminder time changed. */
        fun sync(context: Context, restart: Boolean = false) {
            val appContext = context.applicationContext
            val prefs = InsightsPrefs.get(appContext)
            val manager = DiskAccess.allowSmallWrite { WorkManager.getInstance(appContext) }
            if (!prefs.recapEnabled) {
                manager.cancelUniqueWork(UNIQUE_NAME)
                return
            }
            val (hour, minute) = RecapText.recapTime(prefs.reminderEnabled, prefs.reminderHour, prefs.reminderMinute)
            val delay = ReminderWorker.delayUntilHour(hour, LocalDateTime.now(IndiaTime.ZONE), minute)
            val request = PeriodicWorkRequestBuilder<RecapWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
                .build()
            val policy = if (restart) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP
            manager.enqueueUniquePeriodicWork(UNIQUE_NAME, policy, request)
        }
    }
}
