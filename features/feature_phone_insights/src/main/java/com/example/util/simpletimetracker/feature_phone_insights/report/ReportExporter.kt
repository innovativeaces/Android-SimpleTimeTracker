package com.example.util.simpletimetracker.feature_phone_insights.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import java.io.OutputStream
import java.time.LocalDate

data class ReportApp(
    val name: String,
    val category: String,
    val totalMs: Long,
    val opens: Int,
    /** Used only to look up the app icon for the share card; empty means "use the letter tile". */
    val packageName: String = "",
)

data class ReportCsvRow(val date: LocalDate, val packageName: String, val appName: String, val category: String, val minutes: Long)

data class ReportContent(
    val title: String,
    val periodText: String,
    val totalScreenText: String,
    val unlocks: Int,
    val insights: List<String>,
    val apps: List<ReportApp>,
    val dailyBars: List<Pair<String, Long>> = emptyList(),
)

/** Builds the CSV and PDF files. Both are written only when the user picks a place to save. */
object ReportExporter {

    fun csv(rows: List<ReportCsvRow>): String {
        val sb = StringBuilder("date,package,app,category,minutes\n")
        rows.sortedWith(compareBy({ it.date }, { it.appName })).forEach {
            sb.append(it.date).append(',').append(escape(it.packageName)).append(',')
                .append(escape(it.appName)).append(',').append(escape(it.category)).append(',')
                .append(it.minutes).append('\n')
        }
        return sb.toString()
    }

    private fun escape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        return if (needsQuotes) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }

    fun writePdf(content: ReportContent, out: OutputStream) {
        val doc = PdfDocument()
        val writer = PageWriter(doc)
        writer.header(content.title, content.periodText)
        writer.line("Screen time: ${content.totalScreenText}   Unlocks: ${content.unlocks}", BODY, bold = true)
        writer.gap()
        writer.line("Insights", HEADING, bold = true)
        content.insights.forEach { writer.line("• $it", BODY) }
        writer.gap()
        writer.line("Apps", HEADING, bold = true)
        content.apps.take(MAX_APPS).forEach {
            writer.line("${it.name}  (${it.category})   ${Formatters.duration(it.totalMs)}   ${it.opens} opens", BODY)
        }
        writer.line("Generated on this phone. Not shared with anyone.", SMALL, muted = true)
        writer.finish()
        doc.writeTo(out)
        doc.close()
    }

    private class PageWriter(private val doc: PdfDocument) {
        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private var y = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun header(title: String, period: String) {
            startPage()
            val canvas = page!!.canvas
            paint.color = BRAND_BLUE
            canvas.drawRect(0f, 0f, PAGE_W.toFloat(), HEADER_H, paint)
            paint.color = Color.WHITE
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = TITLE
            canvas.drawText(title, MARGIN, 44f, paint)
            paint.typeface = Typeface.DEFAULT
            paint.textSize = BODY
            canvas.drawText(period, MARGIN, 66f, paint)
            y = HEADER_H + 30f
        }

        fun line(text: String, size: Float, bold: Boolean = false, muted: Boolean = false) {
            if (page == null || y > PAGE_H - MARGIN) {
                finishPage()
                startPage()
                y = MARGIN
            }
            paint.color = if (muted) Color.GRAY else Color.BLACK
            paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.textSize = size
            page!!.canvas.drawText(text.take(MAX_CHARS), MARGIN, y, paint)
            y += size + LINE_GAP
        }

        fun gap() {
            y += GAP
        }

        fun finish() = finishPage()

        private fun startPage() {
            pageNumber++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create())
        }

        private fun finishPage() {
            page?.let { doc.finishPage(it) }
            page = null
        }
    }

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 40f
    private const val HEADER_H = 90f
    private const val TITLE = 24f
    private const val HEADING = 16f
    private const val BODY = 12f
    private const val SMALL = 10f
    private const val LINE_GAP = 6f
    private const val GAP = 14f
    private const val MAX_APPS = 40
    private const val MAX_CHARS = 90
    private val BRAND_BLUE = Color.parseColor("#00478F")
}
