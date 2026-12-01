package com.example.util.simpletimetracker.feature_phone_insights.report

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import com.example.util.simpletimetracker.feature_phone_insights.R
import java.io.File
import java.io.IOException

/** Writes the report pages to the app cache and hands them to WhatsApp (or any app the person picks). */
object ReportShare {

    private const val DIR = "shared_reports"
    private const val AUTHORITY_SUFFIX = ".provider"
    private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    /** Renders the pages and writes them as PNG files. Returns an empty list when nothing could be written. */
    fun renderAndWrite(context: Context, report: DayReport, isDark: Boolean): List<File> {
        val pages = renderPages(context, report, isDark)
        return try {
            writePng(context, pages)
        } finally {
            pages.forEach { it.recycle() }
        }
    }

    fun renderPages(context: Context, report: DayReport, isDark: Boolean): List<Bitmap> {
        val logo = BitmapFactory.decodeResource(context.resources, R.drawable.sutra_logo_color)
        return DayReportPages.render(report, logo, isDark, loadIcons(context, report))
    }

    fun writePng(context: Context, pages: List<Bitmap>): List<File> {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        // Earlier files go first so the cache never fills up and a stale preview is never shown.
        dir.listFiles()?.forEach { it.delete() }
        val stamp = System.currentTimeMillis()
        return try {
            pages.mapIndexed { i, bitmap ->
                File(dir, "sutra-report-$stamp-${i + 1}.png").also { file ->
                    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
                }
            }
        } catch (e: IOException) {
            emptyList()
        }
    }

    /** Optional second share: the same pages as one PDF. */
    fun writePdf(pages: List<Bitmap>, out: java.io.OutputStream) {
        val doc = PdfDocument()
        pages.forEachIndexed { i, bitmap ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, i + 1).create())
            page.canvas.drawBitmap(bitmap, 0f, 0f, null)
            doc.finishPage(page)
        }
        doc.writeTo(out)
        doc.close()
    }

    fun copyCaption(context: Context, caption: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Sutra report", caption))
    }

    /** WhatsApp first, then WhatsApp Business, then the normal share sheet. The person picks the chat and taps Send. */
    fun shareIntent(context: Context, files: List<File>, caption: String): Intent {
        val uris = ArrayList(files.map { FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, it) })
        val send = buildSend(uris, caption)
        val installed = WHATSAPP_PACKAGES.firstOrNull { isInstalled(context, it) }
        if (installed != null) return send.setPackage(installed)
        return Intent.createChooser(send, "Share report").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun buildSend(uris: ArrayList<Uri>, caption: String): Intent {
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        send.type = "image/png"
        send.putExtra(Intent.EXTRA_TEXT, caption)
        val clip = ClipData.newRawUri(null, uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        send.clipData = clip
        return send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun isInstalled(context: Context, packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** App icons for the rows. A failure for one app just means that row gets a letter tile. */
    private fun loadIcons(context: Context, report: DayReport): Map<String, Bitmap> {
        val pm = context.packageManager
        val result = HashMap<String, Bitmap>()
        report.apps.forEach { app ->
            if (app.packageName.isEmpty() || app.packageName.startsWith(Redactor.CATEGORY_PREFIX)) return@forEach
            try {
                result[app.packageName] = pm.getApplicationIcon(app.packageName).toBitmap(DayReportPages.ICON_PX, DayReportPages.ICON_PX)
            } catch (e: Exception) {
                // Uninstalled app or an icon the system will not give us.
            }
        }
        return result
    }

    private const val PNG_QUALITY = 100
}
