package com.example.util.simpletimetracker.feature_phone_insights

import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem

/** Which permission screens are shown and when. Pure logic, so it is unit tested. */
object FeatureFlags {

    /** The only permission asked at setup. Battery follows later, once the first dashboard has data. */
    val ONBOARDING_CORE: List<PermissionItem> = listOf(PermissionItem.USAGE_ACCESS)

    /** Core permissions still missing at setup. */
    fun onboardingMissing(isGranted: (PermissionItem) -> Boolean): List<PermissionItem> =
        ONBOARDING_CORE.filter { !isGranted(it) }

    /** The first permission screen to show when [flag] is switched on, or null when nothing is missing. */
    fun firstStep(flag: FeatureFlag, isGranted: (PermissionItem) -> Boolean): PermissionItem? =
        flag.permissions.firstOrNull { !isGranted(it) }

    /** The screen after [done] for the same feature, or null at the end. Each one is its own page and its own tap. */
    fun nextStep(flag: FeatureFlag, done: PermissionItem, isGranted: (PermissionItem) -> Boolean): PermissionItem? {
        val index = flag.permissions.indexOf(done)
        if (index < 0) return null
        return flag.permissions.drop(index + 1).firstOrNull { !isGranted(it) }
    }

    /** Order of the "turn on full tracking" walk. Each item is its own page and its own tap. */
    val EXPRESS_ORDER: List<PermissionItem> = listOf(
        PermissionItem.USAGE_ACCESS,
        PermissionItem.BATTERY,
        PermissionItem.LOCATION,
        PermissionItem.NOTIFICATIONS,
        PermissionItem.BACKGROUND_LOCATION,
        PermissionItem.ACTIVITY_RECOGNITION,
        PermissionItem.NOTIFICATION_ACCESS,
    )

    /** Permission pages after consent: usage access, battery, then what each ON feature needs. Granted ones are skipped. */
    fun consentQueue(enabled: Set<FeatureFlag>, isGranted: (PermissionItem) -> Boolean): List<PermissionItem> {
        val wanted = listOf(PermissionItem.USAGE_ACCESS, PermissionItem.BATTERY) +
            FeatureFlag.values().filter { it in enabled }.flatMap { it.permissions }
        return wanted.distinct().filter { it != PermissionItem.BACKGROUND_LOCATION && !isGranted(it) }
    }

    /** Express steps still to do, in order. Granted ones are skipped. */
    fun expressPending(isGranted: (PermissionItem) -> Boolean): List<PermissionItem> =
        EXPRESS_ORDER.filter { !isGranted(it) }

    /** Features that get switched on once [item] is granted during the express walk. */
    fun expressFlags(item: PermissionItem): List<FeatureFlag> = when (item) {
        PermissionItem.LOCATION -> listOf(FeatureFlag.PLACES, FeatureFlag.OUTDOOR_ESTIMATE)
        PermissionItem.ACTIVITY_RECOGNITION -> listOf(FeatureFlag.ACTIVITY, FeatureFlag.STEPS)
        PermissionItem.NOTIFICATION_ACCESS -> listOf(FeatureFlag.NOTIFICATION_COUNTS)
        else -> emptyList()
    }

    /** True when every permission [flag] cannot work without is granted. */
    fun isUsable(flag: FeatureFlag, isGranted: (PermissionItem) -> Boolean): Boolean = flag.required.all(isGranted)
}
