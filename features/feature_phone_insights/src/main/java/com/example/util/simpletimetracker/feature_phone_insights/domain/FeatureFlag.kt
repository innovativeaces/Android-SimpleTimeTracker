package com.example.util.simpletimetracker.feature_phone_insights.domain

import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem

/**
 * Each heavy feature can be switched on or off on its own. Features that need a sensitive permission start OFF:
 * turning one on asks for exactly the permissions it needs, one screen at a time. Data usage reuses Usage Access
 * (already granted at setup), so it needs nothing extra and starts ON.
 *
 * [permissions] are the steps asked, in order, when the switch is turned on. [required] are the ones the feature
 * cannot work without; the rest (for example the tracking note) only improve it.
 */
enum class FeatureFlag(
    val title: String,
    val description: String,
    val permissions: List<PermissionItem>,
    val dependsOn: FeatureFlag? = null,
    val defaultEnabled: Boolean = false,
    val required: List<PermissionItem> = permissions,
) {
    PLACES(
        "Places (while using)",
        "Saves where you are about every 15 minutes (a little more often while moving) to show time at Home, Office and Away. " +
            "Uses some battery. A note stays in your notifications while it runs.",
        listOf(PermissionItem.LOCATION, PermissionItem.NOTIFICATIONS),
        required = listOf(PermissionItem.LOCATION),
    ),
    ACTIVITY(
        "Activity recognition",
        "Still, walking, running, cycling and in-vehicle time. Needs Google Play Services; other builds estimate from Places.",
        listOf(PermissionItem.ACTIVITY_RECOGNITION),
    ),
    STEPS(
        "Steps",
        "Daily step total from the step counter of the phone.",
        listOf(PermissionItem.ACTIVITY_RECOGNITION),
    ),
    NOTIFICATION_COUNTS(
        "Count notifications per app",
        "How many notifications each app sends. Only the app name and time are kept, never the message.",
        listOf(PermissionItem.NOTIFICATION_ACCESS),
    ),
    DATA_USAGE(
        "Data usage per app",
        "Mobile and Wi-Fi data used by each app, per day.",
        listOf(PermissionItem.USAGE_ACCESS),
        defaultEnabled = true,
    ),
    OUTDOOR_ESTIMATE(
        "Probably outdoor estimate",
        "An estimate of time outdoors from signal and movement. Phones cannot know this for sure. Needs Places.",
        emptyList(),
        dependsOn = PLACES,
    ),
}

/** Saved state of one flag. [enabled] == null means "never chosen", which falls back to [FeatureFlag.defaultEnabled]. */
data class FlagState(
    val enabled: Boolean? = null,
    val failures: Int = 0,
    val autoDisabled: Boolean = false,
)

interface FlagStore {
    fun read(flag: FeatureFlag): FlagState
    fun write(flag: FeatureFlag, state: FlagState)
}
