package com.example.util.simpletimetracker.feature_phone_insights.data

import android.content.Context
import android.content.SharedPreferences
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureGate
import com.example.util.simpletimetracker.feature_phone_insights.domain.FlagState
import com.example.util.simpletimetracker.feature_phone_insights.domain.FlagStore
import com.example.util.simpletimetracker.feature_phone_insights.domain.NoDataLog
import com.example.util.simpletimetracker.feature_phone_insights.domain.Retention
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSpan

/** Small local settings. Everything stays on this phone. */
class InsightsPrefs(context: Context) : FlagStore {

    // The first read loads the whole small file; do it once, with StrictMode told it is expected.
    private val prefs: SharedPreferences = DiskAccess.allowSmallRead {
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE).also { it.contains(KEY_CONSENT_TIME) }
    }

    var consentTimeMs: Long
        get() = prefs.getLong(KEY_CONSENT_TIME, 0L)
        set(value) = prefs.edit().putLong(KEY_CONSENT_TIME, value).apply()

    var consentVersion: Int
        get() = prefs.getInt(KEY_CONSENT_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_CONSENT_VERSION, value).apply()

    val hasConsent: Boolean get() = consentTimeMs > 0L && consentVersion == CONSENT_VERSION

    /**
     * Pausing stops recording. The paused time is logged as "no data", and nothing that happened while paused is read
     * afterwards: the checkpoint jumps to the moment recording resumes.
     */
    var isPaused: Boolean
        get() = prefs.getBoolean(KEY_PAUSED, false)
        set(value) {
            val was = isPaused
            val now = System.currentTimeMillis()
            val editor = prefs.edit().putBoolean(KEY_PAUSED, value)
            if (value && !was) {
                editor.putLong(KEY_PAUSE_START, now)
            } else if (!value && was) {
                val start = prefs.getLong(KEY_PAUSE_START, 0L)
                if (start > 0L) editor.putString(KEY_NO_DATA, NoDataLog.append(noDataRaw, TimeSpan(start, now)))
                editor.putLong(KEY_PAUSE_START, 0L).putLong(KEY_CHECKPOINT, now)
            }
            editor.apply()
        }

    private val noDataRaw: String get() = prefs.getString(KEY_NO_DATA, "").orEmpty()

    /** Every time recording was paused, including a pause that is still going on. */
    fun pausedSpans(nowMs: Long): List<TimeSpan> {
        val open = prefs.getLong(KEY_PAUSE_START, 0L)
        val running = if (isPaused && open > 0L && nowMs > open) listOf(TimeSpan(open, nowMs)) else emptyList()
        return NoDataLog.parse(noDataRaw) + running
    }

    fun clearPauseLog() {
        prefs.edit().remove(KEY_NO_DATA).remove(KEY_PAUSE_START).apply()
    }

    fun prunePauseLog(beforeMs: Long) {
        val raw = noDataRaw
        if (raw.isNotEmpty()) prefs.edit().putString(KEY_NO_DATA, NoDataLog.prune(raw, beforeMs)).apply()
    }

    var retentionDays: Int
        get() = Retention.sanitize(prefs.getInt(KEY_RETENTION, Retention.DEFAULT_DAYS))
        set(value) = prefs.edit().putInt(KEY_RETENTION, Retention.sanitize(value)).apply()

    /** Feature switches. Every heavy feature is on until the user turns it off. */
    val gate: FeatureGate by lazy { FeatureGate(this) }

    override fun read(flag: FeatureFlag): FlagState {
        val key = flag.name
        val enabled = if (prefs.contains("flag_on_$key")) prefs.getBoolean("flag_on_$key", false) else null
        return FlagState(
            enabled = enabled,
            failures = prefs.getInt("flag_fail_$key", 0),
            autoDisabled = prefs.getBoolean("flag_auto_$key", false),
        )
    }

    override fun write(flag: FeatureFlag, state: FlagState) {
        val key = flag.name
        val editor = prefs.edit()
        state.enabled?.let { editor.putBoolean("flag_on_$key", it) } ?: editor.remove("flag_on_$key")
        editor.putInt("flag_fail_$key", state.failures)
        editor.putBoolean("flag_auto_$key", state.autoDisabled)
        editor.apply()
    }

    var usageCheckpointMs: Long
        get() = prefs.getLong(KEY_CHECKPOINT, 0L)
        set(value) = prefs.edit().putLong(KEY_CHECKPOINT, value).apply()

    /**
     * Start of the data Sutra is allowed to hold. Set when data is deleted or consent is withdrawn so the
     * collectors never re-read the history the user just removed. 0 means no limit.
     */
    var dataSinceMs: Long
        get() = prefs.getLong(KEY_DATA_SINCE, 0L)
        set(value) = prefs.edit().putLong(KEY_DATA_SINCE, value).apply()

    /** Marks "now" as the point history is read from, for after a wipe or withdrawal. */
    fun startFreshFromNow(nowMs: Long = System.currentTimeMillis()) {
        usageCheckpointMs = nowMs
        dataSinceMs = nowMs
    }

    var lastCollectMs: Long
        get() = prefs.getLong(KEY_LAST_COLLECT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_COLLECT, value).apply()

    var placesEnabled: Boolean
        get() = gate.isEnabled(FeatureFlag.PLACES)
        set(value) = gate.setEnabled(FeatureFlag.PLACES, value)

    var lastFixMs: Long
        get() = prefs.getLong(KEY_LAST_FIX, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_FIX, value).apply()

    var wizardSkipped: Set<String>
        get() = prefs.getStringSet(KEY_SKIPPED, emptySet()).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet(KEY_SKIPPED, value).apply()

    /** True once the setup wizard has been opened on its own after consent (it is never forced twice). */
    var wizardAutoShown: Boolean
        get() = prefs.getBoolean(KEY_WIZARD_AUTO, false)
        set(value) = prefs.edit().putBoolean(KEY_WIZARD_AUTO, value).apply()

    /** Set once any special access (usage access, notification listener) was really granted: the restriction is lifted. */
    var restrictedUnlockedConfirmed: Boolean
        get() = prefs.getBoolean(KEY_UNLOCKED, false)
        set(value) = prefs.edit().putBoolean(KEY_UNLOCKED, value).apply()

    /**
     * One-time step for installs that existed before sensitive features started OFF: a feature the user never chose
     * and that already works (its permission is granted) keeps running, so an update never silently stops tracking.
     */
    fun migrateDefaults(isUsable: (FeatureFlag) -> Boolean) {
        if (prefs.getBoolean(KEY_DEFAULTS_MIGRATED, false)) return
        if (hasConsent) {
            FeatureFlag.values().filter { read(it).enabled == null && !it.defaultEnabled && isUsable(it) }
                .forEach { write(it, FlagState(enabled = true)) }
        }
        prefs.edit().putBoolean(KEY_DEFAULTS_MIGRATED, true).apply()
    }

    /** The full-tracking offer is shown once after setup; this remembers it was shown. */
    var expressOffered: Boolean
        get() = prefs.getBoolean(KEY_EXPRESS_OFFERED, false)
        set(value) = prefs.edit().putBoolean(KEY_EXPRESS_OFFERED, value).apply()

    /** True once the setup "pick activities" step has been completed or skipped. */
    var activitiesPicked: Boolean
        get() = prefs.getBoolean(KEY_ACTIVITIES_PICKED, false)
        set(value) = prefs.edit().putBoolean(KEY_ACTIVITIES_PICKED, value).apply()

    /** True once the 2-screen welcome has been seen. */
    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDED, value).apply()

    /** Gentle once-a-day reminder. Off until the user turns it on (that is also when the notification permission is asked). */
    var reminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_REMINDER, false)
        set(value) = prefs.edit().putBoolean(KEY_REMINDER, value).apply()

    /** Daily recap notification (today's numbers, built on the phone). On by default; it stays silent without notification permission. */
    var recapEnabled: Boolean
        get() = prefs.getBoolean(KEY_RECAP, true)
        set(value) = prefs.edit().putBoolean(KEY_RECAP, value).apply()

    var reminderHour: Int
        get() = prefs.getInt(KEY_REMINDER_HOUR, DEFAULT_REMINDER_HOUR).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_REMINDER_HOUR, value.coerceIn(0, 23)).apply()

    var reminderMinute: Int
        get() = prefs.getInt(KEY_REMINDER_MINUTE, 0).coerceIn(0, 59)
        set(value) = prefs.edit().putInt(KEY_REMINDER_MINUTE, value.coerceIn(0, 59)).apply()

    /** Start of the Sutra day whose report was last shared. The reminder stays silent once today's report went out. */
    var lastSharedDayStartMs: Long
        get() = prefs.getLong(KEY_LAST_SHARED_DAY, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SHARED_DAY, value).apply()

    /** What the person chose to hide in reports: "pkg=H;pkg=C" (H hide, C category only), plus three switches. */
    var reportAppChoices: String
        get() = prefs.getString(KEY_REPORT_APPS, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_REPORT_APPS, value).apply()

    var reportHideTimes: Boolean
        get() = prefs.getBoolean(KEY_REPORT_HIDE_TIMES, false)
        set(value) = prefs.edit().putBoolean(KEY_REPORT_HIDE_TIMES, value).apply()

    var reportHidePlaces: Boolean
        get() = prefs.getBoolean(KEY_REPORT_HIDE_PLACES, false)
        set(value) = prefs.edit().putBoolean(KEY_REPORT_HIDE_PLACES, value).apply()

    /** Comments and tags of timer records. Off (hidden) by default: they are private notes. */
    var reportHideNotes: Boolean
        get() = prefs.getBoolean(KEY_REPORT_HIDE_NOTES, true)
        set(value) = prefs.edit().putBoolean(KEY_REPORT_HIDE_NOTES, value).apply()

    fun clearReportChoices() {
        prefs.edit().remove(KEY_REPORT_APPS).remove(KEY_REPORT_HIDE_TIMES).remove(KEY_REPORT_HIDE_PLACES)
            .remove(KEY_REPORT_HIDE_NOTES).remove(KEY_LAST_SHARED_DAY).apply()
    }

    /** Open the Sutra dashboard first when the app is launched. */
    var openSutraFirst: Boolean
        get() = prefs.getBoolean(KEY_LAND, true)
        set(value) = prefs.edit().putBoolean(KEY_LAND, value).apply()

    /** Wipes every Sutra setting. */
    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val CONSENT_VERSION = 4
        private const val FILE_NAME = "phone_insights_prefs"
        private const val KEY_CONSENT_TIME = "consent_time"
        private const val KEY_CONSENT_VERSION = "consent_version"
        private const val KEY_ACTIVITIES_PICKED = "activities_picked"
        private const val KEY_PAUSED = "paused"
        private const val KEY_PAUSE_START = "pause_start"
        private const val KEY_NO_DATA = "no_data_log"
        private const val KEY_RETENTION = "retention_days"
        private const val KEY_CHECKPOINT = "usage_checkpoint"
        private const val KEY_DATA_SINCE = "data_since"
        private const val KEY_LAST_COLLECT = "last_collect"
        private const val KEY_LAST_FIX = "last_fix"
        private const val KEY_SKIPPED = "wizard_skipped"
        private const val KEY_WIZARD_AUTO = "wizard_auto_shown"
        private const val KEY_ONBOARDED = "onboarding_done"
        private const val KEY_REMINDER = "reminder_enabled"
        private const val KEY_RECAP = "recap_enabled"
        private const val KEY_REMINDER_HOUR = "reminder_hour"
        private const val KEY_REMINDER_MINUTE = "reminder_minute"
        private const val KEY_LAST_SHARED_DAY = "last_shared_day"
        private const val KEY_REPORT_APPS = "report_app_choices"
        private const val KEY_REPORT_HIDE_TIMES = "report_hide_times"
        private const val KEY_REPORT_HIDE_PLACES = "report_hide_places"
        private const val KEY_REPORT_HIDE_NOTES = "report_hide_notes"
        private const val KEY_LAND = "open_sutra_first"
        private const val KEY_EXPRESS_OFFERED = "express_offered"
        private const val KEY_UNLOCKED = "restricted_unlocked_confirmed"
        private const val KEY_DEFAULTS_MIGRATED = "defaults_migrated_v3"
        private const val DEFAULT_REMINDER_HOUR = 21

        @Volatile
        private var instance: InsightsPrefs? = null

        fun get(context: Context): InsightsPrefs {
            return instance ?: synchronized(this) {
                instance ?: InsightsPrefs(context).also {
                    instance = it
                    migrate(context.applicationContext, it)
                }
            }
        }

        private fun migrate(context: Context, prefs: InsightsPrefs) {
            val checker = com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker(context)
            prefs.migrateDefaults { flag ->
                com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags.isUsable(flag, checker::isGranted)
            }
        }

        /** Loads the settings on a background thread so the first screen never waits for disk. */
        fun warmUp(context: Context) {
            val appContext = context.applicationContext
            Thread { get(appContext) }.start()
        }
    }
}
