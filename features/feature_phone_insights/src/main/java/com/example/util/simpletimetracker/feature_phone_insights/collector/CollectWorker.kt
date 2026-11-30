package com.example.util.simpletimetracker.feature_phone_insights.collector

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.location.PlaceTrackingService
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
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_NAME)
        }
    }
}

object InsightsCollection {

    private const val DAY_MS = 24L * 3_600_000

    suspend fun runAll(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val prefs = InsightsPrefs.get(context)
        if (prefs.isPaused || !prefs.hasConsent) return
        UsageCollector(context).collect(nowMs)
        if (FeatureFlags.HEAVY_FEATURES) {
            NetworkUsageCollector(context).collect(nowMs)
            StepRecorder(context).recordOnce(nowMs)
        }
        InsightsGraph.repository(context).purgeOlderThan(nowMs - prefs.retentionDays * DAY_MS)
        if (FeatureFlags.HEAVY_FEATURES && prefs.placesEnabled) PlaceTrackingService.ensureRunning(context)
    }
}
