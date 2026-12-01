package com.example.util.simpletimetracker.feature_phone_insights.collector

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.RemoteException
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.DataUsageAggregator
import com.example.util.simpletimetracker.feature_phone_insights.domain.DataUsageRow
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSplit
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** Per-app mobile and Wi-Fi bytes per day, from the OS network statistics. */
class NetworkUsageCollector(context: Context) {

    private val appContext = context.applicationContext
    private val repo = InsightsGraph.repository(appContext)

    suspend fun collect(nowMs: Long = System.currentTimeMillis(), days: Int = RECENT_DAYS) = withContext(Dispatchers.IO) {
        if (!PermissionChecker(appContext).hasUsageAccess()) return@withContext
        val manager = appContext.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return@withContext
        val zone = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.ZONE
                val today = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.toLocalDate(nowMs)
        val rows = mutableListOf<DataUsageRow>()
        val since = InsightsPrefs.get(appContext).dataSinceMs
        for (offset in 0 until days) {
            val date = today.minusDays(offset.toLong())
            val dayStart = TimeSplit.startOfDay(date, zone)
            val dayEnd = minOf(nowMs, TimeSplit.startOfDay(date.plusDays(1), zone))
            // Never read history from before the user deleted data or withdrew consent.
            val readFrom = maxOf(dayStart, since)
            if (readFrom >= dayEnd) continue
            val mobile = bytesPerUid(manager, ConnectivityManager.TYPE_MOBILE, readFrom, dayEnd)
            val wifi = bytesPerUid(manager, ConnectivityManager.TYPE_WIFI, readFrom, dayEnd)
            val uidToPackage = UidPackageResolver(appContext.packageManager).resolve(mobile.keys + wifi.keys)
            rows += DataUsageAggregator.rowsForDay(dayStart, mobile, wifi, uidToPackage)
        }
        if (rows.isNotEmpty()) repo.saveDataUsage(rows)
    }

    private fun bytesPerUid(manager: NetworkStatsManager, type: Int, fromMs: Long, toMs: Long): Map<Int, Long> {
        val result = HashMap<Int, Long>()
        try {
            val stats = manager.querySummary(type, null, fromMs, toMs)
            try {
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    result[bucket.uid] = (result[bucket.uid] ?: 0L) + bucket.rxBytes + bucket.txBytes
                }
            } finally {
                stats.close()
            }
        } catch (e: SecurityException) {
            return emptyMap()
        } catch (e: RemoteException) {
            return emptyMap()
        } catch (e: IllegalStateException) {
            return emptyMap()
        }
        return result
    }

    private companion object {
        const val RECENT_DAYS = 8
    }
}

/**
 * Maps network-stat uids to a package without listing every installed app. A uid can be shared by several packages;
 * the first one the launcher query can see wins. Anything that cannot be resolved goes into one "Other / System" bucket.
 */
class UidPackageResolver(private val pm: PackageManager) {

    fun resolve(uids: Set<Int>): Map<Int, String> = uids.associateWith { uid -> packageFor(uid) }

    private fun packageFor(uid: Int): String {
        val packages = try {
            pm.getPackagesForUid(uid)
        } catch (e: RuntimeException) {
            null
        }
        if (packages.isNullOrEmpty()) return OTHER_BUCKET
        return packages.firstOrNull { isVisible(it) } ?: packages.first()
    }

    private fun isVisible(packageName: String): Boolean = try {
        pm.getApplicationInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        /** Pseudo package name for traffic that belongs to no visible app. */
        const val OTHER_BUCKET = "other.system"
    }
}
