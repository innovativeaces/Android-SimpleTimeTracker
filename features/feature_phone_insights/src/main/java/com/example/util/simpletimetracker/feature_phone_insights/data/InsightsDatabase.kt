package com.example.util.simpletimetracker.feature_phone_insights.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Own database file, separate from the main Simple Time Tracker database. */
@Database(
    entities = [
        AppSessionEntity::class,
        ScreenEventEntity::class,
        AppMetaEntity::class,
        CategoryOverrideEntity::class,
        DataUsageEntity::class,
        NotificationEntity::class,
        PlaceEntity::class,
        LocationFixEntity::class,
        ActivityEventEntity::class,
        StepDayEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class InsightsDatabase : RoomDatabase() {

    abstract fun usageDao(): UsageDao

    abstract fun placesDao(): PlacesDao

    companion object {
        private const val FILE_NAME = "phone_insights.db"

        @Volatile
        private var instance: InsightsDatabase? = null

        fun get(context: Context): InsightsDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    InsightsDatabase::class.java,
                    FILE_NAME,
                ).addMigrations(*InsightsMigrations.ALL).build().also { instance = it }
            }
        }
    }
}

/**
 * Every future schema change adds one Migration here (bump `version` in the @Database annotation too), so an update
 * never crashes or wipes an existing install. Version 1 is the first released schema, so the list is empty today.
 */
object InsightsMigrations {
    val ALL: Array<androidx.room.migration.Migration> = emptyArray()
}
