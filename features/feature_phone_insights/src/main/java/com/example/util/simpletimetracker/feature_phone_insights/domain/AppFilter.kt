package com.example.util.simpletimetracker.feature_phone_insights.domain

/** Apps that are not something the person did: home screen, system bars, keyboards and Sutra itself. */
object AppFilter {

    private val hints = listOf(
        "com.android.systemui",
        "launcher",
        "inputmethod",
        "keyboard",
        "honeyboard",
        "swiftkey",
        "com.android.permissioncontroller",
        "permissioncontroller",
        "packageinstaller",
        "setupwizard",
        "googlesdksetup",
        "sdksetup",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.providers",
        "com.android.shell",
        "com.android.settings.intelligence",
        "com.android.cellbroadcast",
        "com.android.bluetooth",
        "com.android.nfc",
    )

    /**
     * [extra] holds the packages this phone resolves at run time (its home app, enabled keyboards, Sutra).
     * [launchable] holds every package with an app icon in the launcher. When it is not empty, anything
     * outside it (setup wizard, permission controller, installer, other system parts) has no app name
     * a person would know, so it is left out too.
     */
    fun isIgnored(
        packageName: String,
        extra: Set<String> = emptySet(),
        launchable: Set<String> = emptySet(),
    ): Boolean {
        if (packageName.isEmpty() || packageName in extra) return true
        if (launchable.isNotEmpty() && packageName !in launchable) return true
        val name = packageName.lowercase()
        return hints.any { name.contains(it) }
    }

    fun filter(
        sessions: List<AppSession>,
        extra: Set<String> = emptySet(),
        launchable: Set<String> = emptySet(),
    ): List<AppSession> = sessions.filterNot { isIgnored(it.packageName, extra, launchable) }
}
