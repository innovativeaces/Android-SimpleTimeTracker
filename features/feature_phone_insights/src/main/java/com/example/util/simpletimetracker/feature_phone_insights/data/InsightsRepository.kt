package com.example.util.simpletimetracker.feature_phone_insights.data

import android.content.Context
import com.example.util.simpletimetracker.feature_phone_insights.domain.ActivityEvent
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppFilter
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppSession
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppUsage
import com.example.util.simpletimetracker.feature_phone_insights.domain.DataUsageRow
import com.example.util.simpletimetracker.feature_phone_insights.domain.Fix
import com.example.util.simpletimetracker.feature_phone_insights.domain.MotionType
import com.example.util.simpletimetracker.feature_phone_insights.domain.RawEvent
import com.example.util.simpletimetracker.feature_phone_insights.domain.RawEventType
import com.example.util.simpletimetracker.feature_phone_insights.domain.SavedPlace
import com.example.util.simpletimetracker.feature_phone_insights.domain.ScreenStats
import com.example.util.simpletimetracker.feature_phone_insights.domain.ScreenStatsCalculator
import com.example.util.simpletimetracker.feature_phone_insights.domain.UsageAggregator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

data class UsageSnapshot(
    val fromMs: Long,
    val toMs: Long,
    val sessions: List<AppSession>,
    val screenEvents: List<RawEvent>,
    val apps: List<AppUsage>,
    val screen: ScreenStats,
)

class InsightsRepository(
    private val db: InsightsDatabase,
    private val ignoredPackages: () -> Set<String> = { emptySet() },
    private val launchablePackages: () -> Set<String> = { emptySet() },
) {

    private val usage get() = db.usageDao()
    private val places get() = db.placesDao()

    suspend fun sessions(fromMs: Long, toMs: Long): List<AppSession> = withContext(Dispatchers.IO) {
        // Home screen, system UI, keyboards and Sutra are not something the person used.
        val extra = ignoredPackages()
        val launchable = launchablePackages()
        usage.sessionsIn(fromMs, toMs).map { AppSession(it.packageName, it.startMs, it.endMs) }
            .filterNot { AppFilter.isIgnored(it.packageName, extra, launchable) }
    }

    suspend fun screenEvents(fromMs: Long, toMs: Long): List<RawEvent> = withContext(Dispatchers.IO) {
        usage.screenEventsIn(fromMs, toMs).mapNotNull { e ->
            runCatching { RawEventType.valueOf(e.type) }.getOrNull()?.let { RawEvent(e.timeMs, it) }
        }
    }

    suspend fun snapshot(fromMs: Long, toMs: Long, nowMs: Long, zone: ZoneId): UsageSnapshot {
        val sessions = sessions(fromMs, toMs)
        val events = screenEvents(fromMs, toMs)
        return UsageSnapshot(
            fromMs = fromMs,
            toMs = toMs,
            sessions = sessions,
            screenEvents = events,
            apps = UsageAggregator.perApp(sessions, fromMs, toMs, zone),
            screen = ScreenStatsCalculator.calculate(events, sessions, fromMs, toMs, nowMs, zone),
        )
    }

    suspend fun meta(): Map<String, AppMetaEntity> = withContext(Dispatchers.IO) {
        usage.allMeta().associateBy { it.packageName }
    }

    suspend fun overrides(): Map<String, AppCategory> = withContext(Dispatchers.IO) {
        usage.allOverrides().mapNotNull { o ->
            runCatching { AppCategory.valueOf(o.category) }.getOrNull()?.let { o.packageName to it }
        }.toMap()
    }

    suspend fun setCategory(packageName: String, category: AppCategory?) = withContext(Dispatchers.IO) {
        if (category == null) {
            usage.clearOverride(packageName)
        } else {
            usage.setOverride(CategoryOverrideEntity(packageName, category.name))
        }
    }

    suspend fun dataUsage(fromMs: Long, toMs: Long): List<DataUsageEntity> = withContext(Dispatchers.IO) {
        usage.dataUsageIn(fromMs, toMs)
    }

    suspend fun dataUsageRows(fromMs: Long, toMs: Long): List<DataUsageRow> = withContext(Dispatchers.IO) {
        usage.dataUsageIn(fromMs, toMs).map { DataUsageRow(it.packageName, it.dayStartMs, it.mobileBytes, it.wifiBytes) }
    }

    suspend fun saveDataUsage(rows: List<DataUsageRow>) = withContext(Dispatchers.IO) {
        usage.upsertDataUsage(rows.map { DataUsageEntity(it.packageName, it.dayStartMs, it.mobileBytes, it.wifiBytes) })
    }

    suspend fun notifications(fromMs: Long, toMs: Long): List<NotificationEntity> = withContext(Dispatchers.IO) {
        usage.notificationsIn(fromMs, toMs)
    }

    suspend fun savedPlaces(): List<SavedPlace> = withContext(Dispatchers.IO) {
        places.allPlaces().map { SavedPlace(it.id, it.name, it.lat, it.lon, it.radiusM) }
    }

    suspend fun addPlace(name: String, lat: Double, lon: Double, radiusM: Float): Long = withContext(Dispatchers.IO) {
        places.insertPlace(PlaceEntity(name = name, lat = lat, lon = lon, radiusM = radiusM))
    }

    suspend fun deletePlace(place: SavedPlace) = withContext(Dispatchers.IO) {
        places.deletePlace(PlaceEntity(place.id, place.name, place.lat, place.lon, place.radiusM))
    }

    suspend fun fixes(fromMs: Long, toMs: Long): List<Fix> = withContext(Dispatchers.IO) {
        places.fixesIn(fromMs, toMs).map {
            Fix(it.timeMs, it.lat, it.lon, it.accuracyM, it.speedMps, it.isGps, it.onWifi)
        }
    }

    suspend fun activityEvents(fromMs: Long, toMs: Long): List<ActivityEvent> = withContext(Dispatchers.IO) {
        val inRange = places.activityEventsIn(fromMs, toMs)
        val before = places.activityEventBefore(fromMs)
        (listOfNotNull(before) + inRange).map { ActivityEvent(it.timeMs, parseMotion(it.motion)) }
    }

    suspend fun stepDays(fromMs: Long, toMs: Long): List<StepDayEntity> = withContext(Dispatchers.IO) {
        places.stepDaysIn(fromMs, toMs)
    }

    suspend fun purgeOlderThan(beforeMs: Long) = withContext(Dispatchers.IO) {
        usage.purgeSessions(beforeMs)
        usage.purgeScreenEvents(beforeMs)
        usage.purgeDataUsage(beforeMs)
        usage.purgeNotifications(beforeMs)
        places.purgeFixes(beforeMs)
        places.purgeActivity(beforeMs)
        places.purgeSteps(beforeMs)
    }

    /** Removes location, activity, steps, data and notification counts. App usage and saved places stay. */
    suspend fun deleteTrackingData(context: Context) = withContext(Dispatchers.IO) {
        places.clearFixes()
        places.clearActivity()
        places.clearSteps()
        usage.clearDataUsage()
        usage.clearNotifications()
        InsightsPrefs.get(context).apply {
            lastFixMs = 0L
            dataSinceMs = System.currentTimeMillis()
        }
    }

    suspend fun deleteEverything(context: Context) = withContext(Dispatchers.IO) {
        db.clearAllTables()
        // Also the shared report images in the cache, and the timer records of the time tracker.
        java.io.File(context.cacheDir, "shared_reports").deleteRecursively()
        com.example.util.simpletimetracker.feature_phone_insights.habit.HabitBridge.deleteTimerRecords()
        InsightsPrefs.get(context).apply {
            clearPauseLog()
            clearReportChoices()
            startFreshFromNow()
            lastCollectMs = 0L
            lastFixMs = 0L
        }
    }

    private fun parseMotion(value: String): MotionType {
        return runCatching { MotionType.valueOf(value) }.getOrDefault(MotionType.UNKNOWN)
    }
}

/** Tiny service locator, the module has no DI container of its own. */
object InsightsGraph {

    fun repository(context: Context): InsightsRepository {
        val app = context.applicationContext
        return InsightsRepository(InsightsDatabase.get(context), { IgnoredApps.get(app) }, { IgnoredApps.launchable(app) })
    }

    fun database(context: Context): InsightsDatabase = InsightsDatabase.get(context)
}
