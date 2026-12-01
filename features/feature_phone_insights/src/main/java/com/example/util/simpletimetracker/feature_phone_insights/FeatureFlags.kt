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

    /** True when every permission [flag] cannot work without is granted. */
    fun isUsable(flag: FeatureFlag, isGranted: (PermissionItem) -> Boolean): Boolean = flag.required.all(isGranted)
}
