package com.example.util.simpletimetracker.feature_phone_insights.report

import com.example.util.simpletimetracker.feature_phone_insights.domain.AppSlice
import com.example.util.simpletimetracker.feature_phone_insights.domain.EntryKind
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimelineEntry

enum class AppVisibility { SHOW, CATEGORY_ONLY, HIDE }

/** What the person chose to hide on the Preview screen. Saved on the phone and reused next time. */
data class ReportSettings(
    val appVisibility: Map<String, AppVisibility> = emptyMap(),
    val hideTimes: Boolean = false,
    val hidePlaces: Boolean = false,
    val hideNotes: Boolean = false,
    /** Activity name -> what the report shows instead ("Washroom / Break" shown as "Break"). */
    val activityAliases: Map<String, String> = emptyMap(),
) {
    fun aliasOf(name: String): String = activityAliases[name] ?: name

    fun withAlias(name: String, shownAs: String): ReportSettings {
        val clean = shownAs.trim()
        val next = if (clean.isEmpty() || clean == name) activityAliases - name else activityAliases + (name to clean.take(ALIAS_MAX))
        return copy(activityAliases = next)
    }

    fun visibility(packageName: String): AppVisibility = appVisibility[packageName] ?: AppVisibility.SHOW

    fun withVisibility(packageName: String, value: AppVisibility): ReportSettings {
        val next = if (value == AppVisibility.SHOW) appVisibility - packageName else appVisibility + (packageName to value)
        return copy(appVisibility = next)
    }
}

/** Applies the hide choices. Hidden time still counts in every total; only names and details go away. */
object Redactor {

    fun apply(report: DayReport, settings: ReportSettings): DayReport {
        var hiddenApps = 0
        var hiddenMs = 0L
        val rows = mutableListOf<DayApp>()
        val categoryOnly = LinkedHashMap<String, DayApp>()
        for (app in report.apps) {
            when (settings.visibility(app.packageName)) {
                AppVisibility.SHOW -> rows += app
                AppVisibility.HIDE -> {
                    hiddenApps++
                    hiddenMs += app.totalMs
                }
                AppVisibility.CATEGORY_ONLY -> categoryOnly.merge(app.category, categoryApp(app)) { a, b ->
                    a.copy(totalMs = a.totalMs + b.totalMs, opens = a.opens + b.opens)
                }
            }
        }
        val also = report.alsoOpened.filter { settings.visibility(it.packageName) == AppVisibility.SHOW }
        report.alsoOpened.filter { settings.visibility(it.packageName) == AppVisibility.HIDE }.forEach {
            hiddenApps++
            hiddenMs += it.totalMs
        }
        val merged = (rows + categoryOnly.values).sortedByDescending { it.totalMs }
        val timeline = report.timeline
            .filterNot { it.kind == EntryKind.PLACE && settings.hidePlaces }
            .map { redactEntry(it, settings) }
        return report.copy(
            apps = merged,
            alsoOpened = also,
            timeline = timeline,
            hidden = HiddenSummary(hiddenApps, hiddenMs),
            summary = report.summary?.renamed(settings::aliasOf),
            showTimes = !settings.hideTimes && !report.isWeekly,
        )
    }

    private fun categoryApp(app: DayApp) = DayApp(
        packageName = CATEGORY_PREFIX + app.category,
        name = app.category + " apps",
        category = app.category,
        totalMs = app.totalMs,
        opens = app.opens,
    )

    private fun redactEntry(entry: TimelineEntry, settings: ReportSettings): TimelineEntry {
        val slices = LinkedHashMap<String, AppSlice>()
        for (slice in entry.apps) {
            when (settings.visibility(slice.packageName)) {
                AppVisibility.SHOW -> slices[slice.packageName] = slice
                AppVisibility.HIDE -> Unit
                AppVisibility.CATEGORY_ONLY -> {
                    val key = CATEGORY_PREFIX + slice.category
                    val existing = slices[key]
                    slices[key] = existing?.copy(ms = existing.ms + slice.ms)
                        ?: AppSlice(key, slice.category + " apps", slice.ms, slice.category)
                }
            }
        }
        return entry.copy(
            title = if (entry.kind == EntryKind.ACTIVITY) settings.aliasOf(entry.title) else entry.title,
            apps = slices.values.sortedByDescending { it.ms },
            comment = if (settings.hideNotes) "" else entry.comment,
            tags = if (settings.hideNotes) emptyList() else entry.tags,
        )
    }

    const val CATEGORY_PREFIX = "category:"
}

const val ALIAS_MAX = 40

/** Suggests apps that look personal (banking, health, dating) so the person can hide them. A hint only. */
object PersonalAppHints {

    private val words = listOf(
        "bank", "hdfc", "icici", "sbi", "axis", "kotak", "paytm", "phonepe", "gpay", "upi", "wallet",
        "health", "medic", "pharm", "doctor", "fitness", "dating", "tinder", "bumble", "matrimony", "shaadi", "jeevansathi",
    )

    fun looksPersonal(app: DayApp): Boolean {
        val text = (app.packageName + " " + app.name).lowercase()
        return words.any { text.contains(it) }
    }

    fun suggest(report: DayReport, settings: ReportSettings): List<DayApp> =
        (report.apps + report.alsoOpened)
            .filter { settings.visibility(it.packageName) == AppVisibility.SHOW && looksPersonal(it) }
}

/** Saves and loads the hide choices as plain text in the settings. */
object ReportChoices {

    private const val ALIAS_KEY = "act:"

    fun decode(apps: String, hideTimes: Boolean, hidePlaces: Boolean, hideNotes: Boolean): ReportSettings {
        val parts = apps.split(';')
        val aliases = parts.mapNotNull { part ->
            if (!part.startsWith(ALIAS_KEY)) return@mapNotNull null
            val bits = part.removePrefix(ALIAS_KEY).split('=')
            if (bits.size != 2 || bits[0].isEmpty() || bits[1].isEmpty()) return@mapNotNull null
            runCatching { java.net.URLDecoder.decode(bits[0], "UTF-8") to java.net.URLDecoder.decode(bits[1], "UTF-8") }.getOrNull()
        }.toMap()
        val map = parts.mapNotNull { part ->
            val bits = part.split('=')
            if (part.startsWith(ALIAS_KEY) || bits.size != 2 || bits[0].isEmpty()) return@mapNotNull null
            val value = when (bits[1]) {
                "H" -> AppVisibility.HIDE
                "C" -> AppVisibility.CATEGORY_ONLY
                else -> return@mapNotNull null
            }
            bits[0] to value
        }.toMap()
        return ReportSettings(map, hideTimes, hidePlaces, hideNotes, aliases)
    }

    fun encodeApps(settings: ReportSettings): String =
        (
            settings.appVisibility.entries.map { (pkg, v) -> pkg + "=" + if (v == AppVisibility.HIDE) "H" else "C" } +
                settings.activityAliases.entries.map { (name, shown) ->
                    ALIAS_KEY + java.net.URLEncoder.encode(name, "UTF-8") + "=" + java.net.URLEncoder.encode(shown, "UTF-8")
                }
            ).joinToString(";")
}
