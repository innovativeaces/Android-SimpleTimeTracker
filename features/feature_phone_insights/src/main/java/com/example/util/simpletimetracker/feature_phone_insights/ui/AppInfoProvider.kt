package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.widget.ImageView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.LifecycleCoroutineScope
import com.example.util.simpletimetracker.feature_phone_insights.collector.UidPackageResolver
import com.example.util.simpletimetracker.feature_phone_insights.data.AppMetaEntity
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsRepository
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.example.util.simpletimetracker.feature_phone_insights.domain.CategoryMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** App name, real icon and category for any package, even ones uninstalled since. */
class AppInfoProvider private constructor(
    context: Context,
    private val meta: Map<String, AppMetaEntity>,
    private val overrides: Map<String, AppCategory>,
) {

    private val pm: PackageManager = context.applicationContext.packageManager
    private val iconSizePx = (ICON_DP * context.resources.displayMetrics.density).toInt()

    fun label(packageName: String): String {
        if (packageName == UidPackageResolver.OTHER_BUCKET) return "Other / System"
        meta[packageName]?.label?.let { return it }
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    fun category(packageName: String): AppCategory {
        return CategoryMapper.map(packageName, meta[packageName]?.systemCategory ?: -1, overrides[packageName])
    }

    fun hasOverride(packageName: String): Boolean = overrides.containsKey(packageName)

    private fun loadIcon(packageName: String): Bitmap? {
        iconCache.get(packageName)?.let { return it }
        return try {
            val drawable: Drawable = pm.getApplicationIcon(packageName)
            drawable.toBitmap(iconSizePx, iconSizePx).also { iconCache.put(packageName, it) }
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** Loads the real icon off the main thread and drops it in when ready. */
    fun bindIcon(view: ImageView, packageName: String, scope: LifecycleCoroutineScope) {
        view.tag = packageName
        iconCache.get(packageName)?.let {
            view.setImageDrawable(BitmapDrawable(view.resources, it))
            return
        }
        view.setImageResource(com.example.util.simpletimetracker.feature_phone_insights.R.drawable.ic_apps_24px)
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { loadIcon(packageName) }
            if (bitmap != null && view.tag == packageName) {
                view.setImageDrawable(BitmapDrawable(view.resources, bitmap))
            }
        }
    }

    companion object {
        private const val ICON_DP = 40
        private const val CACHE_SIZE = 150
        private val iconCache = LruCache<String, Bitmap>(CACHE_SIZE)

        suspend fun create(context: Context, repo: InsightsRepository): AppInfoProvider {
            return AppInfoProvider(context, repo.meta(), repo.overrides())
        }
    }
}
