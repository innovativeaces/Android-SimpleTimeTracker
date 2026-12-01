package com.example.util.simpletimetracker.feature_phone_insights.report

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.example.util.simpletimetracker.feature_phone_insights.domain.EntryKind
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimelineEntry

/**
 * Draws the report as several 1080 x 1920 pages (WhatsApp-friendly, readable on a phone). Pure Canvas, nothing leaves
 * the phone. Rows are laid out first, then split into pages, so a long day simply gets more pages and nothing is cut.
 */
object DayReportPages {

    const val WIDTH = 1080
    const val HEIGHT = 1920
    const val ICON_PX = 72
    private const val PAD = 56
    private const val GAP = 32
    private const val LOGO = 96
    private const val FIRST_TOP = 0
    private const val NEXT_TOP = 120
    private const val FOOTER_H = 110
    private const val HEADER_H = 400
    private const val TILE_H = 190
    private const val TITLE_H = 110
    private const val ENTRY_BASE_H = 100
    private const val ENTRY_LINE_H = 40
    private const val APP_ROW_H = 120
    private const val TIME_COL = 340
    private const val BAR_W = 10
    private const val MAX_SUB_APPS = 3
    private const val SMALL_MS = 60_000L
    private const val SUMMARY_LINE_H = 78
    private const val SUMMARY_NAMES = 8

    private class Palette(val bg: Int, val card: Int, val ink: Int, val muted: Int, val chip: Int, val accent: Int)

    private val LIGHT = Palette(
        Color.parseColor("#F4F7FB"), Color.WHITE, Color.parseColor("#0B1B33"),
        Color.parseColor("#5B6B82"), Color.parseColor("#B9C8DC"), Color.parseColor("#00478F"),
    )
    private val DARK = Palette(
        Color.parseColor("#07162B"), Color.parseColor("#102640"), Color.parseColor("#EAF2FF"),
        Color.parseColor("#9FB2CC"), Color.parseColor("#2C4565"), Color.parseColor("#5EF9F6"),
    )
    private val BLUE = Color.parseColor("#00478F")
    private val INDIGO = Color.parseColor("#2E3192")
    private val CYAN = Color.parseColor("#5EF9F6")
    private val CATEGORY_COLORS = intArrayOf(
        Color.parseColor("#3D7BFF"), Color.parseColor("#26A69A"), Color.parseColor("#F2994A"), Color.parseColor("#9B5DE5"),
        Color.parseColor("#EF5350"), Color.parseColor("#66BB6A"), Color.parseColor("#EC407A"), Color.parseColor("#8D99AE"),
    )

    private class Row(val height: Int, val keepWithNext: Boolean = false, val draw: (Canvas, Paint, Int) -> Unit)

    fun render(report: DayReport, logo: Bitmap?, isDark: Boolean, icons: Map<String, Bitmap>): List<Bitmap> {
        val pal = if (isDark) DARK else LIGHT
        val rows = buildRows(report, logo, pal, icons)
        val pages = paginate(rows)
        return pages.mapIndexed { index, pageRows -> drawPage(report, pageRows, index, pages.size, pal) }
    }

    private fun paginate(rows: List<Row>): List<List<Row>> {
        val pages = mutableListOf<MutableList<Row>>()
        var current = mutableListOf<Row>()
        var used = 0
        fun limit(isFirst: Boolean) = HEIGHT - FOOTER_H - (if (isFirst) FIRST_TOP else NEXT_TOP)
        for ((i, row) in rows.withIndex()) {
            val need = row.height + if (row.keepWithNext) rows.getOrNull(i + 1)?.height ?: 0 else 0
            if (current.isNotEmpty() && used + need > limit(pages.isEmpty())) {
                pages += current
                current = mutableListOf()
                used = 0
            }
            current += row
            used += row.height
        }
        if (current.isNotEmpty() || pages.isEmpty()) pages += current
        return pages
    }

    private fun drawPage(report: DayReport, rows: List<Row>, index: Int, count: Int, pal: Palette): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = pal.bg
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        var y = if (index == 0) FIRST_TOP else NEXT_TOP
        if (index > 0) {
            text(canvas, paint, fit("Sutra  |  " + report.title, 30f, WIDTH - PAD * 2, bold = false), PAD.toFloat(), 70f, 30f, pal.muted)
        }
        rows.forEach { row ->
            row.draw(canvas, paint, y)
            y += row.height
        }
        text(canvas, paint, "Made privately on my phone with Sutra by iTechFixr", PAD.toFloat(), HEIGHT - 50f, 26f, pal.muted)
        val pageText = "Page ${index + 1} of $count"
        paint.textSize = 26f
        paint.typeface = Typeface.DEFAULT
        text(canvas, paint, pageText, WIDTH - PAD - paint.measureText(pageText), HEIGHT - 50f, 26f, pal.muted)
        return bitmap
    }

    private fun buildRows(report: DayReport, logo: Bitmap?, pal: Palette, icons: Map<String, Bitmap>): List<Row> {
        val rows = mutableListOf<Row>()
        rows += headerRow(report, logo)
        rows += tilesRow(report, pal)
        report.summary?.takeIf { !it.isEmpty }?.let { rows += summaryRow(it, pal, report.showTimes) }
        if (report.categories.isNotEmpty()) rows += categoryRow(report, pal)
        if (!report.hidden.isEmpty) rows += noteRow(report.hidden.text, pal)
        val entries = report.timeline
        if (entries.isNotEmpty()) {
            rows += sectionRow(if (report.isWeekly) "Day by day" else "Timeline", pal, keepWithNext = true)
            entries.forEach { rows += entryRow(it, report.showTimes, report.isWeekly, pal) }
        }
        if (report.apps.isNotEmpty()) {
            rows += sectionRow("Apps", pal, keepWithNext = true)
            report.apps.forEach { rows += appRow(it, icons[it.packageName], pal) }
        }
        if (report.alsoOpened.isNotEmpty()) rows += alsoOpenedRow(report, pal)
        if (entries.isEmpty() && report.apps.isEmpty()) rows += noteRow("Nothing recorded in this period yet.", pal)
        return rows
    }

    private fun headerRow(report: DayReport, logo: Bitmap?) = Row(HEADER_H) { c, p, top ->
        p.shader = LinearGradient(0f, top.toFloat(), WIDTH.toFloat(), (top + HEADER_H).toFloat(), BLUE, INDIGO, Shader.TileMode.CLAMP)
        c.drawRect(0f, top.toFloat(), WIDTH.toFloat(), (top + HEADER_H).toFloat(), p)
        p.shader = null
        logo?.let { c.drawBitmap(Bitmap.createScaledBitmap(it, LOGO, LOGO, true), PAD.toFloat(), top + 56f, null) }
        text(c, p, "Sutra", PAD + LOGO + 28f, top + 126f, 64f, Color.WHITE, bold = true)
        drawWrapped(c, report.title, PAD.toFloat(), top + 190f, WIDTH - PAD * 2, 40f, Color.WHITE, bold = true, maxLines = 2)
        report.updatedText?.let { text(c, p, it, PAD.toFloat(), top + 348f, 30f, CYAN) }
    }

    private fun tilesRow(report: DayReport, pal: Palette) = Row(TILE_H * 2 + GAP * 2) { c, p, top ->
        val w = (WIDTH - PAD * 2 - GAP) / 2f
        val y1 = top + GAP.toFloat()
        val y2 = y1 + TILE_H + GAP
        tile(c, p, PAD.toFloat(), y1, w, "SCREEN TIME", Formatters.duration(report.screenMs), pal)
        tile(c, p, PAD + w + GAP, y1, w, "UNLOCKS", report.unlocks.toString(), pal)
        val focus = if (report.focus.stretches == 0) "0" else "${report.focus.stretches} (${Formatters.duration(report.focus.totalMs)})"
        tile(c, p, PAD.toFloat(), y2, w, "FOCUS STRETCHES", focus, pal)
        tile(c, p, PAD + w + GAP, y2, w, "TIMERS TRACKED", Formatters.duration(report.trackedMs), pal)
    }

    private fun tile(c: Canvas, p: Paint, x: Float, y: Float, w: Float, label: String, value: String, pal: Palette) {
        p.color = pal.card
        c.drawRoundRect(RectF(x, y, x + w, y + TILE_H), 32f, 32f, p)
        text(c, p, label, x + 36f, y + 62f, 26f, pal.muted)
        text(c, p, fit(value, 56f, (w - 72).toInt(), bold = true), x + 36f, y + 140f, 56f, pal.ink, bold = true)
    }

    private fun summaryRow(s: com.example.util.simpletimetracker.feature_phone_insights.domain.DaySummary, pal: Palette, showTimes: Boolean): Row {
        val shown = s.offPhone.take(SUMMARY_NAMES)
        val more = s.offPhone.size - shown.size
        val height = 24 + 64 + 66 + shown.size * SUMMARY_LINE_H + (if (more > 0) 44 else 0) + 76 + 24
        return Row(height) { c, p, top ->
            val y = top + 8f
            p.color = pal.card
            c.drawRoundRect(RectF(PAD.toFloat(), y, (WIDTH - PAD).toFloat(), top + height - 8f), 32f, 32f, p)
            val x = PAD + 36f
            val w = WIDTH - PAD * 2 - 72
            summaryLine(c, p, x, y + 64f, w, "PHONE USE", Formatters.duration(s.phoneMs), pal)
            summaryLine(c, p, x, y + 130f, w, "OFF-PHONE ACTIVITIES", Formatters.duration(s.offPhoneMs), pal)
            var ly = y + 130f + 20f
            shown.forEach {
                drawWrapped(c, it.line(showTimes), x, ly + 38f, w, 28f, pal.muted, bold = false, maxLines = 2)
                ly += SUMMARY_LINE_H
            }
            if (more > 0) {
                text(c, p, "+$more more", x, ly + 34f, 28f, pal.muted)
                ly += 44f
            }
            summaryLine(c, p, x, ly + 62f, w, "NOT RECORDED", Formatters.duration(s.notRecordedMs), pal)
        }
    }

    private fun summaryLine(c: Canvas, p: Paint, x: Float, y: Float, width: Int, label: String, value: String, pal: Palette) {
        text(c, p, label, x, y, 26f, pal.muted)
        p.textSize = 40f
        p.typeface = Typeface.DEFAULT_BOLD
        text(c, p, value, x + width - p.measureText(value), y, 40f, pal.ink, bold = true)
    }

    private fun categoryRow(report: DayReport, pal: Palette): Row {
        val total = report.categories.sumOf { it.ms }.coerceAtLeast(1L)
        return Row(250) { c, p, top ->
            text(c, p, "Where the screen time went", PAD.toFloat(), top + 50f, 36f, pal.ink, bold = true)
            var x = PAD.toFloat()
            val barW = (WIDTH - PAD * 2).toFloat()
            report.categories.forEachIndexed { i, cat ->
                val w = barW * cat.ms / total
                p.color = CATEGORY_COLORS[i % CATEGORY_COLORS.size]
                c.drawRect(x, top + 76f, x + w, top + 112f, p)
                x += w
            }
            val legend = report.categories.take(6).joinToString("   ") { it.name + " " + Formatters.duration(it.ms) }
            drawWrapped(c, legend, PAD.toFloat(), top + 140f, WIDTH - PAD * 2, 28f, pal.muted, bold = false, maxLines = 3)
        }
    }

    private fun noteRow(message: String, pal: Palette) = Row(90) { c, p, top ->
        text(c, p, fit(message, 30f, WIDTH - PAD * 2, bold = false), PAD.toFloat(), top + 56f, 30f, pal.muted)
    }

    private fun sectionRow(title: String, pal: Palette, keepWithNext: Boolean) = Row(TITLE_H, keepWithNext) { c, p, top ->
        text(c, p, title, PAD.toFloat(), top + 76f, 42f, pal.ink, bold = true)
    }

    private fun entryRow(e: TimelineEntry, showTimes: Boolean, weekly: Boolean, pal: Palette): Row {
        val detail = detailLine(e)
        val appsLine = appsLine(e)
        val lines = listOf(detail, appsLine).count { it.isNotEmpty() }
        val height = ENTRY_BASE_H + lines * ENTRY_LINE_H
        return Row(height) { c, p, top ->
            val left = if (showTimes) {
                IndiaTime.timeShort(e.startMs) + " - " + IndiaTime.timeShort(e.endMs)
            } else if (weekly) {
                e.sideText
            } else {
                Formatters.duration(e.durationMs)
            }
            text(c, p, fit(left, 28f, TIME_COL - 20, bold = false), PAD.toFloat(), top + 56f, 28f, pal.muted)
            p.color = barColor(e, pal)
            c.drawRoundRect(RectF(PAD + TIME_COL.toFloat(), top + 14f, PAD + TIME_COL + BAR_W.toFloat(), top + height - 14f), 5f, 5f, p)
            val textX = (PAD + TIME_COL + BAR_W + 24).toFloat()
            val duration = Formatters.duration(e.durationMs)
            p.textSize = 34f
            p.typeface = Typeface.DEFAULT_BOLD
            val durW = p.measureText(duration)
            text(c, p, fit(e.title, 36f, (WIDTH - PAD - textX - durW - 24).toInt(), bold = true), textX, top + 56f, 36f, pal.ink, bold = true)
            text(c, p, duration, WIDTH - PAD - durW, top + 56f, 34f, pal.accent, bold = true)
            var y = top + 56f + ENTRY_LINE_H
            if (detail.isNotEmpty()) {
                text(c, p, fit(detail, 28f, (WIDTH - PAD - textX).toInt(), bold = false), textX, y, 28f, pal.muted)
                y += ENTRY_LINE_H
            }
            if (appsLine.isNotEmpty()) text(c, p, fit(appsLine, 28f, (WIDTH - PAD - textX).toInt(), bold = false), textX, y, 28f, pal.muted)
        }
    }

    private fun detailLine(e: TimelineEntry): String {
        val parts = mutableListOf<String>()
        if (e.running) parts += "Running now"
        if (e.tags.isNotEmpty()) parts += e.tags.joinToString(", ")
        if (e.comment.isNotEmpty()) parts += e.comment.replace('\n', ' ')
        return parts.joinToString("  |  ")
    }

    private fun appsLine(e: TimelineEntry): String {
        if (e.kind != EntryKind.ACTIVITY && e.kind != EntryKind.PHONE) return ""
        val shown = e.apps.filter { it.ms >= SMALL_MS }
        if (shown.isEmpty()) return ""
        val head = shown.take(MAX_SUB_APPS).joinToString("  ") { it.name + " " + Formatters.duration(it.ms) }
        val more = shown.size - MAX_SUB_APPS
        val prefix = if (e.kind == EntryKind.ACTIVITY) "Phone: " else ""
        return prefix + head + if (more > 0) "  +$more more" else ""
    }

    private fun barColor(e: TimelineEntry, pal: Palette): Int = when (e.kind) {
        EntryKind.ACTIVITY -> if (e.colorArgb != 0) e.colorArgb or ALPHA_OPAQUE else pal.accent
        EntryKind.PHONE -> CATEGORY_COLORS[0]
        EntryKind.PLACE -> CATEGORY_COLORS[5]
        EntryKind.NO_DATA -> pal.chip
    }

    private fun appRow(app: DayApp, icon: Bitmap?, pal: Palette) = Row(APP_ROW_H) { c, p, top ->
        val iconTop = top + (APP_ROW_H - ICON_PX) / 2f
        val rect = RectF(PAD.toFloat(), iconTop, PAD + ICON_PX.toFloat(), iconTop + ICON_PX)
        if (icon != null) {
            c.drawBitmap(icon, null, rect, null)
        } else {
            p.color = pal.chip
            c.drawRoundRect(rect, 16f, 16f, p)
            val letter = app.name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
            p.color = pal.ink
            p.textSize = ICON_PX * 0.5f
            p.typeface = Typeface.DEFAULT_BOLD
            c.drawText(letter, rect.centerX() - p.measureText(letter) / 2f, rect.centerY() + p.textSize * 0.35f, p)
        }
        val textX = (PAD + ICON_PX + 24).toFloat()
        val duration = Formatters.duration(app.totalMs)
        p.textSize = 36f
        p.typeface = Typeface.DEFAULT_BOLD
        val durW = p.measureText(duration)
        text(c, p, fit(app.name, 36f, (WIDTH - PAD - textX - durW - 24).toInt(), bold = true), textX, top + 52f, 36f, pal.ink, bold = true)
        text(c, p, duration, WIDTH - PAD - durW, top + 52f, 36f, pal.accent, bold = true)
        val opens = if (app.opens == 1) "1 open" else "${app.opens} opens"
        text(c, p, app.category + "  |  " + opens, textX, top + 92f, 26f, pal.muted)
    }

    private fun alsoOpenedRow(report: DayReport, pal: Palette): Row {
        val names = "Also opened (under 1 min): " + report.alsoOpened.joinToString(", ") { it.name }
        val lines = estimateLines(names)
        return Row(60 + lines * 38 + 40) { c, _, top ->
            drawWrapped(c, names, PAD.toFloat(), top + 40f, WIDTH - PAD * 2, 28f, pal.muted, bold = false, maxLines = MAX_ALSO_LINES)
        }
    }

    private fun estimateLines(text: String): Int =
        (text.length * 15 / (WIDTH - PAD * 2) + 1).coerceIn(1, MAX_ALSO_LINES)

    private fun fit(value: String, size: Float, maxWidth: Int, bold: Boolean): String {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        return TextUtils.ellipsize(value, paint, maxWidth.toFloat(), TextUtils.TruncateAt.END).toString()
    }

    private fun drawWrapped(c: Canvas, value: String, x: Float, y: Float, width: Int, size: Float, color: Int, bold: Boolean, maxLines: Int) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val layout = StaticLayout.Builder.obtain(value, 0, value.length, tp, width)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(x, y - size)
        layout.draw(c)
        c.restore()
    }

    private fun text(c: Canvas, p: Paint, s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false) {
        p.color = color
        p.textSize = size
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(s, x, y, p)
    }

    private const val ALPHA_OPAQUE = 0xFF000000.toInt()
    private const val MAX_ALSO_LINES = 4
}
