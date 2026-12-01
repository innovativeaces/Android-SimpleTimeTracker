package com.example.util.simpletimetracker.feature_phone_insights.permissions

import android.Manifest
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** The permissions the feature can use. Every one is optional: the feature works partially without it. */
enum class PermissionItem(
    val title: String,
    val reason: String,
    val required: Boolean,
) {
    NOTIFICATIONS(
        "Notifications",
        "Lets the app show its small \"tracking is on\" note so you always know what is running.",
        false,
    ),
    LOCATION(
        "Location while using the app",
        "Needed only for Places: it works out how long you spend at Home, Office and other places you save. Precise is best, approximate also works.",
        false,
    ),
    BACKGROUND_LOCATION(
        "Location all the time",
        "Lets Places keep working when the app is closed. Choose \"Allow all the time\" on the next page.",
        false,
    ),
    ACTIVITY_RECOGNITION(
        "Physical activity",
        "Counts your steps and tells walking from sitting. Used only on this phone.",
        false,
    ),
    USAGE_ACCESS(
        "Usage access",
        "The core permission. Lets the app read which apps you used and for how long.",
        true,
    ),
    BATTERY(
        "Run in background",
        "Stops the phone from putting the tracker to sleep, so your day has no gaps.",
        false,
    ),
    NOTIFICATION_ACCESS(
        "Notification counts",
        "Optional. Counts how many notifications each app sends. Only the app name and time are kept, never the message.",
        false,
    ),
}

class PermissionChecker(context: Context) {

    private val context = context.applicationContext

    fun isGranted(item: PermissionItem): Boolean = when (item) {
        PermissionItem.NOTIFICATIONS ->
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                runtime(Manifest.permission.POST_NOTIFICATIONS)
        // Approximate location is enough: the network provider still gives place-level fixes.
        PermissionItem.LOCATION -> runtime(Manifest.permission.ACCESS_FINE_LOCATION) || runtime(Manifest.permission.ACCESS_COARSE_LOCATION)
        PermissionItem.BACKGROUND_LOCATION ->
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                runtime(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        PermissionItem.ACTIVITY_RECOGNITION ->
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                runtime(Manifest.permission.ACTIVITY_RECOGNITION)
        PermissionItem.USAGE_ACCESS -> hasUsageAccess()
        PermissionItem.BATTERY -> isBatteryUnrestricted()
        PermissionItem.NOTIFICATION_ACCESS -> hasNotificationAccess()
    }

    fun missing(): List<PermissionItem> = PermissionItem.values().filter { !isGranted(it) }

    private fun runtime(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun hasUsageAccess(): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
        }
        if (mode == AppOpsManager.MODE_ALLOWED) return true
        // Some phone makers report MODE_DEFAULT even after the switch is on; the permission check then decides.
        return mode == AppOpsManager.MODE_DEFAULT &&
            context.checkPermission(Manifest.permission.PACKAGE_USAGE_STATS, android.os.Process.myPid(), android.os.Process.myUid()) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun isBatteryUnrestricted(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun hasNotificationAccess(): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    fun isListenerComponent(): ComponentName {
        return ComponentName(
            context.packageName,
            "com.example.util.simpletimetracker.feature_phone_insights.collector.InsightsNotificationListener",
        )
    }

    // ---- Intents to the right system page ----

    fun settingsIntent(item: PermissionItem): Intent = when (item) {
        PermissionItem.USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
        PermissionItem.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))
        PermissionItem.NOTIFICATION_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        else -> appDetailsIntent()
    }

    /**
     * Settings pages to try in order. OEM builds (Xiaomi, Oppo, Vivo, Samsung) sometimes lack or block
     * the exact page, so every list ends with the app's own details page, which always exists.
     */
    fun settingsChain(item: PermissionItem): List<Intent> {
        val pkg = Uri.parse("package:${context.packageName}")
        return when (item) {
            PermissionItem.USAGE_ACCESS -> listOf(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).setData(Uri.fromParts("package", context.packageName, null)),
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                appDetailsIntent(),
            )
            PermissionItem.BATTERY -> listOf(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(pkg),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                appDetailsIntent(),
            )
            PermissionItem.NOTIFICATION_ACCESS -> listOf(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                appDetailsIntent(),
            )
            else -> listOf(appDetailsIntent(), Intent(Settings.ACTION_SETTINGS))
        }
    }

    /** Short instruction shown when the exact page could not be opened. */
    fun fallbackHint(item: PermissionItem): String = when (item) {
        PermissionItem.USAGE_ACCESS -> "Find \"Sutra\" in the list and switch it on."
        PermissionItem.BATTERY -> "Open Battery and set this app to No restrictions or Unrestricted."
        PermissionItem.NOTIFICATION_ACCESS -> "Find this app and switch notification access on."
        PermissionItem.BACKGROUND_LOCATION -> "Open Permissions, then Location, then Allow all the time."
        else -> "Allow the permission for this app."
    }

    fun appDetailsIntent(): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
    }

    /** Runtime permissions the wizard asks for together in a single system request. */
    fun runtimePermissionsToRequest(): Array<String> {
        val list = mutableListOf<String>()
        if (!isGranted(PermissionItem.NOTIFICATIONS)) list += Manifest.permission.POST_NOTIFICATIONS
        if (!isGranted(PermissionItem.LOCATION)) {
            list += Manifest.permission.ACCESS_FINE_LOCATION
            list += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (!isGranted(PermissionItem.ACTIVITY_RECOGNITION)) list += Manifest.permission.ACTIVITY_RECOGNITION
        return list.toTypedArray()
    }
}
