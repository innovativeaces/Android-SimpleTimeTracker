package com.example.util.simpletimetracker.feature_phone_insights.data

import android.content.Context
import android.content.Intent
import android.view.inputmethod.InputMethodManager

/** Packages that are not left out by name alone: this phone's home app, its enabled keyboards and Sutra itself. */
object IgnoredApps {

    private const val REFRESH_MS = 30 * 60_000L

    @Volatile
    private var cached: Set<String> = emptySet()

    @Volatile
    private var cachedAtMs = 0L

    /** Does a few package-manager lookups, so call it off the main thread. */
    fun get(context: Context): Set<String> {
        val now = System.currentTimeMillis()
        if (cachedAtMs != 0L && now - cachedAtMs < REFRESH_MS) return cached
        val app = context.applicationContext
        val result = HashSet<String>()
        result += app.packageName
        runCatching {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            app.packageManager.queryIntentActivities(home, 0).forEach { result += it.activityInfo.packageName }
        }
        runCatching {
            val imm = app.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { result += it.packageName }
        }
        cached = result
        cachedAtMs = now
        return result
    }
}
