package com.example.util.simpletimetracker.feature_phone_insights.report

import com.example.util.simpletimetracker.feature_phone_insights.domain.AppSlice
import com.example.util.simpletimetracker.feature_phone_insights.domain.EntryKind
import com.example.util.simpletimetracker.feature_phone_insights.domain.FocusResult
import com.example.util.simpletimetracker.feature_phone_insights.domain.Timeline
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimelineEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayReportTest {

    private val min = 60_000L
    private val base = 1_800_000_000_000L

    private fun app(pkg: String, name: String, cat: String, minutes: Long) = DayApp(pkg, name, cat, minutes * min, 3)

    private fun report(apps: List<DayApp>, entries: List<TimelineEntry> = emptyList()) = DayReportBuilder.build(
        DayReportParams(
            title = "Today so far",
            updatedText = "Updated 2:35 PM",
            fromMs = base,
            toMs = base + 600 * min,
            screenMs = 200 * min,
            unlocks = 40,
            focus = FocusResult(2, 90 * min),
            timeline = Timeline(entries, 0L),
            apps = apps,
        ),
    )

    private val apps = listOf(
        app("com.whatsapp", "WhatsApp", "Communication", 40),
        app("com.hdfc.bank", "HDFC Bank", "Other", 5),
        app("com.chrome", "Chrome", "Work", 65),
        app("com.tiny", "Tiny", "Other", 0),
    )

    @Test
    fun `apps of a minute or more get a row and shorter ones go on the also opened line`() {
        val r = report(apps + app("com.half", "Half", "Other", 0).copy(totalMs = 30_000L))
        assertEquals(listOf("Chrome", "WhatsApp", "HDFC Bank"), r.apps.map { it.name })
        assertEquals(setOf("Tiny", "Half"), r.alsoOpened.map { it.name }.toSet())
    }

    @Test
    fun `there is no cap on the number of apps`() {
        val many = (1..60).map { app("p$it", "App $it", "Other", 2) }
        assertEquals(60, report(many).apps.size)
    }

    @Test
    fun `hidden app disappears but totals stay and the hidden line counts it`() {
        val base = report(apps)
        val out = Redactor.apply(base, ReportSettings().withVisibility("com.hdfc.bank", AppVisibility.HIDE))
        assertFalse(out.apps.any { it.packageName == "com.hdfc.bank" })
        assertEquals(base.screenMs, out.screenMs)
        assertEquals(1, out.hidden.apps)
        assertEquals(5 * min, out.hidden.ms)
        assertEquals("Hidden: 1 app, 5m", out.hidden.text)
    }

    @Test
    fun `category only merges apps of one category under a generic name`() {
        val more = apps + app("com.telegram", "Telegram", "Communication", 10)
        val settings = ReportSettings()
            .withVisibility("com.whatsapp", AppVisibility.CATEGORY_ONLY)
            .withVisibility("com.telegram", AppVisibility.CATEGORY_ONLY)
        val out = Redactor.apply(report(more), settings)
        val merged = out.apps.single { it.category == "Communication" }
        assertEquals("Communication apps", merged.name)
        assertEquals(50 * min, merged.totalMs)
    }

    @Test
    fun `timeline phone slices follow the same hide choice`() {
        val entry = TimelineEntry(
            EntryKind.PHONE, base, base + 10 * min, "Phone",
            apps = listOf(AppSlice("com.hdfc.bank", "HDFC Bank", 5 * min, "Other"), AppSlice("com.chrome", "Chrome", 5 * min, "Work")),
        )
        val out = Redactor.apply(report(apps, listOf(entry)), ReportSettings().withVisibility("com.hdfc.bank", AppVisibility.HIDE))
        assertEquals(listOf("Chrome"), out.timeline.single().apps.map { it.name })
    }

    @Test
    fun `places and notes can be hidden and times too`() {
        val place = TimelineEntry(EntryKind.PLACE, base, base + 30 * min, "Home")
        val work = TimelineEntry(EntryKind.ACTIVITY, base, base + 30 * min, "Office", comment = "secret", tags = listOf("client"))
        val out = Redactor.apply(
            report(apps, listOf(place, work)),
            ReportSettings(hideTimes = true, hidePlaces = true, hideNotes = true),
        )
        assertEquals(1, out.timeline.size)
        assertEquals("", out.timeline.single().comment)
        assertTrue(out.timeline.single().tags.isEmpty())
        assertFalse(out.showTimes)
    }

    @Test
    fun `personal looking apps are suggested for hiding`() {
        val r = report(apps)
        val suggested = PersonalAppHints.suggest(r, ReportSettings()).map { it.name }
        assertEquals(listOf("HDFC Bank"), suggested)
        assertTrue(PersonalAppHints.suggest(r, ReportSettings().withVisibility("com.hdfc.bank", AppVisibility.HIDE)).isEmpty())
    }

    @Test
    fun `caption is never longer than 900 characters even for a huge day`() {
        val entries = (0 until 200).map {
            TimelineEntry(EntryKind.ACTIVITY, base + it * 3 * min, base + it * 3 * min + 2 * min, "Very long activity name number $it")
        }
        val caption = CaptionBuilder.build(report((1..80).map { app("p$it", "Application name $it", "Other", 3) }, entries))
        assertTrue(caption.length <= CaptionBuilder.MAX_CHARS)
        assertTrue(caption.contains("more"))
        assertTrue(caption.startsWith("Sutra report"))
    }

    @Test
    fun `caption of a small day shows every timeline line`() {
        val e = TimelineEntry(EntryKind.ACTIVITY, base, base + 30 * min, "Office Work")
        val caption = CaptionBuilder.build(report(apps, listOf(e)))
        assertTrue(caption.contains("Office Work"))
        assertFalse(caption.contains("more"))
        assertTrue(caption.contains("Today so far"))
        assertTrue(caption.contains("Updated 2:35 PM"))
    }

    @Test
    fun `caption hides clock times when times are hidden`() {
        val e = TimelineEntry(EntryKind.ACTIVITY, base, base + 30 * min, "Office Work")
        val out = Redactor.apply(report(apps, listOf(e)), ReportSettings(hideTimes = true))
        val line = CaptionBuilder.build(out).lines().first { it.contains("Office Work") }
        assertEquals("Office Work 30m", line)
    }
}

class ReportChoicesTest {

    @Test
    fun `choices survive a save and load`() {
        val settings = ReportSettings(hideTimes = true)
            .withVisibility("com.a", AppVisibility.HIDE)
            .withVisibility("com.b", AppVisibility.CATEGORY_ONLY)
        val back = ReportChoices.decode(ReportChoices.encodeApps(settings), true, false, false)
        assertEquals(settings.copy(hideTimes = true), back)
    }

    @Test
    fun `bad saved text is ignored`() {
        assertTrue(ReportChoices.decode("junk;x=Z;=H", false, false, false).appVisibility.isEmpty())
    }
}
