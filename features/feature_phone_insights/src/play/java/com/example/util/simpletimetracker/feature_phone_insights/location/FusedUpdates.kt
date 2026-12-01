package com.example.util.simpletimetracker.feature_phone_insights.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * Play build: Google's fused location provider at balanced / low power. About every 15 minutes while standing still
 * (low power, city-block accuracy) and every 3 minutes while moving (balanced). Never high accuracy, so the battery
 * cost stays small. The F-Droid build has no Play Services and keeps using the platform LocationManager.
 */
object FusedUpdates {

    const val IS_SUPPORTED = true

    private const val STILL_INTERVAL_MS = 15 * 60_000L
    private const val MOVING_INTERVAL_MS = 3 * 60_000L
    private const val MIN_DISTANCE_M = 50f

    private var callback: LocationCallback? = null

    /** Returns false when the request could not be made, so the caller can fall back to the platform provider. */
    @SuppressLint("MissingPermission")
    fun start(context: Context, moving: Boolean, onLocation: (Location) -> Unit): Boolean {
        stop(context)
        return try {
            val request = LocationRequest.Builder(
                if (moving) Priority.PRIORITY_BALANCED_POWER_ACCURACY else Priority.PRIORITY_LOW_POWER,
                if (moving) MOVING_INTERVAL_MS else STILL_INTERVAL_MS,
            ).setMinUpdateDistanceMeters(MIN_DISTANCE_M).build()
            val newCallback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.locations.forEach(onLocation)
                }
            }
            LocationServices.getFusedLocationProviderClient(context.applicationContext)
                .requestLocationUpdates(request, newCallback, Looper.getMainLooper())
            callback = newCallback
            true
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalStateException) {
            false
        }
    }

    fun stop(context: Context) {
        val current = callback ?: return
        callback = null
        runCatching { LocationServices.getFusedLocationProviderClient(context.applicationContext).removeLocationUpdates(current) }
    }
}
