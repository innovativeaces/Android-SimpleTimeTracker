package com.example.util.simpletimetracker.feature_phone_insights.collector

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.util.simpletimetracker.feature_phone_insights.data.AppMetaEntity
import com.example.util.simpletimetracker.feature_phone_insights.data.AppSessionEntity
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.data.ScreenEventEntity
import com.example.util.simpletimetracker.feature_phone_insights.domain.RawEvent
import com.example.util.simpletimetracker.feature_phone_insights.domain.RawEventType
import com.example.util.simpletimetracker.feature_phone_insights.domain.SessionBuilder
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads new usage events since the last checkpoint and saves sessions to the insights database. */
class UsageCollector(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = InsightsPrefs.get(appContext)
    private val db = InsightsGraph.database(appContext)
    private val reader = UsageEventReader(appContext)

    /** Returns true when new data was read. */
    suspend fun collect(nowMs: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
        if (prefs.isPaused || !prefs.hasConsent) return@withContext false
        if (!PermissionChecker(appContext).hasUsageAccess()) return@withContext false

        val checkpoint = prefs.usageCheckpointMs
        val from = if (checkpoint > 0L) checkpoint else maxOf(nowMs - FIRST_RUN_LOOKBACK_MS, prefs.dataSinceMs)
        // Null while the phone is locked or access is missing: keep the checkpoint and retry later.
        val events = reader.read(from, nowMs) ?: return@withContext false

        val built = SessionBuilder.build(events, nowMs)
        val sessions = (built.closed + built.open).map { AppSessionEntity(packageName = it.packageName, startMs = it.startMs, endMs = it.endMs) }
        db.usageDao().upsertSessions(sessions)
        db.usageDao().insertScreenEvents(events.filter(::isScreenEvent).map { ScreenEventEntity(timeMs = it.timeMs, type = it.type.name) })
        saveNewAppMeta(sessions.map { it.packageName }.toSet())

        prefs.usageCheckpointMs = built.nextCheckpoint(from, nowMs)
        prefs.lastCollectMs = nowMs
        true
    }

    private fun isScreenEvent(e: RawEvent): Boolean {
        return e.type == RawEventType.SCREEN_ON || e.type == RawEventType.SCREEN_OFF ||
            e.type == RawEventType.UNLOCK || e.type == RawEventType.SHUTDOWN
    }

    private suspend fun saveNewAppMeta(packages: Set<String>) {
        val known = db.usageDao().allMeta().map { it.packageName }.toSet()
        val fresh = (packages - known).mapNotNull(::readMeta)
        if (fresh.isNotEmpty()) db.usageDao().upsertMeta(fresh)
    }

    private fun readMeta(packageName: String): AppMetaEntity? {
        val pm = appContext.packageManager
        return try {
            val info = pm.getApplicationInfo(packageName, 0)
            val category = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) info.category else -1
            AppMetaEntity(packageName, pm.getApplicationLabel(info).toString(), category)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    private companion object {
        const val FIRST_RUN_LOOKBACK_MS = 30L * 24 * 3_600_000
    }
}
