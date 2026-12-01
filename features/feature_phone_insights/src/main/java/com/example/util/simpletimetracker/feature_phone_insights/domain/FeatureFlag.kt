package com.example.util.simpletimetracker.feature_phone_insights.domain

import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem

/**
 * Each heavy feature can be switched off on its own. Every feature is ON by default and
 * the setup wizard asks for the permissions it needs; the user can switch any of them off in Settings.
 */
enum class FeatureFlag(
    val title: String,
    val description: String,
    val permissions: List<PermissionItem>,
    val dependsOn: FeatureFlag? = null,
) {
    PLACES(
        "Places",
        "Saves where you are every 5 to 10 minutes (more often while moving) to show time at Home, Office and Away. " +
            "Uses some battery. A note stays in your notifications while it runs.",
        listOf(PermissionItem.NOTIFICATIONS, PermissionItem.LOCATION, PermissionItem.BACKGROUND_LOCATION),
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
        "Notification counts",
        "How many notifications each app sends. Only the app name and time are kept, never the message.",
        listOf(PermissionItem.NOTIFICATION_ACCESS),
    ),
    DATA_USAGE(
        "Data usage per app",
        "Mobile and Wi-Fi data used by each app, per day.",
        listOf(PermissionItem.USAGE_ACCESS),
    ),
    OUTDOOR_ESTIMATE(
        "Probably outdoor estimate",
        "An estimate of time outdoors from signal and movement. Phones cannot know this for sure. Needs Places.",
        emptyList(),
        dependsOn = PLACES,
    ),
}

/** Saved state of one flag. [enabled] == null means "never chosen", which is the default (on). */
data class FlagState(
    val enabled: Boolean? = null,
    val failures: Int = 0,
    val autoDisabled: Boolean = false,
)

interface FlagStore {
    fun read(flag: FeatureFlag): FlagState
    fun write(flag: FeatureFlag, state: FlagState)
}
