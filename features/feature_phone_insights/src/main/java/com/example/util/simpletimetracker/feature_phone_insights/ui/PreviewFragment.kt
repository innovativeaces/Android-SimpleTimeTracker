package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.report.AppVisibility
import com.example.util.simpletimetracker.feature_phone_insights.report.CaptionBuilder
import com.example.util.simpletimetracker.feature_phone_insights.report.DayApp
import com.example.util.simpletimetracker.feature_phone_insights.report.DayReport
import com.example.util.simpletimetracker.feature_phone_insights.report.PersonalAppHints
import com.example.util.simpletimetracker.feature_phone_insights.report.Redactor
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportLoader
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportSettings
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportShare
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Preview and edit: shows exactly the pictures that will be sent, lets the person hide apps, times, places or notes,
 * then shares to WhatsApp with the caption copied. Hide choices are saved for next time.
 */
class PreviewFragment : ScreenFragment<DayReport>() {

    override val screenTitle: String = "Preview and share"
    override val usesRange: Boolean = false

    private var raw: DayReport? = null
    private var settings = ReportSettings()
    private var previewBox: LinearLayout? = null
    private var statusText: TextView? = null
    private var renderJob: Job? = null
    private var shareJob: Job? = null
    private var contentView: LinearLayout? = null

    private val isToday: Boolean get() = (arguments?.getLong(ARG_DAY_START) ?: 0L) == 0L

    private val savePdf = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let { writePdf(it) }
    }

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): DayReport {
        if (arguments?.getBoolean(ARG_WEEK) == true) return ReportLoader.loadWeek(requireContext().applicationContext, nowMs)
        val day = arguments?.getLong(ARG_DAY_START) ?: 0L
        val window = ReportLoader.windowFor(if (day == 0L) nowMs else day, nowMs)
        return ReportLoader.load(requireContext().applicationContext, window, nowMs)
    }

    override fun onDestroyView() {
        previewBox = null
        statusText = null
        contentView = null
        super.onDestroyView()
    }

    override fun render(data: DayReport, container: LinearLayout) {
        raw = data
        settings = ReportLoader.savedSettings(requireContext())

        contentView = container
        val shareCard = ui.card(container, data.title.take(TITLE_MAX), data.updatedText)
        shareCard.addView(ui.primaryButton("Share on WhatsApp") { share() })
        val status = ui.muted("The caption is copied too, so you can paste it under the pictures.")
        statusText = status
        shareCard.addView(ui.spacer(Ui.SPACE_2))
        shareCard.addView(status)
        shareCard.addView(ui.textButton("Save as PDF") { savePdf.launch("sutra-report.pdf") })

        suggestionCard(container, data)

        val pages = ui.card(container, "What WhatsApp will get", "Hidden items are already removed here")
        previewBox = pages
        renderPreview()

        hideCard(container, data)
    }

    // ---- hide choices ----

    private fun suggestionCard(container: LinearLayout, data: DayReport) {
        val suggested = PersonalAppHints.suggest(data, settings)
        if (suggested.isEmpty()) return
        val card = ui.card(container, "Some apps look personal", suggested.joinToString(", ") { it.name })
        card.addView(ui.muted("Banking, health and similar apps are often better left out of a report."))
        card.addView(
            ui.primaryButton("Hide these apps") {
                suggested.forEach { settings = settings.withVisibility(it.packageName, AppVisibility.HIDE) }
                changed()
                rebuildAll()
            },
        )
    }

    /** Draws the whole screen again from the data already loaded (no new collection), e.g. after "Hide these apps". */
    private fun rebuildAll() {
        val holder = contentView ?: return
        val data = raw ?: return
        holder.removeAllViews()
        render(data, holder)
    }

    private fun hideCard(container: LinearLayout, data: DayReport) {
        val card = ui.card(container, "Choose what to show", "Hidden time still counts in the totals")
        card.addView(
            switchRow("Hide clock times", settings.hideTimes) {
                settings = settings.copy(hideTimes = it)
                changed()
            },
        )
        card.addView(
            switchRow("Hide places", settings.hidePlaces) {
                settings = settings.copy(hidePlaces = it)
                changed()
            },
        )
        card.addView(
            switchRow("Hide notes and tags", settings.hideNotes) {
                settings = settings.copy(hideNotes = it)
                changed()
            },
        )
        val activityNames = data.timeline.filter { it.kind == com.example.util.simpletimetracker.feature_phone_insights.domain.EntryKind.ACTIVITY }
            .map { it.title }.distinct()
        if (activityNames.isNotEmpty()) {
            card.addView(ui.spacer(Ui.SPACE_3))
            card.addView(ui.text("Activities", Ui.HEADLINE, bold = true))
            card.addView(ui.muted("Tap one to show it under another name, for example Break"))
            activityNames.forEach { name -> card.addView(activityAliasRow(name)) }
        }
        if (data.apps.isNotEmpty()) {
            card.addView(ui.spacer(Ui.SPACE_3))
            card.addView(ui.text("Apps", Ui.HEADLINE, bold = true))
            data.apps.forEach { card.addView(appChoiceRow(it)) }
        }
    }

    private fun activityAliasRow(name: String): android.view.View {
        val shown = settings.aliasOf(name)
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, ui.dp(Ui.SPACE_2), 0, ui.dp(Ui.SPACE_2))
        }
        row.addView(ui.text(name, Ui.BODY, bold = true))
        row.addView(ui.muted(if (shown == name) "Shown as $name" else "Shown as $shown"))
        ui.makeTappable(row) {
            val input = android.widget.EditText(requireContext()).apply {
                setSingleLine()
                filters = arrayOf(android.text.InputFilter.LengthFilter(com.example.util.simpletimetracker.feature_phone_insights.report.ALIAS_MAX))
                setText(shown)
                setSelection(text.length)
            }
            android.app.AlertDialog.Builder(requireContext())
                .setTitle("Show \"$name\" as")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    settings = settings.withAlias(name, input.text.toString())
                    changed()
                    rebuildAll()
                }
                .setNeutralButton("Show real name") { _, _ ->
                    settings = settings.withAlias(name, name)
                    changed()
                    rebuildAll()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        return row
    }

    private fun switchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = SwitchMaterial(requireContext()).apply {
        Ui(context).tintSwitch(this)
        text = label
        textSize = Ui.BODY
        setTextColor(ui.textPrimary)
        isChecked = checked
        minHeight = ui.dp(48)
        setOnCheckedChangeListener { v, on ->
            Motion.haptic(v)
            onChange(on)
        }
    }

    private fun appChoiceRow(app: DayApp): View {
        val box = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, ui.dp(Ui.SPACE_2), 0, ui.dp(Ui.SPACE_2))
        }
        box.addView(ui.text(app.name + "  " + Formatters.duration(app.totalMs), Ui.BODY, bold = true))
        val options = LinearLayout(requireContext()).apply { setPadding(0, ui.dp(Ui.SPACE_1), 0, 0) }
        fillOptions(options, app)
        box.addView(options)
        return box
    }

    private fun fillOptions(options: LinearLayout, app: DayApp) {
        options.removeAllViews()
        val current = settings.visibility(app.packageName)
        listOf(
            AppVisibility.SHOW to "Show",
            AppVisibility.CATEGORY_ONLY to "Category only",
            AppVisibility.HIDE to "Hide",
        ).forEach { (value, label) ->
            options.addView(
                optionChip(label, value == current) {
                    settings = settings.withVisibility(app.packageName, value)
                    fillOptions(options, app)
                    changed()
                },
            )
        }
    }

    private fun optionChip(label: String, selected: Boolean, onClick: () -> Unit): View {
        val bg = if (selected) ui.accent else androidx.core.graphics.ColorUtils.setAlphaComponent(ui.textPrimary, CHIP_IDLE_ALPHA)
        return ui.text(label, Ui.CAPTION, bold = true, color = if (selected) ui.onAccent else ui.textPrimary).apply {
            gravity = Gravity.CENTER
            minHeight = ui.dp(40)
            setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8))
            background = ui.rounded(bg, CHIP_RADIUS_DP)
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(Ui.SPACE_2) }
            isClickable = true
            setOnClickListener {
                Motion.haptic(it)
                onClick()
            }
        }
    }

    /** A hide choice changed: save it and redraw the pictures. */
    private fun changed() {
        ReportLoader.saveSettings(requireContext(), settings)
        renderPreview()
    }

    // ---- preview pictures ----

    private fun redacted(): DayReport? = raw?.let { Redactor.apply(it, settings) }

    private fun renderPreview() {
        val box = previewBox ?: return
        val report = redacted() ?: return
        val isDark = ui.isDark
        val appCtx = requireContext().applicationContext
        renderJob?.cancel()
        showPreparing(box)
        renderJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(DEBOUNCE_MS)
            val thumbs = withContext(Dispatchers.Default) {
                val pages = ReportShare.renderPages(appCtx, report, isDark)
                pages.map { page ->
                    Bitmap.createScaledBitmap(page, page.width / PREVIEW_DIVISOR, page.height / PREVIEW_DIVISOR, true).also { page.recycle() }
                }
            }
            if (previewBox !== box) return@launch
            keepHeader(box)
            thumbs.forEachIndexed { i, bitmap -> box.addView(pageView(bitmap, i, thumbs.size)) }
        }
    }

    /** While pictures draw, a short progress line with what is happening, so the screen is never blank. */
    private fun showPreparing(box: LinearLayout) {
        keepHeader(box)
        box.addView(ui.muted("Drawing your report pages..."))
        box.addView(
            ShimmerView(requireContext(), ui.textPrimary, ui.dp(8).toFloat()).apply {
                layoutParams = ui.lp(height = ui.dp(PLACEHOLDER_DP))
            },
        )
    }

    /** Keeps the card title and subtitle (first two children) and drops the old pictures. */
    private fun keepHeader(box: LinearLayout) {
        while (box.childCount > HEADER_CHILDREN) box.removeViewAt(box.childCount - 1)
    }

    private fun pageView(bitmap: Bitmap, index: Int, count: Int): View {
        val column = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        column.addView(ui.muted("Page ${index + 1} of $count").apply { setPadding(0, ui.dp(Ui.SPACE_2), 0, ui.dp(Ui.SPACE_1)) })
        column.addView(
            ImageView(requireContext()).apply {
                setImageBitmap(bitmap)
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Report page ${index + 1} of $count"
                layoutParams = LinearLayout.LayoutParams(ui.dp(PAGE_WIDTH_DP), LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { gravity = Gravity.CENTER_HORIZONTAL }
                background = ui.rounded(ui.backgroundColor, CHIP_RADIUS_DP)
            },
        )
        return column
    }

    // ---- share ----

    private fun share() {
        val report = redacted() ?: return
        if (shareJob?.isActive == true) return
        val appCtx = requireContext().applicationContext
        val isDark = ui.isDark
        val day = report.fromMs
        status("Preparing your pictures...")
        shareJob = viewLifecycleOwner.lifecycleScope.launch {
            val files = withContext(Dispatchers.Default) { ReportShare.renderAndWrite(appCtx, report, isDark) }
            if (files.isEmpty()) {
                status("Could not create the pictures. Please try again.")
                return@launch
            }
            val caption = CaptionBuilder.build(report)
            ReportShare.copyCaption(appCtx, caption)
            status("Caption copied. Pick the chat in WhatsApp and tap Send.")
            // A weekly report never silences the daily reminder.
            if (!report.isWeekly) InsightsPrefs.get(appCtx).lastSharedDayStartMs = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.startOfDay(day)
            try {
                startActivity(ReportShare.shareIntent(appCtx, files, caption))
            } catch (e: android.content.ActivityNotFoundException) {
                status("No app found to share with. The caption is still copied.")
            }
        }
    }

    private fun status(message: String) {
        statusText?.text = message
    }

    private fun writePdf(uri: Uri) {
        val report = redacted() ?: return
        val appCtx = requireContext().applicationContext
        val isDark = ui.isDark
        viewLifecycleOwner.lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                val pages = ReportShare.renderPages(appCtx, report, isDark)
                try {
                    appCtx.contentResolver.openOutputStream(uri)?.use {
                        ReportShare.writePdf(pages, it)
                        true
                    } ?: false
                } catch (e: java.io.IOException) {
                    false
                } finally {
                    pages.forEach { it.recycle() }
                }
            }
            Toast.makeText(requireContext(), if (ok) "Saved" else "Could not save the file", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val ARG_DAY_START = "day_start"
        private const val ARG_WEEK = "week"
        private const val TITLE_MAX = 80
        private const val DEBOUNCE_MS = 150L
        private const val PREVIEW_DIVISOR = 3
        private const val PAGE_WIDTH_DP = 300
        private const val PLACEHOLDER_DP = 200
        private const val HEADER_CHILDREN = 3
        private const val CHIP_IDLE_ALPHA = 20
        private const val CHIP_RADIUS_DP = 12

        /** Today so far, 4:00 AM to now. */
        fun today() = PreviewFragment()

        /** The last 7 Sutra days ending today. */
        fun week() = PreviewFragment().apply { arguments = Bundle().apply { putBoolean(ARG_WEEK, true) } }

        /** A whole earlier Sutra day. */
        fun day(startMs: Long) = PreviewFragment().apply { arguments = Bundle().apply { putLong(ARG_DAY_START, startMs) } }
    }
}
