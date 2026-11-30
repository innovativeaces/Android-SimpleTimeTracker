package com.example.util.simpletimetracker.feature_phone_insights

import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem

/** Which permissions the setup wizard asks for, given the features the user switched on. */
object FeatureFlags {

    private val ORDER = listOf(
        PermissionItem.NOTIFICATIONS,
        PermissionItem.LOCATION,
        PermissionItem.ACTIVITY_RECOGNITION,
        PermissionItem.BACKGROUND_LOCATION,
        PermissionItem.USAGE_ACCESS,
        PermissionItem.BATTERY,
        PermissionItem.NOTIFICATION_ACCESS,
    )

    private val CORE = setOf(PermissionItem.USAGE_ACCESS, PermissionItem.BATTERY)

    fun wizardItems(enabled: Set<FeatureFlag>): List<PermissionItem> {
        val wanted = CORE + enabled.flatMap { it.permissions }
        return ORDER.filter { it in wanted }
    }
}
