package com.example.util.simpletimetracker.utils

/**
 * Sets the JVM default time zone through reflection. Calling java.util.TimeZone directly from test code makes the build
 * pull a partial desugared TimeZone helper into the test apk, which then shadows the full one the app needs
 * (NoSuchMethodError: toZoneId), so the zone is changed without a direct reference.
 */
object TestZone {

    private val zoneClass: Class<*> = Class.forName("java.util.TimeZone")

    fun current(): Any? = zoneClass.getMethod("getDefault").invoke(null)

    fun use(id: String) {
        val zone = zoneClass.getMethod("getTimeZone", String::class.java).invoke(null, id)
        zoneClass.getMethod("setDefault", zoneClass).invoke(null, zone)
    }

    fun restore(previous: Any?) {
        if (previous != null) zoneClass.getMethod("setDefault", zoneClass).invoke(null, previous)
    }
}
