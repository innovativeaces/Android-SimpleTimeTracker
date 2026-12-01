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

    /**
     * A whole-hour zone in which it is about 4 PM right now. The app's day starts at 4 AM, so a test that runs between
     * midnight and 4 AM local time would see "today" as yesterday and fail by the clock alone; the afternoon is far from the 4 AM boundary and after the 12:00-13:00 records some tests create.
     */
    fun useAfternoon() {
        val utcHour = ((System.currentTimeMillis() / MS_PER_HOUR) % HOURS_PER_DAY).toInt()
        val offset = ((AFTERNOON - utcHour + HOURS_PER_DAY + HOURS_PER_DAY / 2) % HOURS_PER_DAY) - HOURS_PER_DAY / 2
        val sign = if (offset < 0) "-" else "+"
        use("GMT" + sign + String.format("%02d", kotlin.math.abs(offset)) + ":00")
    }

    private const val MS_PER_HOUR = 3_600_000L
    private const val HOURS_PER_DAY = 24
    private const val AFTERNOON = 16
}

/** Start of the app's day (4:00 AM local, like the real tracker) that contains [nowMs], in the current default zone. */
fun localSutraDayStart(nowMs: Long): Long {
    val midnight = java.util.Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val start = midnight + FOUR_HOURS_MS
    return if (start > nowMs) start - ONE_DAY_MS else start
}

private const val FOUR_HOURS_MS = 4 * 3_600_000L
private const val ONE_DAY_MS = 24 * 3_600_000L
