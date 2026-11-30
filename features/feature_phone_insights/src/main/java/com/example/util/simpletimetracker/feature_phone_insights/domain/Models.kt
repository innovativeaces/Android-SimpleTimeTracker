package com.example.util.simpletimetracker.feature_phone_insights.domain

enum class RawEventType { RESUMED, PAUSED, SCREEN_ON, SCREEN_OFF, UNLOCK, SHUTDOWN }

data class RawEvent(
    val timeMs: Long,
    val type: RawEventType,
    val packageName: String = "",
)

data class AppSession(
    val packageName: String,
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long get() = endMs - startMs
}

data class TimeSpan(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs
}

enum class AppCategory(val label: String) {
    SOCIAL("Social"),
    WORK("Work"),
    COMMUNICATION("Communication"),
    ENTERTAINMENT("Entertainment"),
    GAMES("Games"),
    SHOPPING("Shopping"),
    LEARNING("Learning"),
    OTHER("Other"),
}

enum class MotionType(val label: String) {
    STILL("Still"),
    WALKING("Walking"),
    RUNNING("Running"),
    CYCLING("Cycling"),
    VEHICLE("In vehicle"),
    UNKNOWN("Unknown"),
}

data class ActivityEvent(val timeMs: Long, val motion: MotionType)

data class Fix(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val accuracyM: Float,
    val speedMps: Float,
    val isGps: Boolean,
    val onWifi: Boolean,
)

data class SavedPlace(
    val id: Long,
    val name: String,
    val lat: Double,
    val lon: Double,
    val radiusM: Float,
)

/** placeId == null means "Away". */
data class PlaceSegment(val startMs: Long, val endMs: Long, val placeId: Long?) {
    val durationMs: Long get() = endMs - startMs
}

data class Stay(
    val startMs: Long,
    val endMs: Long,
    val placeId: Long?,
    val lat: Double,
    val lon: Double,
) {
    val durationMs: Long get() = endMs - startMs
}
