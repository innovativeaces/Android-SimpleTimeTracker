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
import com.example.util.simpletimetracker.feature_phone_insights.collector.InsightsNotificationListener
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs

/** The permissions the feature can use. Every one is optional: the feature works partially without it. */
enum class PermissionItem(
    val title: String,
    val reason: String,
    val required: Boolean,
) {
    NOTIFICATIONS(
        "Show the \"tracking is on\" note",
        "Lets the app show its small \"tracking is on\" note so you always know what is running.",
        false,
    ),
    LOCATION(
        "Location while Sutra is open",
        "Needed only for Places: it works out how long you spend at Home, Office and other places you save. Precise is best, approximate also works.",
        false,
    ),
    BACKGROUND_LOCATION(
        "Location \"All the time\" (sideload build only)",
        "Lets Places keep working when the app is closed. Choose \"Allow all the time\" on the next page.",
        false,
    ),
    ACTIVITY_RECOGNITION(
        "Steps and movement",
        "Counts your steps and tells walking from sitting. Used only on this phone.",
        false,
    ),
    USAGE_ACCESS(
        "App usage access",
        "The core permission. Lets the app read which apps you used and for how long.",
        true,
    ),
    BATTERY(
        "Battery: do not put Sutra to sleep",
        "Stops the phone from putting the tracker to sleep, so your day has no gaps.",
        false,
    ),
    NOTIFICATION_ACCESS(
        "Notification counts per app (never the message)",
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
                !isDeclared(Manifest.permission.ACCESS_BACKGROUND_LOCATION) ||
                runtime(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        PermissionItem.ACTIVITY_RECOGNITION ->
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                runtime(Manifest.permission.ACTIVITY_RECOGNITION)
        PermissionItem.USAGE_ACCESS -> hasUsageAccess()
        PermissionItem.BATTERY -> isBatteryUnrestricted()
        PermissionItem.NOTIFICATION_ACCESS -> hasNotificationAccess()
    }

    fun missing(): List<PermissionItem> = PermissionItem.values().filter { isApplicable(it) && !isGranted(it) }

    /** True when this build's manifest declares [permission]. The Play build strips the risky ones. */
    fun isDeclared(permission: String): Boolean = try {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        info.requestedPermissions?.contains(permission) == true
    } catch (e: Exception) {
        true
    }

    /** False for a permission this build does not ask for at all (nothing to show, nothing to request). */
    fun isApplicable(item: PermissionItem): Boolean =
        item != PermissionItem.BACKGROUND_LOCATION || isDeclared(Manifest.permission.ACCESS_BACKGROUND_LOCATION)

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
        return ComponentName(context, InsightsNotificationListener::class.java)
    }

    // ---- Intents to the right system page ----

    fun settingsIntent(item: PermissionItem): Intent = when (item) {
        PermissionItem.USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
        PermissionItem.BATTERY -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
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
            // The direct "allow ignoring battery optimisation" dialog needs a permission Google Play restricts,
            // so a build that does not declare it links to the settings list instead.
            PermissionItem.BATTERY -> listOfNotNull(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(pkg)
                    .takeIf { isDeclared(Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) },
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

    // ---- Android 13+ "restricted settings" for apps installed from a file ----

    /** Which special-access pages Android may grey out for a sideloaded app. */
    fun isSpecialAccess(item: PermissionItem): Boolean =
        item == PermissionItem.USAGE_ACCESS || item == PermissionItem.NOTIFICATION_ACCESS

    /**
     * Best guess that Android will block the switch of a special-access page ("App was denied access").
     * Source of truth is the install source; the hidden app-op is only a best-effort refinement.
     */
    fun isLikelyRestricted(): Boolean {
        if (Build.VERSION.SDK_INT < RestrictedSettings.MIN_SDK) return false
        if (InsightsPrefs.get(context).restrictedUnlockedConfirmed) return false
        return RestrictedSettings.isLikelyRestricted(
            sdk = Build.VERSION.SDK_INT,
            packageSource = installPackageSource(),
            appOpMode = restrictedAppOpMode(),
        )
    }

    private fun installPackageSource(): Int? {
        if (Build.VERSION.SDK_INT < RestrictedSettings.MIN_SDK) return null
        return try {
            context.packageManager.getInstallSourceInfo(context.packageName).packageSource
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } catch (e: RuntimeException) {
            null
        }
    }

    /** The app-op is hidden API. Any failure means "unknown" (null), never a crash. */
    private fun restrictedAppOpMode(): Int? {
        return try {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return null
            ops.unsafeCheckOpNoThrow(RESTRICTED_SETTINGS_OP, android.os.Process.myUid(), context.packageName)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * True when [item] is not granted yet and Android will probably grey out its switch, so the 3-step unlock
     * screen must come first. Also remembers once a special access has really been granted: after that the
     * phone has clearly lifted the restriction.
     */
    fun needsRestrictedUnlock(item: PermissionItem): Boolean {
        if (!isSpecialAccess(item)) return false
        if (isGranted(item)) {
            confirmUnlocked()
            return false
        }
        return isLikelyRestricted()
    }

    fun confirmUnlocked() {
        val prefs = InsightsPrefs.get(context)
        if (!prefs.restrictedUnlockedConfirmed) prefs.restrictedUnlockedConfirmed = true
    }

    private companion object {
        const val RESTRICTED_SETTINGS_OP = "android:access_restricted_settings"
    }
}

/** Pure decision for the restricted-settings detector. */
object RestrictedSettings {

    const val MIN_SDK = 33

    /** PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE and PACKAGE_SOURCE_DOWNLOADED_FILE (API 33). */
    private const val SOURCE_LOCAL_FILE = 3
    private const val SOURCE_DOWNLOADED_FILE = 4
    private const val MODE_ALLOWED = 0
    private const val MODE_IGNORED = 1

    /**
     * [packageSource] null means unknown. [appOpMode] null means the hidden op could not be read.
     * An install from a file is restricted unless the op says it is already allowed.
     */
    fun isLikelyRestricted(sdk: Int, packageSource: Int?, appOpMode: Int?): Boolean {
        if (sdk < MIN_SDK) return false
        // The system's own answer wins when we can read it (file managers and chat apps often report an
        // "unspecified" install source, so the source alone would miss a restricted phone).
        if (appOpMode == MODE_ALLOWED) return false
        if (appOpMode == MODE_IGNORED) return true
        return packageSource == SOURCE_LOCAL_FILE || packageSource == SOURCE_DOWNLOADED_FILE
    }
}
