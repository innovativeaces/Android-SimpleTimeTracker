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
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters

/** Draws the branded 1080px-wide share card. Pure Canvas, nothing leaves the phone. */
object ShareCardRenderer {

    fun render(
        content: ReportContent,
        logo: Bitmap?,
        isDark: Boolean = false,
        icons: Map<String, Bitmap> = emptyMap(),
    ): Bitmap {
        val pal = if (isDark) DARK else LIGHT
        val topApps = content.apps.take(MAX_APPS)
        val insights = content.insights.take(MAX_INSIGHTS)
        val insightsH = if (insights.isEmpty()) 0 else TITLE_H + insights.size * INSIGHT_ROW_H
        val height = HEADER_H + STATS_H + CHART_H + insightsH + TITLE_H + topApps.size * ROW_H + FOOTER_H
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = pal.bg
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), height.toFloat(), paint)
        var y = drawHeader(canvas, paint, content, logo)
        y = drawStats(canvas, paint, content, y, pal)
        y = drawChart(canvas, paint, content.dailyBars, y, pal)
        y = drawInsights(canvas, insights, y, pal)
        y = drawApps(canvas, paint, topApps, y, pal, icons)
        drawFooter(canvas, paint, y, pal)
        return bitmap
    }

    private fun drawHeader(c: Canvas, p: Paint, content: ReportContent, logo: Bitmap?): Int {
        p.shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEADER_H.toFloat(), BLUE, INDIGO, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, WIDTH.toFloat(), HEADER_H.toFloat(), p)
        p.shader = null
        logo?.let { c.drawBitmap(Bitmap.createScaledBitmap(it, LOGO, LOGO, true), PAD.toFloat(), 56f, null) }
        text(c, p, "Sutra", PAD + LOGO + 28f, 126f, 64f, Color.WHITE, bold = true)
        // The title no longer repeats the app name.
        text(c, p, content.title, PAD.toFloat(), 232f, 44f, Color.WHITE, bold = true)
        text(c, p, content.periodText, PAD.toFloat(), 284f, 34f, CYAN)
        return HEADER_H
    }

    private fun drawStats(c: Canvas, p: Paint, content: ReportContent, top: Int, pal: Palette): Int {
        val w = (WIDTH - PAD * 2 - GAP) / 2f
        tile(c, p, PAD.toFloat(), top + 40f, w, "SCREEN TIME", content.totalScreenText, pal)
        tile(c, p, PAD + w + GAP, top + 40f, w, "UNLOCKS", content.unlocks.toString(), pal)
        return top + STATS_H
    }

    private fun tile(c: Canvas, p: Paint, x: Float, y: Float, w: Float, label: String, value: String, pal: Palette) {
        p.color = pal.card
        c.drawRoundRect(RectF(x, y, x + w, y + TILE_H), 32f, 32f, p)
        text(c, p, label, x + 36f, y + 70f, 28f, pal.muted)
        text(c, p, value, x + 36f, y + 154f, 64f, pal.ink, bold = true)
    }

    private fun drawChart(c: Canvas, p: Paint, bars: List<Pair<String, Long>>, top: Int, pal: Palette): Int {
        if (bars.isEmpty()) return top + CHART_H
        val max = bars.maxOf { it.second }.coerceAtLeast(1L)
        val slot = (WIDTH - PAD * 2f) / bars.size
        val baseline = top + CHART_H - 70f
        val maxBar = CHART_H - 150f
        bars.forEachIndexed { i, (label, ms) ->
            val barH = (maxBar * ms / max).coerceAtLeast(6f)
            val left = PAD + slot * i + slot * 0.18f
            p.color = if (i == bars.lastIndex) pal.accent else pal.chartMuted
            c.drawRoundRect(RectF(left, baseline - barH, left + slot * 0.64f, baseline), 14f, 14f, p)
            p.textSize = 26f
            p.typeface = Typeface.DEFAULT
            val labelX = left + slot * 0.32f - p.measureText(label) / 2f
            text(c, p, label, labelX, baseline + 44f, 26f, pal.muted)
        }
        return top + CHART_H
    }

    private fun drawInsights(c: Canvas, insights: List<String>, top: Int, pal: Palette): Int {
        if (insights.isEmpty()) return top
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        text(c, p, "What stands out", PAD.toFloat(), top + 70f, 40f, pal.ink, bold = true)
        var y = top + TITLE_H
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.ink
            textSize = 32f
        }
        insights.forEach { line ->
            p.color = pal.accent
            c.drawCircle(PAD + 10f, y + 24f, 8f, p)
            val layout = StaticLayout.Builder.obtain(line, 0, line.length, tp, WIDTH - PAD * 2 - 40)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            c.save()
            c.translate(PAD + 36f, y.toFloat())
            layout.draw(c)
            c.restore()
            y += INSIGHT_ROW_H
        }
        return y
    }

    private fun drawApps(c: Canvas, p: Paint, apps: List<ReportApp>, top: Int, pal: Palette, icons: Map<String, Bitmap>): Int {
        text(c, p, "Top apps", PAD.toFloat(), top + 70f, 40f, pal.ink, bold = true)
        var y = top + TITLE_H
        apps.forEach { app ->
            drawAppIcon(c, p, app, icons[app.packageName], y + (ROW_H - ICON_PX) / 2f, pal)
            val textX = (PAD + ICON_PX + ICON_GAP).toFloat()
            text(c, p, app.name.take(NAME_CHARS), textX, y + 44f, 36f, pal.ink, bold = true)
            text(c, p, app.category, textX, y + 84f, 26f, pal.muted)
            val d = Formatters.duration(app.totalMs)
            p.textSize = 36f
            p.typeface = Typeface.DEFAULT_BOLD
            text(c, p, d, WIDTH - PAD - p.measureText(d), y + 60f, 36f, pal.accent, bold = true)
            y += ROW_H
        }
        return y
    }

    /** Real app icon when we have it, otherwise a rounded tile with the first letter of the app name. */
    private fun drawAppIcon(c: Canvas, p: Paint, app: ReportApp, icon: Bitmap?, top: Float, pal: Palette) {
        val left = PAD.toFloat()
        val rect = RectF(left, top, left + ICON_PX, top + ICON_PX)
        if (icon != null) {
            c.drawBitmap(icon, null, rect, null)
            return
        }
        p.shader = null
        p.color = pal.chartMuted
        c.drawRoundRect(rect, ICON_RADIUS, ICON_RADIUS, p)
        val letter = app.name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
        p.color = pal.ink
        p.textSize = ICON_PX * 0.5f
        p.typeface = Typeface.DEFAULT_BOLD
        c.drawText(letter, rect.centerX() - p.measureText(letter) / 2f, rect.centerY() + p.textSize * 0.35f, p)
    }

    private fun drawFooter(c: Canvas, p: Paint, top: Int, pal: Palette) {
        text(c, p, "Made privately on my phone with Sutra by iTechFixr", PAD.toFloat(), top + 80f, 28f, pal.muted)
    }

    private fun text(c: Canvas, p: Paint, s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false) {
        p.color = color
        p.textSize = size
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(s, x, y, p)
    }

    const val WIDTH = 1080
    private const val PAD = 56
    private const val GAP = 32
    private const val LOGO = 96
    private const val HEADER_H = 340
    private const val STATS_H = 280
    private const val TILE_H = 200f
    private const val CHART_H = 360
    private const val TITLE_H = 120
    private const val ROW_H = 120
    private const val FOOTER_H = 130

    /** Memory guard for the long weekly picture only. The daily report uses paged output with no app cap. */
    const val MAX_APPS = 40
    const val ICON_PX = 72
    private const val ICON_GAP = 20
    private const val ICON_RADIUS = 16f
    private const val MAX_INSIGHTS = 3
    private const val INSIGHT_ROW_H = 100
    private const val NAME_CHARS = 28
    private class Palette(val bg: Int, val card: Int, val ink: Int, val muted: Int, val chartMuted: Int, val accent: Int)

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
}
