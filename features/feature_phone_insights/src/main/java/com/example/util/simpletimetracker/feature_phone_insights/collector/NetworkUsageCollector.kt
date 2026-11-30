package com.example.util.simpletimetracker.feature_phone_insights.collector

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.RemoteException
import com.example.util.simpletimetracker.feature_phone_insights.data.DataUsageEntity
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSplit
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** Per-app mobile and Wi-Fi bytes per day, from the OS network statistics. */
class NetworkUsageCollector(context: Context) {

    private val appContext = context.applicationContext
    private val db = InsightsGraph.database(appContext)

    suspend fun collect(nowMs: Long = System.currentTimeMillis(), days: Int = RECENT_DAYS) = withContext(Dispatchers.IO) {
        if (!PermissionChecker(appContext).hasUsageAccess()) return@withContext
        val manager = appContext.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return@withContext
        val zone = ZoneId.systemDefault()
        val uidToPackage = mapUidsToPackages()
        val todayStart = TimeSplit.startOfDay(nowMs, zone)
        val rows = mutableListOf<DataUsageEntity>()
        for (offset in 0 until days) {
            val dayStart = TimeSplit.startOfDay(
                java.time.Instant.ofEpochMilli(todayStart).atZone(zone).toLocalDate().minusDays(offset.toLong()),
                zone,
            )
            val dayEnd = minOf(nowMs, TimeSplit.startOfDay(
                java.time.Instant.ofEpochMilli(dayStart).atZone(zone).toLocalDate().plusDays(1), zone,
            ))
            val mobile = bytesPerUid(manager, ConnectivityManager.TYPE_MOBILE, dayStart, dayEnd)
            val wifi = bytesPerUid(manager, ConnectivityManager.TYPE_WIFI, dayStart, dayEnd)
            (mobile.keys + wifi.keys).mapNotNull { uidToPackage[it]?.let { pkg -> it to pkg } }.forEach { (uid, pkg) ->
                rows += DataUsageEntity(pkg, dayStart, mobile[uid] ?: 0L, wifi[uid] ?: 0L)
            }
        }
        if (rows.isNotEmpty()) db.usageDao().upsertDataUsage(rows)
    }

    private fun bytesPerUid(manager: NetworkStatsManager, type: Int, fromMs: Long, toMs: Long): Map<Int, Long> {
        val result = HashMap<Int, Long>()
        try {
            val stats = manager.querySummary(type, null, fromMs, toMs)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                result[bucket.uid] = (result[bucket.uid] ?: 0L) + bucket.rxBytes + bucket.txBytes
            }
            stats.close()
        } catch (e: SecurityException) {
            return emptyMap()
        } catch (e: RemoteException) {
            return emptyMap()
        } catch (e: IllegalStateException) {
            return emptyMap()
        }
        return result
    }

    private fun mapUidsToPackages(): Map<Int, String> {
        val result = HashMap<Int, String>()
        appContext.packageManager.getInstalledApplications(0).forEach { result.putIfAbsent(it.uid, it.packageName) }
        return result
    }

    private companion object {
        const val RECENT_DAYS = 8
    }
}
