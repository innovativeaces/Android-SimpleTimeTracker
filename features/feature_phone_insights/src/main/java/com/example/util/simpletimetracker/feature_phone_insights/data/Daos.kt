package com.example.util.simpletimetracker.feature_phone_insights.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface UsageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessions(items: List<AppSessionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertScreenEvents(items: List<ScreenEventEntity>)

    @Query("SELECT * FROM app_sessions WHERE endMs > :fromMs AND startMs < :toMs ORDER BY startMs")
    suspend fun sessionsIn(fromMs: Long, toMs: Long): List<AppSessionEntity>

    @Query("SELECT * FROM screen_events WHERE timeMs >= :fromMs AND timeMs < :toMs ORDER BY timeMs")
    suspend fun screenEventsIn(fromMs: Long, toMs: Long): List<ScreenEventEntity>

    @Query("SELECT MIN(startMs) FROM app_sessions")
    suspend fun firstSessionStart(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(items: List<AppMetaEntity>)

    @Query("SELECT * FROM app_meta")
    suspend fun allMeta(): List<AppMetaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setOverride(item: CategoryOverrideEntity)

    @Query("DELETE FROM category_overrides WHERE packageName = :packageName")
    suspend fun clearOverride(packageName: String)

    @Query("SELECT * FROM category_overrides")
    suspend fun allOverrides(): List<CategoryOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDataUsage(items: List<DataUsageEntity>)

    @Query("SELECT * FROM data_usage WHERE dayStartMs >= :fromMs AND dayStartMs < :toMs")
    suspend fun dataUsageIn(fromMs: Long, toMs: Long): List<DataUsageEntity>

    @Insert
    suspend fun insertNotification(item: NotificationEntity)

    @Query("SELECT * FROM notification_counts WHERE timeMs >= :fromMs AND timeMs < :toMs")
    suspend fun notificationsIn(fromMs: Long, toMs: Long): List<NotificationEntity>

    @Query("DELETE FROM app_sessions WHERE endMs < :beforeMs")
    suspend fun purgeSessions(beforeMs: Long)

    @Query("DELETE FROM screen_events WHERE timeMs < :beforeMs")
    suspend fun purgeScreenEvents(beforeMs: Long)

    @Query("DELETE FROM data_usage WHERE dayStartMs < :beforeMs")
    suspend fun purgeDataUsage(beforeMs: Long)

    @Query("DELETE FROM data_usage")
    suspend fun clearDataUsage()

    @Query("DELETE FROM notification_counts")
    suspend fun clearNotifications()

    @Query("DELETE FROM notification_counts WHERE timeMs < :beforeMs")
    suspend fun purgeNotifications(beforeMs: Long)
}

@Dao
interface PlacesDao {

    @Insert
    suspend fun insertPlace(item: PlaceEntity): Long

    @Delete
    suspend fun deletePlace(item: PlaceEntity)

    @Query("SELECT * FROM places ORDER BY name")
    suspend fun allPlaces(): List<PlaceEntity>

    @Insert
    suspend fun insertFix(item: LocationFixEntity)

    @Query("SELECT * FROM location_fixes WHERE timeMs >= :fromMs AND timeMs < :toMs ORDER BY timeMs")
    suspend fun fixesIn(fromMs: Long, toMs: Long): List<LocationFixEntity>

    @Query("SELECT MAX(timeMs) FROM location_fixes")
    suspend fun lastFixTime(): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertActivityEvent(item: ActivityEventEntity)

    @Query("SELECT * FROM activity_events WHERE timeMs >= :fromMs AND timeMs < :toMs ORDER BY timeMs")
    suspend fun activityEventsIn(fromMs: Long, toMs: Long): List<ActivityEventEntity>

    @Query("SELECT * FROM activity_events WHERE timeMs < :beforeMs ORDER BY timeMs DESC LIMIT 1")
    suspend fun activityEventBefore(beforeMs: Long): ActivityEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStepDay(item: StepDayEntity)

    @Query("SELECT * FROM step_days WHERE dayStartMs = :dayStartMs")
    suspend fun stepDay(dayStartMs: Long): StepDayEntity?

    @Query("SELECT * FROM step_days WHERE dayStartMs >= :fromMs AND dayStartMs < :toMs ORDER BY dayStartMs")
    suspend fun stepDaysIn(fromMs: Long, toMs: Long): List<StepDayEntity>

    @Query("SELECT * FROM step_days WHERE dayStartMs = :dayStartMs")
    suspend fun stepDayAt(dayStartMs: Long): StepDayEntity?

    @Query("DELETE FROM location_fixes")
    suspend fun clearFixes()

    @Query("DELETE FROM activity_events")
    suspend fun clearActivity()

    @Query("DELETE FROM step_days")
    suspend fun clearSteps()

    @Query("DELETE FROM location_fixes WHERE timeMs < :beforeMs")
    suspend fun purgeFixes(beforeMs: Long)

    @Query("DELETE FROM activity_events WHERE timeMs < :beforeMs")
    suspend fun purgeActivity(beforeMs: Long)

    @Query("DELETE FROM step_days WHERE dayStartMs < :beforeMs")
    suspend fun purgeSteps(beforeMs: Long)
}
