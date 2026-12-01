package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.net.Uri
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.InsightGenerator
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSplit
import com.example.util.simpletimetracker.feature_phone_insights.domain.WeekSummary
import com.example.util.simpletimetracker.feature_phone_insights.domain.ScreenStatsCalculator
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportApp
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportContent
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportCsvRow
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportExporter
import com.example.util.simpletimetracker.feature_phone_insights.report.ShareImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

data class ReportData(
    val content: ReportContent,
    val csvRows: List<ReportCsvRow>,
    val todayText: String,
    val todayUnlocks: Int,
)

/** Daily summary, weekly insights in plain language, and PDF / CSV export. */
class ReportFragment : ScreenFragment<ReportData>() {

    override val screenTitle: String = "Weekly report"
    override val usesRange: Boolean = false

    private var current: ReportData? = null

    private val savePdf = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let {
            write(it) { out ->
                current?.let { d ->
                    ReportExporter.writePdf(d.content, out)
                    true
                } ?: false
            }
        }
    }

    private val saveCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let {
            write(it) { out ->
                current?.let { d ->
                    out.write(ReportExporter.csv(d.csvRows).toByteArray())
                    true
                } ?: false
            }
        }
    }

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): ReportData {
        val ctx = requireContext().applicationContext
        val info = AppInfoProvider.create(ctx, repo)
        val today = TimeSplit.startOfDay(nowMs, zone)
        val tomorrow = TimeSplit.startOfDay(Instant.ofEpochMilli(today).atZone(zone).toLocalDate().plusDays(1), zone)
        fun dayStart(back: Long) = TimeSplit.startOfDay(Instant.ofEpochMilli(today).atZone(zone).toLocalDate().minusDays(back), zone)
        val weekFrom = dayStart(DAYS_BACK)
        val prevFrom = dayStart(2 * DAYS_BACK + 1)
        val thirtyFrom = dayStart(CSV_DAYS - 1)
        val week = repo.snapshot(weekFrom, tomorrow, nowMs, zone)
        val prev = repo.snapshot(prevFrom, weekFrom, nowMs, zone)
        val day = repo.snapshot(today, tomorrow, nowMs, zone)
        val thirty = repo.snapshot(thirtyFrom, tomorrow, nowMs, zone)

        val insights = InsightGenerator.generate(summary(week, info, nowMs, weekFrom, tomorrow), summary(prev, info, nowMs, prevFrom, weekFrom).takeIf { it.totalMs > 0 })
        val content = ReportContent(
            title = getString(R.string.pi_t_weekly_report),
            periodText = "${Formatters.date(weekFrom)} to ${Formatters.date(today)}",
            totalScreenText = Formatters.duration(week.screen.totalScreenMs),
            unlocks = week.screen.unlocks,
            insights = insights,
            apps = week.apps.map { ReportApp(info.label(it.packageName), info.category(it.packageName).label, it.totalMs, it.opens, it.packageName) },
            dailyBars = dailyBars(week, weekFrom, nowMs),
        )
        val csv = thirty.apps.flatMap { app ->
            app.perDayMs.map { (date, ms) ->
                ReportCsvRow(date, app.packageName, info.label(app.packageName), info.category(app.packageName).label, ms / MIN_MS)
            }
        }
        return ReportData(content, csv, Formatters.duration(day.screen.totalScreenMs), day.screen.unlocks)
    }

    private fun dailyBars(
        snap: com.example.util.simpletimetracker.feature_phone_insights.data.UsageSnapshot,
        fromMs: Long,
        nowMs: Long,
    ): List<Pair<String, Long>> {
        val start = Instant.ofEpochMilli(fromMs).atZone(zone).toLocalDate()
        // Same calculator as the dashboard, so the report bars always match what the dashboard shows.
        return (0..DAYS_BACK).map { i ->
            val d = start.plusDays(i)
            val dayFrom = TimeSplit.startOfDay(d, zone)
            val dayTo = TimeSplit.startOfDay(d.plusDays(1), zone)
            val total = ScreenStatsCalculator.calculate(snap.screenEvents, snap.sessions, dayFrom, dayTo, nowMs, zone).totalScreenMs
            d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.LOCALE) to total
        }
    }

    private fun summary(snap: com.example.util.simpletimetracker.feature_phone_insights.data.UsageSnapshot, info: AppInfoProvider, nowMs: Long, from: Long, to: Long): WeekSummary {
        val perApp = snap.apps.associate { info.label(it.packageName) to it.totalMs }
        return WeekSummary(
            totalMs = snap.screen.totalScreenMs,
            unlocks = snap.screen.unlocks,
            perAppMs = perApp,
            hourlyMs = snap.screen.hourlyMs,
            longestGapMs = ScreenStatsCalculator.longestGapMs(snap.screen.intervals, maxOf(from, snap.screen.firstUseMs ?: from), minOf(to, nowMs)),
        )
    }

    override fun render(data: ReportData, container: LinearLayout) {
        current = data
        val today = ui.card(container, getString(R.string.pi_t_today))
        today.addView(
            Widgets.tileRow(
                ui,
                Widgets.statTile(ui, getString(R.string.pi_t_screen_time), data.todayText),
                Widgets.statTile(ui, getString(R.string.pi_t_unlocks), data.todayUnlocks.toString()),
            ),
        )
        val week = ui.card(container, getString(R.string.pi_t_this_week), data.content.periodText)
        week.addView(
            Widgets.tileRow(
                ui,
                Widgets.statTile(ui, getString(R.string.pi_t_screen_time), data.content.totalScreenText),
                Widgets.statTile(ui, getString(R.string.pi_t_unlocks), data.content.unlocks.toString()),
            ),
        )
        val insights = ui.card(container, getString(R.string.pi_t_what_stands_out))
        data.content.insights.forEachIndexed { i, line ->
            if (i > 0) insights.addView(ui.spacer(Ui.SPACE_2))
            val row = LinearLayout(requireContext())
            row.addView(ui.icon(R.drawable.ic_sentiment_satisfied_24px, 20, ui.accent))
            row.addView(
                ui.text(line, Ui.BODY).apply {
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(Ui.SPACE_2 + 4) }
                },
            )
            insights.addView(row)
        }
        val export = ui.card(container, getString(R.string.pi_t_share_and_export), getString(R.string.pi_t_everything_is_made_on_this_phone))
        export.addView(ui.primaryButton(getString(R.string.pi_t_share_as_image)) { shareImage() })
        export.addView(ui.spacer(Ui.SPACE_2))
        export.addView(ui.textButton(getString(R.string.pi_t_save_pdf_report)) { savePdf.launch("sutra-weekly-report.pdf") })
        export.addView(ui.spacer(Ui.SPACE_2))
        export.addView(ui.textButton(getString(R.string.pi_t_save_csv_last_30_days)) { saveCsv.launch("sutra-app-usage.csv") })
    }

    private fun shareImage() {
        val data = current ?: return
        val appCtx = requireContext().applicationContext
        val isDark = ui.isDark
        viewLifecycleOwner.lifecycleScope.launch {
            val intent = withContext(Dispatchers.Default) { ShareImage.createIntent(appCtx, data.content, isDark) }
            if (intent == null) {
                Toast.makeText(requireContext(), getString(R.string.pi_t_could_not_create_the_image), Toast.LENGTH_SHORT).show()
            } else {
                startActivity(intent)
            }
        }
    }

    /** [block] returns true only when it really wrote the file; otherwise the empty file is removed and no success is shown. */
    private fun write(uri: Uri, block: (java.io.OutputStream) -> Boolean) {
        val resolver = requireContext().contentResolver
        viewLifecycleOwner.lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                val written = try {
                    resolver.openOutputStream(uri)?.use(block) == true
                } catch (e: java.io.IOException) {
                    false
                }
                if (!written) runCatching { android.provider.DocumentsContract.deleteDocument(resolver, uri) }
                written
            }
            Toast.makeText(requireContext(), if (ok) getString(R.string.pi_t_saved) else getString(R.string.pi_t_could_not_save_the_file_open), Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val DAYS_BACK = 6L
        const val CSV_DAYS = 30L
        const val MIN_MS = 60_000L
    }
}
