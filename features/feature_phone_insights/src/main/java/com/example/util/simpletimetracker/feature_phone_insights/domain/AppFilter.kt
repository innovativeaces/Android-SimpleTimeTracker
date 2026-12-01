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
    )

    /** [extra] holds the packages this phone resolves at run time (its home app, enabled keyboards, Sutra). */
    fun isIgnored(packageName: String, extra: Set<String> = emptySet()): Boolean {
        if (packageName.isEmpty() || packageName in extra) return true
        val name = packageName.lowercase()
        return hints.any { name.contains(it) }
    }

    fun filter(sessions: List<AppSession>, extra: Set<String> = emptySet()): List<AppSession> =
        sessions.filterNot { isIgnored(it.packageName, extra) }
}
