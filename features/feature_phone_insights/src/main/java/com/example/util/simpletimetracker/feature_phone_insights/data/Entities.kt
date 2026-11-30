package com.example.util.simpletimetracker.feature_phone_insights.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "app_sessions", indices = [Index(value = ["packageName", "startMs"], unique = true), Index("endMs")])
data class AppSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val startMs: Long,
    val endMs: Long,
)

/** Screen and unlock events only (type = RawEventType name). Never app content. */
@Entity(tableName = "screen_events", indices = [Index(value = ["timeMs", "type"], unique = true)])
data class ScreenEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeMs: Long,
    val type: String,
)

@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val systemCategory: Int,
)

@Entity(tableName = "category_overrides")
data class CategoryOverrideEntity(
    @PrimaryKey val packageName: String,
    val category: String,
)

@Entity(tableName = "data_usage", primaryKeys = ["packageName", "dayStartMs"])
data class DataUsageEntity(
    val packageName: String,
    val dayStartMs: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
)

/** Package name and time only. Notification text is never read or stored. */
@Entity(tableName = "notification_counts", indices = [Index("timeMs")])
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val timeMs: Long,
)

@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val lat: Double,
    val lon: Double,
    val radiusM: Float,
)

@Entity(tableName = "location_fixes", indices = [Index("timeMs")])
data class LocationFixEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val accuracyM: Float,
    val speedMps: Float,
    val isGps: Boolean,
    val onWifi: Boolean,
)

@Entity(tableName = "activity_events", indices = [Index(value = ["timeMs", "motion"], unique = true)])
data class ActivityEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeMs: Long,
    val motion: String,
)

@Entity(tableName = "step_days")
data class StepDayEntity(
    @PrimaryKey val dayStartMs: Long,
    val steps: Long,
    val lastRaw: Long,
)
