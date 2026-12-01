package com.example.util.simpletimetracker.feature_phone_insights.motion

import android.content.Context

/** F-Droid build: no Play Services, so motion is estimated from location fixes instead. */
object ActivityRecognitionRegistrar {

    const val IS_SUPPORTED = false

    fun register(context: Context) = Unit

    fun unregister(context: Context) = Unit
}
