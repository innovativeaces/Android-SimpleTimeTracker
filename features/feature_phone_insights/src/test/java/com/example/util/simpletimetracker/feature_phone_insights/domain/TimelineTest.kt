package com.example.util.simpletimetracker.feature_phone_insights.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTest {

    private val min = 60_000L
    private val base = 1_000_000_000L

    private fun at(minute: Int) = base + minute * min
    private fun session(pkg: String, from: Int, to: Int) = AppSession(pkg, at(from), at(to))
    private fun block(name: String, from: Int, to: Int, running: Boolean = false) =
        TimerBlock(name, 0, emptyList(), "", at(from), at(to), running)

    private fun input(
        sessions: List<AppSession> = emptyList(),
        blocks: List<TimerBlock> = emptyList(),
        noData: List<TimeSpan> = emptyList(),
        places: List<NamedSpan> = emptyList(),
        to: Int = 240,
        now: Int = 240,
    ) = TimelineInput(at(0), at(to), at(now), sessions, blocks, places, noData)

    @Test
    fun `gap of two minutes or less joins phone use into one stretch`() {
        val t = TimelineBuilder.build(input(listOf(session("a", 0, 10), session("b", 12, 20), session("c", 30, 35))))
        val phone = t.entries.filter { it.kind == EntryKind.PHONE }
        assertEquals(2, phone.size)
        assertEquals(at(0), phone[0].startMs)
        assertEquals(at(20), phone[0].endMs)
        assertEquals(listOf("a", "b"), phone[0].apps.map { it.packageName }.sorted())
    }

    @Test
    fun `phone use during a timer is shown inside the timer and not as its own row`() {
        val t = TimelineBuilder.build(input(listOf(session("a", 10, 20)), listOf(block("Office Work", 0, 60))))
        assertEquals(1, t.entries.size)
        val activity = t.entries.single()
        assertEquals(EntryKind.ACTIVITY, activity.kind)
        assertEquals(10 * min, activity.apps.single().ms)
    }

    @Test
    fun `phone use that sticks out of a timer keeps only the part outside`() {
        val t = TimelineBuilder.build(input(listOf(session("a", 50, 70)), listOf(block("Work", 0, 60))))
        val phone = t.entries.single { it.kind == EntryKind.PHONE }
        assertEquals(at(60), phone.startMs)
        assertEquals(at(70), phone.endMs)
    }

    @Test
    fun `running timer counts to now`() {
        val t = TimelineBuilder.build(input(blocks = listOf(block("Work", 30, 9999, running = true)), to = 240, now = 90))
        val activity = t.entries.single()
        assertEquals(at(90), activity.endMs)
        assertTrue(activity.running)
    }

    @Test
    fun `pause shows as no data and is never idle`() {
        val t = TimelineBuilder.build(input(noData = listOf(TimeSpan(at(100), at(160)))))
        val noData = t.entries.single()
        assertEquals(EntryKind.NO_DATA, noData.kind)
        assertEquals(60 * min, noData.durationMs)
    }

    @Test
    fun `no data does not hide real phone use inside it`() {
        val t = TimelineBuilder.build(input(listOf(session("a", 110, 120)), noData = listOf(TimeSpan(at(100), at(160)))))
        val noData = t.entries.filter { it.kind == EntryKind.NO_DATA }
        assertEquals(listOf(at(100), at(120)), noData.map { it.startMs })
        assertEquals(listOf(at(110), at(160)), noData.map { it.endMs })
    }

    @Test
    fun `place fills only time nothing else explains`() {
        val t = TimelineBuilder.build(
            input(listOf(session("a", 10, 20)), places = listOf(NamedSpan(at(0), at(60), "Office"))),
        )
        val place = t.entries.filter { it.kind == EntryKind.PLACE }
        assertEquals(listOf(at(0), at(20)), place.map { it.startMs })
    }

    @Test
    fun `window end is cut at now`() {
        val t = TimelineBuilder.build(input(listOf(session("a", 100, 400)), now = 150, to = 240))
        assertEquals(at(150), t.entries.single().endMs)
    }

    @Test
    fun `unaccounted time is whatever nothing explains`() {
        val t = TimelineBuilder.build(input(listOf(session("a", 0, 60)), to = 120, now = 120))
        assertEquals(60 * min, t.unaccountedMs)
    }

    @Test
    fun `entries are in time order`() {
        val t = TimelineBuilder.build(input(listOf(session("a", 100, 110)), listOf(block("W", 10, 50))))
        assertEquals(t.entries.sortedBy { it.startMs }, t.entries)
    }

    // ---- focus ----

    private fun focus(
        sessions: List<AppSession> = emptyList(),
        blocks: List<TimerBlock> = emptyList(),
        unlocks: List<Long> = emptyList(),
        noData: List<TimeSpan> = emptyList(),
        isWork: (String) -> Boolean = { it == "work" },
    ) = FocusCalculator.calculate(at(0), at(240), unlocks, sessions, blocks, noData, at(240), isWork)

    @Test
    fun `a 25 minute timer stretch with no unlock counts as focus`() {
        val r = focus(blocks = listOf(block("Work", 0, 60)))
        assertEquals(1, r.stretches)
        assertEquals(240 * min, r.totalMs)
    }

    @Test
    fun `an unlock splits the stretch`() {
        val r = focus(blocks = listOf(block("Work", 0, 240)), unlocks = listOf(at(100), at(110)))
        // 0-100 counts, 100-110 too short, 110-240 counts.
        assertEquals(2, r.stretches)
    }

    @Test
    fun `more than two minutes on a non work app breaks the stretch`() {
        val r = focus(blocks = listOf(block("Work", 0, 240)), sessions = listOf(session("game", 10, 14)), unlocks = listOf(at(10)))
        // the unlock at 10 splits; the 10-240 stretch has 4 minutes off task and fails; 0-10 is too short
        assertEquals(0, r.stretches)
    }

    @Test
    fun `work app use for ten minutes counts without a timer`() {
        val r = focus(sessions = listOf(session("work", 0, 30)), unlocks = listOf(at(0)))
        assertEquals(1, r.stretches)
    }

    @Test
    fun `an untouched phone with nothing happening is not focus`() {
        assertEquals(0, focus().stretches)
    }

    @Test
    fun `no data time never counts as focus`() {
        val r = focus(blocks = listOf(block("Work", 0, 240)), noData = listOf(TimeSpan(at(0), at(230))))
        assertEquals(0, r.stretches)
    }

    @Test
    fun `spans subtract and union`() {
        val covers = Spans.union(listOf(TimeSpan(10, 20), TimeSpan(15, 30), TimeSpan(50, 60)))
        assertEquals(listOf(TimeSpan(10, 30), TimeSpan(50, 60)), covers)
        assertEquals(listOf(TimeSpan(0, 10), TimeSpan(30, 50), TimeSpan(60, 70)), Spans.subtract(TimeSpan(0, 70), covers))
    }

    // ---- filter and category ----

    @Test
    fun `launcher system ui keyboard and own app are ignored`() {
        assertTrue(AppFilter.isIgnored("com.miui.home.launcher"))
        assertTrue(AppFilter.isIgnored("com.android.systemui"))
        assertTrue(AppFilter.isIgnored("com.google.android.inputmethod.latin"))
        assertTrue(AppFilter.isIgnored("com.example.sutra", setOf("com.example.sutra")))
        assertFalse(AppFilter.isIgnored("com.whatsapp"))
    }

    @Test
    fun `setup wizard permission controller and installer are never shown`() {
        assertTrue(AppFilter.isIgnored("com.google.android.googlesdksetup"))
        assertTrue(AppFilter.isIgnored("com.google.android.permissioncontroller"))
        assertTrue(AppFilter.isIgnored("com.google.android.packageinstaller"))
        assertTrue(AppFilter.isIgnored("com.google.android.setupwizard"))
    }

    @Test
    fun `an app without a launcher icon is left out once the launcher list is known`() {
        val launchable = setOf("com.whatsapp", "com.android.chrome")
        assertTrue(AppFilter.isIgnored("com.vendor.hiddenservice", emptySet(), launchable))
        assertFalse(AppFilter.isIgnored("com.whatsapp", emptySet(), launchable))
        // No launcher list (lookup failed): the rule is skipped rather than hiding everything.
        assertFalse(AppFilter.isIgnored("com.vendor.hiddenservice", emptySet(), emptySet()))
        val sessions = listOf(AppSession("com.whatsapp", 0, 10), AppSession("com.vendor.hiddenservice", 0, 10))
        assertEquals(listOf("com.whatsapp"), AppFilter.filter(sessions, emptySet(), launchable).map { it.packageName })
    }

    @Test
    fun `whatsapp is communication even when android says social`() {
        assertEquals(AppCategory.COMMUNICATION, CategoryMapper.map("com.whatsapp", CategoryMapper.SYSTEM_SOCIAL, null))
        assertEquals(AppCategory.COMMUNICATION, CategoryMapper.map("com.whatsapp.w4b", CategoryMapper.SYSTEM_SOCIAL, null))
        assertEquals(AppCategory.SOCIAL, CategoryMapper.map("com.instagram.android", CategoryMapper.SYSTEM_SOCIAL, null))
        assertEquals(AppCategory.WORK, CategoryMapper.map("com.whatsapp", -1, AppCategory.WORK))
    }

    @Test
    fun `today so far title uses the india day and 12 hour time`() {
        // 1 Dec 2026 09:05 UTC = 2:35 PM IST, inside the Sutra day that started 4:00 AM IST on 1 Dec.
        val now = java.time.Instant.parse("2026-12-01T09:05:00Z").toEpochMilli()
        assertEquals("Today so far — Tue, 1 Dec 2026 (4:00 AM – 2:35 PM)", IndiaTime.todaySoFarTitle(now))
    }
}

class NoDataLogTest {

    @Test
    fun `log round trips and ignores junk`() {
        val raw = NoDataLog.append(NoDataLog.append("", TimeSpan(1_000, 5_000)), TimeSpan(9_000, 12_000))
        assertEquals(listOf(TimeSpan(1_000, 5_000), TimeSpan(9_000, 12_000)), NoDataLog.parse(raw))
        assertEquals(listOf(TimeSpan(1_000, 5_000)), NoDataLog.parse("1000-5000;bad;5-"))
    }

    @Test
    fun `tiny spans are not stored and old spans are pruned`() {
        assertEquals("", NoDataLog.append("", TimeSpan(10, 20)))
        val raw = NoDataLog.serialize(listOf(TimeSpan(1_000, 2_000), TimeSpan(50_000, 60_000)))
        assertEquals(listOf(TimeSpan(50_000, 60_000)), NoDataLog.parse(NoDataLog.prune(raw, 10_000)))
    }

    @Test
    fun `shutdown makes a gap until the next event`() {
        val events = listOf(
            RawEvent(1_000, RawEventType.SCREEN_ON),
            RawEvent(2_000, RawEventType.SHUTDOWN),
            RawEvent(9_000, RawEventType.SCREEN_ON),
        )
        assertEquals(listOf(TimeSpan(2_000, 9_000)), NoDataLog.shutdownGaps(events, 20_000))
        assertEquals(listOf(TimeSpan(2_000, 20_000)), NoDataLog.shutdownGaps(events.take(2), 20_000))
    }
}
