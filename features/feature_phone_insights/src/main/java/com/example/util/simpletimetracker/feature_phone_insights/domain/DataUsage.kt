package com.example.util.simpletimetracker.feature_phone_insights.domain

data class DataUsageRow(
    val packageName: String,
    val dayStartMs: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
)

data class AppData(val packageName: String, val mobileBytes: Long, val wifiBytes: Long) {
    val totalBytes: Long get() = mobileBytes + wifiBytes
}

object DataUsageAggregator {

    /** Builds one row per app for a day from per-uid byte counts. Unknown uids are dropped. */
    fun rowsForDay(
        dayStartMs: Long,
        mobileByUid: Map<Int, Long>,
        wifiByUid: Map<Int, Long>,
        uidToPackage: Map<Int, String>,
    ): List<DataUsageRow> {
        val perPackage = LinkedHashMap<String, LongArray>()
        (mobileByUid.keys + wifiByUid.keys).forEach { uid ->
            val pkg = uidToPackage[uid] ?: return@forEach
            val sums = perPackage.getOrPut(pkg) { LongArray(2) }
            sums[0] += mobileByUid[uid] ?: 0L
            sums[1] += wifiByUid[uid] ?: 0L
        }
        return perPackage.map { (pkg, sums) -> DataUsageRow(pkg, dayStartMs, sums[0], sums[1]) }
            .filter { it.mobileBytes + it.wifiBytes > 0 }
    }

    /** Sums days per app, biggest first, apps with no data left out. */
    fun perApp(rows: List<DataUsageRow>): List<AppData> {
        return rows.groupBy { it.packageName }
            .map { (pkg, list) -> AppData(pkg, list.sumOf { it.mobileBytes }, list.sumOf { it.wifiBytes }) }
            .filter { it.totalBytes > 0 }
            .sortedByDescending { it.totalBytes }
    }
}
