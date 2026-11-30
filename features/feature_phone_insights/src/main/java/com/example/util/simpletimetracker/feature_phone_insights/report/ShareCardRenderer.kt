package com.example.util.simpletimetracker.feature_phone_insights.report

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters

/** Draws the branded 1080px-wide share card. Pure Canvas, nothing leaves the phone. */
object ShareCardRenderer {

    fun render(content: ReportContent, logo: Bitmap?): Bitmap {
        val topApps = content.apps.take(MAX_APPS)
        val height = HEADER_H + STATS_H + CHART_H + TITLE_H + topApps.size * ROW_H + FOOTER_H
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = BG
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), height.toFloat(), paint)
        var y = drawHeader(canvas, paint, content, logo)
        y = drawStats(canvas, paint, content, y)
        y = drawChart(canvas, paint, content.dailyBars, y)
        y = drawApps(canvas, paint, topApps, y)
        drawFooter(canvas, paint, y)
        return bitmap
    }

    private fun drawHeader(c: Canvas, p: Paint, content: ReportContent, logo: Bitmap?): Int {
        p.shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEADER_H.toFloat(), BLUE, INDIGO, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, WIDTH.toFloat(), HEADER_H.toFloat(), p)
        p.shader = null
        logo?.let { c.drawBitmap(Bitmap.createScaledBitmap(it, LOGO, LOGO, true), PAD.toFloat(), 56f, null) }
        text(c, p, "Sutra", PAD + LOGO + 28f, 126f, 64f, Color.WHITE, bold = true)
        text(c, p, content.title, PAD.toFloat(), 232f, 44f, Color.WHITE, bold = true)
        text(c, p, content.periodText, PAD.toFloat(), 284f, 34f, CYAN)
        return HEADER_H
    }

    private fun drawStats(c: Canvas, p: Paint, content: ReportContent, top: Int): Int {
        val w = (WIDTH - PAD * 2 - GAP) / 2f
        tile(c, p, PAD.toFloat(), top + 40f, w, "SCREEN TIME", content.totalScreenText)
        tile(c, p, PAD + w + GAP, top + 40f, w, "UNLOCKS", content.unlocks.toString())
        return top + STATS_H
    }

    private fun tile(c: Canvas, p: Paint, x: Float, y: Float, w: Float, label: String, value: String) {
        p.color = CARD
        c.drawRoundRect(RectF(x, y, x + w, y + TILE_H), 32f, 32f, p)
        text(c, p, label, x + 36f, y + 70f, 28f, MUTED)
        text(c, p, value, x + 36f, y + 154f, 64f, INK, bold = true)
    }

    private fun drawChart(c: Canvas, p: Paint, bars: List<Pair<String, Long>>, top: Int): Int {
        if (bars.isEmpty()) return top + CHART_H
        val max = bars.maxOf { it.second }.coerceAtLeast(1L)
        val slot = (WIDTH - PAD * 2f) / bars.size
        val baseline = top + CHART_H - 70f
        val maxBar = CHART_H - 150f
        bars.forEachIndexed { i, (label, ms) ->
            val barH = (maxBar * ms / max).coerceAtLeast(6f)
            val left = PAD + slot * i + slot * 0.18f
            p.color = if (i == bars.lastIndex) BLUE else CHART_MUTED
            c.drawRoundRect(RectF(left, baseline - barH, left + slot * 0.64f, baseline), 14f, 14f, p)
            text(c, p, label, left, baseline + 44f, 26f, MUTED)
        }
        return top + CHART_H
    }

    private fun drawApps(c: Canvas, p: Paint, apps: List<ReportApp>, top: Int): Int {
        text(c, p, "Top apps", PAD.toFloat(), top + 70f, 40f, INK, bold = true)
        var y = top + TITLE_H
        apps.forEach { app ->
            text(c, p, app.name.take(NAME_CHARS), PAD.toFloat(), y + 44f, 36f, INK, bold = true)
            text(c, p, app.category, PAD.toFloat(), y + 84f, 26f, MUTED)
            val d = Formatters.duration(app.totalMs)
            p.textSize = 36f
            p.typeface = Typeface.DEFAULT_BOLD
            text(c, p, d, WIDTH - PAD - p.measureText(d), y + 60f, 36f, BLUE, bold = true)
            y += ROW_H
        }
        return y
    }

    private fun drawFooter(c: Canvas, p: Paint, top: Int) {
        text(c, p, "Made privately on my phone with Sutra by iTechFixr", PAD.toFloat(), top + 80f, 28f, MUTED)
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
    private const val MAX_APPS = 8
    private const val NAME_CHARS = 28
    private val BG = Color.parseColor("#F4F7FB")
    private val CARD = Color.WHITE
    private val INK = Color.parseColor("#0B1B33")
    private val MUTED = Color.parseColor("#6B7A90")
    private val CHART_MUTED = Color.parseColor("#B9C8DC")
    private val BLUE = Color.parseColor("#00478F")
    private val INDIGO = Color.parseColor("#2E3192")
    private val CYAN = Color.parseColor("#5EF9F6")
}
