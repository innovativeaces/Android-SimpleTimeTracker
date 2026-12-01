package com.example.util.simpletimetracker.feature_phone_insights.domain

import com.example.util.simpletimetracker.feature_phone_insights.report.CaptionBuilder
import com.example.util.simpletimetracker.feature_phone_insights.report.DayReport
import com.example.util.simpletimetracker.feature_phone_insights.report.DayReportBuilder
import com.example.util.simpletimetracker.feature_phone_insights.report.DayReportParams
import com.example.util.simpletimetracker.feature_phone_insights.report.Redactor
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportChoices
import com.example.util.simpletimetracker.feature_phone_insights.report.ReportSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OffPhoneTest {

    private val min = 60_000L
    private val dayStart = IndiaTime.startOfDay(LocalDate.of(2026, 12, 1))

    private fun at(h: Int, m: Int = 0) = dayStart + ((h - 4) * 60L + m) * min

    private fun act(name: String, from: Long, to: Long, id: Long = 1) =
        TimelineEntry(EntryKind.ACTIVITY, from, to, name, recordId = id, typeId = id)

    private fun phone(from: Long, to: Long) = TimelineEntry(EntryKind.PHONE, from, to, "Phone")

    // ---- gaps ----

    @Test
    fun `a stretch of five minutes or more with no label is a gap`() {
        val entries = listOf(act("Office Work", at(9), at(10)), act("Meeting", at(10, 30), at(11)))
        val gaps = OffPhone.gaps(entries, at(9), at(11))
        assertEquals(listOf(TimeSpan(at(10), at(10, 30))), gaps)
    }

    @Test
    fun `a gap shorter than five minutes is ignored`() {
        val entries = listOf(act("Office Work", at(9), at(10)), act("Meeting", at(10, 4), at(11)))
        assertTrue(OffPhone.gaps(entries, at(9), at(11)).isEmpty())
    }

    @Test
    fun `phone use counts as labelled and no data counts as a gap`() {
        val entries = listOf(
            phone(at(9), at(9, 40)),
            TimelineEntry(EntryKind.NO_DATA, at(9, 40), at(10, 20), "No data"),
            act("Lunch", at(10, 20), at(11)),
        )
        assertEquals(listOf(TimeSpan(at(9, 40), at(10, 20))), OffPhone.gaps(entries, at(9), at(11)))
    }

    @Test
    fun `time before the first entry and after the last one up to now is a gap`() {
        val entries = listOf(act("Meeting", at(10), at(11)))
        assertEquals(listOf(TimeSpan(at(9), at(10)), TimeSpan(at(11), at(12))), OffPhone.gaps(entries, at(9), at(12)))
    }

    // ---- overlap trimming ----

    @Test
    fun `saving over an existing block keeps only the free parts`() {
        val parts = OffPhone.freeParts(TimeSpan(at(9), at(12)), listOf(TimeSpan(at(10), at(11))))
        assertEquals(listOf(TimeSpan(at(9), at(10)), TimeSpan(at(11), at(12))), parts)
    }

    @Test
    fun `a range fully inside an existing block leaves nothing to save`() {
        assertTrue(OffPhone.freeParts(TimeSpan(at(10, 10), at(10, 40)), listOf(TimeSpan(at(10), at(11)))).isEmpty())
    }

    @Test
    fun `a range with no overlap is saved whole`() {
        assertEquals(listOf(TimeSpan(at(12), at(13))), OffPhone.freeParts(TimeSpan(at(12), at(13)), listOf(TimeSpan(at(9), at(10)))))
    }

    @Test
    fun `an inverted range saves nothing`() {
        assertTrue(OffPhone.freeParts(TimeSpan(at(13), at(12)), emptyList()).isEmpty())
    }

    // ---- times on the Sutra day ----

    @Test
    fun `a time after midnight belongs to the next calendar day of the same Sutra day`() {
        val twoAm = OffPhone.timeOnSutraDay(dayStart, 2, 0)
        assertEquals(dayStart + 22 * 60 * min, twoAm)
        assertEquals(at(15, 30), OffPhone.timeOnSutraDay(dayStart, 15, 30))
        assertEquals(dayStart, OffPhone.timeOnSutraDay(dayStart, 4, 0))
    }

    // ---- summary ----

    @Test
    fun `activity total is the sum of the stretches not first to last`() {
        val entries = listOf(
            act("Office Work", at(9, 10), at(12, 30)),
            act("Lunch", at(12, 30), at(13, 30)),
            act("Office Work", at(13, 30), at(15, 20)),
        )
        val s = OffPhone.summarize(entries, at(9), at(16), screenMs = 45 * min)
        val office = s.offPhone.first()
        assertEquals("Office Work", office.name)
        assertEquals((200 + 110) * min, office.ms)
        assertEquals(s.offPhone.map { it.ms }.sortedDescending(), s.offPhone.map { it.ms })
        assertEquals(45 * min, s.phoneMs)
    }

    @Test
    fun `not recorded is the window minus activities and phone use`() {
        val entries = listOf(act("Meeting", at(9), at(10)), phone(at(10), at(10, 30)))
        val s = OffPhone.summarize(entries, at(9), at(12), screenMs = 30 * min)
        assertEquals(90 * min, s.notRecordedMs)
        assertEquals(60 * min, s.offPhoneMs)
    }

    // ---- range text ----

    @Test
    fun `one stretch shows its range with a total`() {
        val total = ActivityTotal("Office work", 240 * min, listOf(TimeSpan(at(13), at(17))))
        assertEquals("Office work: 4h 0m (1:00 PM – 5:00 PM)", total.line())
    }

    @Test
    fun `two stretches list both ranges and the total is their sum`() {
        val ranges = listOf(TimeSpan(at(9, 10), at(12, 30)), TimeSpan(at(13, 30), at(15, 20)))
        val total = ActivityTotal("Office work", 310 * min, ranges)
        assertEquals("Office work: 5h 10m (9:10 AM – 12:30 PM, 1:30 PM – 3:20 PM)", total.line())
    }

    @Test
    fun `more than three stretches show first to last and the count`() {
        val ranges = (0 until 4).map { TimeSpan(at(9 + it * 2), at(9 + it * 2, 30)) }
        val total = ActivityTotal("Meeting", 120 * min, ranges)
        assertEquals("Meeting: 2h 0m (9:00 AM – 3:30 PM (4 times))", total.line())
    }

    @Test
    fun `ranges can be left out`() {
        assertEquals("Meeting: 2h 0m", ActivityTotal("Meeting", 120 * min, listOf(TimeSpan(at(9), at(11)))).line(withRanges = false))
    }

    // ---- typed names ----

    @Test
    fun `typed names are trimmed capped and need a letter or digit`() {
        assertEquals("Bank visit", ActivityNames.clean("  Bank   visit "))
        assertNull(ActivityNames.clean("   "))
        assertNull(ActivityNames.clean("😀😀"))
        assertNull(ActivityNames.clean("!!!"))
        assertEquals(ActivityNames.MAX_LENGTH, ActivityNames.clean("a".repeat(100))!!.length)
        assertEquals("7", ActivityNames.clean("7"))
    }

    @Test
    fun `a typed name reuses an existing activity ignoring case`() {
        assertEquals("Bank Visit", ActivityNames.match("bank visit", listOf("Lunch", "Bank Visit")))
        assertNull(ActivityNames.match("Gym", listOf("Lunch")))
    }

    // ---- report: names, hide choices, caption ----

    private fun report(entries: List<TimelineEntry>): DayReport = DayReportBuilder.build(
        DayReportParams(
            title = "Today so far",
            updatedText = null,
            fromMs = at(9),
            toMs = at(17),
            screenMs = 60 * min,
            unlocks = 10,
            focus = FocusResult(0, 0L),
            timeline = Timeline(entries, 0L),
            apps = emptyList(),
        ),
    )

    @Test
    fun `typed activity appears like any other row and in the summary`() {
        val r = report(listOf(act("Bank visit", at(11, 10), at(11, 40), id = 9)))
        assertEquals("Bank visit", r.timeline.single().title)
        assertEquals(30 * min, r.summary!!.offPhone.single().ms)
    }

    @Test
    fun `hide choice shows an activity under another name everywhere including the summary`() {
        val r = report(listOf(act("Washroom / Break", at(10), at(10, 10)), act("Break", at(12), at(12, 20), id = 2)))
        val shown = Redactor.apply(r, ReportSettings().withAlias("Washroom / Break", "Break"))
        assertEquals(listOf("Break", "Break"), shown.timeline.map { it.title })
        val s = shown.summary!!
        assertEquals(1, s.offPhone.size)
        assertEquals(30 * min, s.offPhone.single().ms)
        assertEquals(2, s.offPhone.single().ranges.size)
    }

    @Test
    fun `alias choices survive saving and loading`() {
        val settings = ReportSettings().withAlias("Bank visit; errand=1", "Errand")
        val text = ReportChoices.encodeApps(settings)
        val back = ReportChoices.decode(text, false, false, false)
        assertEquals("Errand", back.aliasOf("Bank visit; errand=1"))
    }

    @Test
    fun `caption with the summary stays within 900 characters and keeps the totals`() {
        val entries = (0 until 40).map { act("Activity number $it with a long name", at(5) + it * 15 * min, at(5) + (it * 15 + 10) * min, id = it + 1L) }
        val r = report(entries).copy(toMs = at(17))
        val caption = CaptionBuilder.build(r)
        assertTrue(caption.length <= CaptionBuilder.MAX_CHARS)
        assertTrue(caption.contains("Phone use"))
        assertTrue(caption.contains("Off-phone"))
    }
}
