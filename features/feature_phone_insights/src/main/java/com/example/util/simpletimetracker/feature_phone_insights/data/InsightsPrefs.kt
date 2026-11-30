package com.example.util.simpletimetracker.feature_phone_insights.data

import android.content.Context
import android.content.SharedPreferences

/** Small local settings. Everything stays on this phone. */
class InsightsPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    var consentTimeMs: Long
        get() = prefs.getLong(KEY_CONSENT_TIME, 0L)
        set(value) = prefs.edit().putLong(KEY_CONSENT_TIME, value).apply()

    var consentVersion: Int
        get() = prefs.getInt(KEY_CONSENT_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_CONSENT_VERSION, value).apply()

    val hasConsent: Boolean get() = consentTimeMs > 0L && consentVersion == CONSENT_VERSION

    var isPaused: Boolean
        get() = prefs.getBoolean(KEY_PAUSED, false)
        set(value) = prefs.edit().putBoolean(KEY_PAUSED, value).apply()

    var retentionDays: Int
        get() = prefs.getInt(KEY_RETENTION, DEFAULT_RETENTION_DAYS)
        set(value) = prefs.edit().putInt(KEY_RETENTION, value).apply()

    var usageCheckpointMs: Long
        get() = prefs.getLong(KEY_CHECKPOINT, 0L)
        set(value) = prefs.edit().putLong(KEY_CHECKPOINT, value).apply()

    var lastCollectMs: Long
        get() = prefs.getLong(KEY_LAST_COLLECT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_COLLECT, value).apply()

    var placesEnabled: Boolean
        get() = prefs.getBoolean(KEY_PLACES, false)
        set(value) = prefs.edit().putBoolean(KEY_PLACES, value).apply()

    var lastFixMs: Long
        get() = prefs.getLong(KEY_LAST_FIX, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_FIX, value).apply()

    var wizardSkipped: Set<String>
        get() = prefs.getStringSet(KEY_SKIPPED, emptySet()).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet(KEY_SKIPPED, value).apply()

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val CONSENT_VERSION = 1
        const val DEFAULT_RETENTION_DAYS = 90
        private const val FILE_NAME = "phone_insights_prefs"
        private const val KEY_CONSENT_TIME = "consent_time"
        private const val KEY_CONSENT_VERSION = "consent_version"
        private const val KEY_PAUSED = "paused"
        private const val KEY_RETENTION = "retention_days"
        private const val KEY_CHECKPOINT = "usage_checkpoint"
        private const val KEY_LAST_COLLECT = "last_collect"
        private const val KEY_PLACES = "places_enabled"
        private const val KEY_LAST_FIX = "last_fix"
        private const val KEY_SKIPPED = "wizard_skipped"

        @Volatile
        private var instance: InsightsPrefs? = null

        fun get(context: Context): InsightsPrefs {
            return instance ?: synchronized(this) {
                instance ?: InsightsPrefs(context).also { instance = it }
            }
        }
    }
}
