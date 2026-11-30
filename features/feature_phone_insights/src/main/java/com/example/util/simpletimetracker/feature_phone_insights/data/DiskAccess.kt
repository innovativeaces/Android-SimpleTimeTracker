package com.example.util.simpletimetracker.feature_phone_insights.data

import android.os.StrictMode

/**
 * Tiny settings files must be read once on whichever thread asks first. Android's StrictMode
 * (on in debug builds) flags that first read on the main thread, so it is allowed here, and only here.
 * Everything heavier (database, usage stats, files, icons) is moved to background threads instead.
 */
object DiskAccess {

    fun <T> allowSmallRead(block: () -> T): T {
        val old = StrictMode.allowThreadDiskReads()
        try {
            return block()
        } finally {
            StrictMode.setThreadPolicy(old)
        }
    }

    fun <T> allowSmallWrite(block: () -> T): T {
        val old = StrictMode.allowThreadDiskWrites()
        try {
            return block()
        } finally {
            StrictMode.setThreadPolicy(old)
        }
    }
}
