package com.example.util.simpletimetracker.feature_phone_insights.location

import android.content.Context
import android.location.Location

/** F-Droid build: no Play Services, so the platform LocationManager is used instead. */
@Suppress("UNUSED_PARAMETER")
object FusedUpdates {

    const val IS_SUPPORTED = false

    fun start(context: Context, moving: Boolean, onLocation: (Location) -> Unit): Boolean = false

    fun stop(context: Context) = Unit
}
