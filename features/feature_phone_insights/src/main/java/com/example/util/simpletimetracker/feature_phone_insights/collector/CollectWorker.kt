package com.example.util.simpletimetracker.feature_phone_insights.collector

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.util.simpletimetracker.feature_phone_insights.FeatureController
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.domain.Retention
import com.example.util.simpletimetracker.feature_phone_insights.data.DiskAccess
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import java.util.concurrent.TimeUnit

/** Runs every ~15 minutes and on app open: collects usage, data, steps and applies retention. */
class CollectWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            InsightsCollection.runAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            // Not fatal: the next run re-reads from the same checkpoint.
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "phone_insights_collect"
        private const val INTERVAL_MINUTES = 15L

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CollectWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES).build()
            DiskAccess.allowSmallWrite {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }

        fun cancel(context: Context) {
            DiskAccess.allowSmallWrite {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_NAME)
            }
        }
    }
}

object InsightsCollection {

    suspend fun runAll(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val prefs = InsightsPrefs.get(context)
        if (prefs.isPaused || !prefs.hasConsent) return
        UsageCollector(context).collect(nowMs)
        // Each heavy feature is guarded: if one keeps failing it switches itself off and the rest keeps running.
        val gate = prefs.gate
        gate.guard(FeatureFlag.DATA_USAGE) { NetworkUsageCollector(context).collect(nowMs) }
        gate.guard(FeatureFlag.STEPS) { StepRecorder(context).recordOnce(nowMs) }
        gate.guardSync(FeatureFlag.ACTIVITY) { FeatureController.apply(context, FeatureFlag.ACTIVITY, true) }
        val cutoff = Retention.cutoffMs(nowMs, prefs.retentionDays)
        InsightsGraph.repository(context).purgeOlderThan(cutoff)
        prefs.prunePauseLog(cutoff)
        // Retention covers the manual timer records too, not only the phone data.
        com.example.util.simpletimetracker.feature_phone_insights.habit.HabitBridge.purgeTimerRecordsBefore(cutoff)
        runCatching { com.example.util.simpletimetracker.feature_phone_insights.ui.SutraTodayWidget.refresh(context) }
        // Places is never started from here: this also runs in a background worker, where Android 12+ refuses
        // to start a location foreground service. It starts from the screen (PhoneInsightsActivity) or a user tap.
    }
}
