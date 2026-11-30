package com.example.util.simpletimetracker.feature_phone_insights

import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem

/** Pass 1 ships the core. Heavier collectors and screens switch on in Pass 2. */
object FeatureFlags {

    const val HEAVY_FEATURES = false

    fun wizardItems(): List<PermissionItem> = if (HEAVY_FEATURES) {
        listOf(
            PermissionItem.NOTIFICATIONS,
            PermissionItem.LOCATION,
            PermissionItem.ACTIVITY_RECOGNITION,
            PermissionItem.BACKGROUND_LOCATION,
            PermissionItem.USAGE_ACCESS,
            PermissionItem.BATTERY,
            PermissionItem.NOTIFICATION_ACCESS,
        )
    } else {
        listOf(PermissionItem.USAGE_ACCESS, PermissionItem.BATTERY)
    }
}
