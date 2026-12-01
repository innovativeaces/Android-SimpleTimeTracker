package com.example.util.simpletimetracker.core.launcher

import android.app.Activity
import androidx.annotation.DrawableRes

/** Lets the main tab bar open the Sutra dashboard without depending on the Sutra feature module. */
interface SutraLauncher {

    @DrawableRes
    fun iconRes(): Int

    fun open(activity: Activity)
}
