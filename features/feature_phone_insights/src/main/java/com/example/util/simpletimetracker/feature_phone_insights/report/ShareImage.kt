package com.example.util.simpletimetracker.feature_phone_insights.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import com.example.util.simpletimetracker.feature_phone_insights.R
import java.io.File
import java.io.IOException

/** Renders the report to a PNG in the app cache and builds the share-sheet intent. */
object ShareImage {

    /** Returns null when the file could not be written. */
    fun createIntent(context: Context, content: ReportContent, isDark: Boolean): Intent? {
        val file = writePng(context, content, isDark) ?: return null
        val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, content.title)
            // clipData makes the share sheet show a reliable preview and grants the read permission to the target.
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Share report").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun writePng(context: Context, content: ReportContent, isDark: Boolean): File? {
        val logo = BitmapFactory.decodeResource(context.resources, R.drawable.sutra_logo_color)
        val bitmap = ShareCardRenderer.render(content, logo, isDark, loadIcons(context, content))
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        // Remove earlier cards so the cache never fills up; a new name avoids a stale cached preview.
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "sutra-report-${System.currentTimeMillis()}.png")
        return try {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
            file
        } catch (e: IOException) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    /** App icons for the top apps. Any failure for one app just means that row gets a letter tile. */
    private fun loadIcons(context: Context, content: ReportContent): Map<String, Bitmap> {
        val pm = context.packageManager
        val size = ShareCardRenderer.ICON_PX
        val result = HashMap<String, Bitmap>()
        content.apps.take(ShareCardRenderer.MAX_APPS).forEach { app ->
            if (app.packageName.isEmpty()) return@forEach
            try {
                result[app.packageName] = pm.getApplicationIcon(app.packageName).toBitmap(size, size)
            } catch (e: Exception) {
                // Uninstalled app or an icon the system will not give us: fall back to the letter tile.
            }
        }
        return result
    }

    private const val AUTHORITY_SUFFIX = ".provider"
    private const val DIR = "shared_reports"
    private const val PNG_QUALITY = 100
}
