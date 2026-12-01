package com.example.util.simpletimetracker.feature_phone_insights.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class UsageLogicTest {

    private val zone = ZoneOffset.UTC
    private val min = 60_000L
    private val hour = 3_600_000L

    private fun ev(t: Long, type: RawEventType, pkg: String = "") = RawEvent(t, type, pkg)

    // ---- events -> sessions ----

    @Test
    fun `resume then pause makes one session`() {
        val r = SessionBuilder.build(
            listOf(ev(1000, RawEventType.RESUMED, "a"), ev(5000, RawEventType.PAUSED, "a")),
            nowMs = 10_000,
        )
        assertEquals(listOf(AppSession("a", 1000, 5000)), r.closed)
        assertTrue(r.open.isEmpty())
    }

    @Test
    fun `missing pause is closed when another app resumes`() {
        val r = SessionBuilder.build(
            listOf(ev(1000, RawEventType.RESUMED, "a"), ev(9000, RawEventType.RESUMED, "b")),
            nowMs = 20_000,
        )
        assertEquals(AppSession("a", 1000, 9000), r.closed.single())
        assertEquals(AppSession("b", 9000, 20_000), r.open.single())
    }

    @Test
    fun `screen off closes a session that has no pause`() {
        val r = SessionBuilder.build(
            listOf(ev(0, RawEventType.RESUMED, "a"), ev(30_000, RawEventType.SCREEN_OFF)),
            nowMs = 99_000,
        )
        assertEquals(30_000L, r.closed.single().durationMs)
        assertTrue(r.open.isEmpty())
    }

    @Test
    fun `activity switch inside one app is merged into a single open`() {
        val r = SessionBuilder.build(
            listOf(
                ev(0, RawEventType.RESUMED, "a"), ev(10_000, RawEventType.PAUSED, "a"),
                ev(10_500, RawEventType.RESUMED, "a"), ev(20_000, RawEventType.PAUSED, "a"),
            ),
            nowMs = 30_000,
        )
        assertEquals(AppSession("a", 0, 20_000), r.closed.single())
    }

    @Test
    fun `checkpoint is earliest open session start`() {
        val r = SessionBuilder.build(listOf(ev(1000, RawEventType.RESUMED, "a")), nowMs = 5000)
        assertEquals(1000L, r.nextCheckpoint(previous = 0, nowMs = 5000))
    }

    @Test
    fun `per app aggregation counts time opens and hourly split`() {
        val sessions = listOf(
            AppSession("a", 0, 30 * min),
            AppSession("a", 59 * min, 61 * min),
            AppSession("b", 2 * hour, 2 * hour + 10 * min),
        )
        val usage = UsageAggregator.perApp(sessions, 0, 24 * hour, zone)
        assertEquals(listOf("a", "b"), usage.map { it.packageName })
        val a = usage.first()
        assertEquals(32 * min, a.totalMs)
        assertEquals(2, a.opens)
        assertEquals(31 * min, a.hourlyMs[0])
        assertEquals(1 * min, a.hourlyMs[1])
    }

    // ---- screen time + unlocks ----

    @Test
    fun `screen time sums on-off intervals and counts unlocks`() {
        val events = listOf(
            ev(8 * hour, RawEventType.SCREEN_ON), ev(8 * hour + 5, RawEventType.UNLOCK),
            ev(8 * hour + 10 * min, RawEventType.SCREEN_OFF),
            ev(9 * hour, RawEventType.SCREEN_ON), ev(9 * hour + 1, RawEventType.UNLOCK),
            ev(9 * hour + 20 * min, RawEventType.SCREEN_OFF),
        )
        val s = ScreenStatsCalculator.calculate(events, emptyList(), 0, 24 * hour, 24 * hour, zone)
        assertEquals(30 * min, s.totalScreenMs)
        assertEquals(2, s.unlocks)
        assertEquals(8 * hour, s.firstUseMs)
        assertEquals(9 * hour + 20 * min, s.lastUseMs)
        assertEquals(10 * min, s.hourlyMs[8])
    }

    @Test
    fun `screen on without off runs until now and gap is measured`() {
        val events = listOf(ev(10 * hour, RawEventType.SCREEN_ON))
        val s = ScreenStatsCalculator.calculate(events, emptyList(), 0, 24 * hour, 11 * hour, zone)
        assertEquals(hour, s.totalScreenMs)
        assertEquals(10 * hour, ScreenStatsCalculator.longestGapMs(s.intervals, 0, 11 * hour))
    }

    @Test
    fun `without screen events falls back to app sessions`() {
        val s = ScreenStatsCalculator.calculate(
            emptyList(), listOf(AppSession("a", hour, hour + 5 * min)), 0, 24 * hour, 24 * hour, zone,
        )
        assertEquals(5 * min, s.totalScreenMs)
        assertEquals(1, s.unlocks)
    }

    // ---- place stays ----

    private val home = SavedPlace(1, "Home", 18.5204, 73.8567, 100f)

    private fun fix(t: Long, lat: Double, lon: Double) = Fix(t, lat, lon, 20f, 0f, false, true)

    @Test
    fun `fixes inside radius are time at that place`() {
        val fixes = listOf(fix(0, 18.5204, 73.8567), fix(5 * min, 18.5205, 73.8568), fix(12 * min, 18.5204, 73.8567))
        val seg = PlaceTimeline.segments(fixes, listOf(home))
        assertEquals(1, seg.size)
        assertEquals(1L, seg.single().placeId)
        assertEquals(12 * min, PlaceTimeline.timePerPlace(seg, 0, hour)[1L])
        assertEquals(1, PlaceTimeline.stays(fixes, listOf(home)).size)
    }

    @Test
    fun `short visit under ten minutes is not a stay`() {
        val fixes = listOf(fix(0, 18.6, 73.9), fix(5 * min, 18.6, 73.9))
        assertTrue(PlaceTimeline.stays(fixes, listOf(home)).isEmpty())
    }

    @Test
    fun `away stay needs fixes clustered together`() {
        val far = listOf(fix(0, 18.6, 73.9), fix(6 * min, 18.6001, 73.9001), fix(12 * min, 18.6001, 73.9))
        val stay = PlaceTimeline.stays(far, listOf(home)).single()
        assertNull(stay.placeId)
        val travelling = listOf(fix(0, 18.60, 73.90), fix(6 * min, 18.62, 73.92), fix(12 * min, 18.64, 73.94))
        assertTrue(PlaceTimeline.stays(travelling, listOf(home)).isEmpty())
    }

    @Test
    fun `large gap between fixes counts as no data`() {
        val fixes = listOf(fix(0, 18.5204, 73.8567), fix(3 * hour, 18.5204, 73.8567))
        assertTrue(PlaceTimeline.segments(fixes, listOf(home)).isEmpty())
    }

    @Test
    fun `leaving home splits the interval between the two labels`() {
        val fixes = listOf(fix(0, 18.5204, 73.8567), fix(10 * min, 18.7, 73.9))
        val per = PlaceTimeline.timePerPlace(PlaceTimeline.segments(fixes, listOf(home)), 0, hour)
        assertEquals(5 * min, per[1L])
        assertEquals(5 * min, per[null])
    }

    // ---- indoor / outdoor classifier ----

    private fun sample(
        atPlace: Boolean = false,
        motion: MotionType = MotionType.STILL,
        speed: Float = 0f,
        wifi: Boolean = false,
        acc: Float = 50f,
        gps: Boolean = false,
    ) = ContextSample(atPlace, motion, speed, wifi, acc, gps)

    @Test
    fun `at saved place wins and is never outdoor`() {
        val r = ContextClassifier.classify(sample(atPlace = true, motion = MotionType.WALKING))
        assertEquals(PlaceContext.AT_SAVED_PLACE, r.context)
        assertEquals(false, r.probablyOutdoor)
    }

    @Test
    fun `walking away from places without wifi is probably outdoor`() {
        val r = ContextClassifier.classify(sample(motion = MotionType.WALKING))
        assertEquals(PlaceContext.MOVING, r.context)
        assertTrue(r.probablyOutdoor)
    }

    @Test
    fun `walking on wifi is not called outdoor without a good gps fix`() {
        assertEquals(false, ContextClassifier.classify(sample(motion = MotionType.WALKING, wifi = true)).probablyOutdoor)
        assertTrue(ContextClassifier.classify(sample(wifi = true, acc = 8f, gps = true)).probablyOutdoor)
    }

    @Test
    fun `still away from places is away and still, vehicle is not outdoor`() {
        assertEquals(PlaceContext.AWAY_STILL, ContextClassifier.classify(sample()).context)
        val v = ContextClassifier.classify(sample(motion = MotionType.VEHICLE, atPlace = true))
        assertEquals(PlaceContext.MOVING, v.context)
        assertEquals(false, v.probablyOutdoor)
    }

    @Test
    fun `unknown motion uses speed`() {
        assertEquals(PlaceContext.MOVING, ContextClassifier.classify(sample(motion = MotionType.UNKNOWN, speed = 3f)).context)
    }

    // ---- categories ----

    @Test
    fun `category priority is override then system then package hint then other`() {
        assertEquals(AppCategory.WORK, CategoryMapper.map("com.instagram.android", 4, AppCategory.WORK))
        assertEquals(AppCategory.SOCIAL, CategoryMapper.map("com.unknown", CategoryMapper.SYSTEM_SOCIAL, null))
        assertEquals(AppCategory.GAMES, CategoryMapper.map("com.x", CategoryMapper.SYSTEM_GAME, null))
        assertEquals(AppCategory.COMMUNICATION, CategoryMapper.map("com.whatsapp", -1, null))
        assertEquals(AppCategory.OTHER, CategoryMapper.map("com.random.thing", -1, null))
    }

    // ---- motion + steps ----

    @Test
    fun `time per motion uses next event as end`() {
        val events = listOf(ActivityEvent(0, MotionType.STILL), ActivityEvent(hour, MotionType.WALKING))
        val per = ActivitySegmenter.timePerMotion(events, 0, 24 * hour, 2 * hour)
        assertEquals(hour, per[MotionType.STILL])
        assertEquals(hour, per[MotionType.WALKING])
    }

    @Test
    fun `step counter resets after reboot are handled`() {
        var s = StepAccumulator.apply(null, 1000)
        s = StepAccumulator.apply(s, 1500)
        s = StepAccumulator.apply(s, 40)
        assertEquals(540L, s.steps)
    }

    // ---- formatting + insights ----

    @Test
    fun `durations are shown as hours and minutes`() {
        assertEquals("1h 20m", Formatters.duration(80 * min))
        assertEquals("45m", Formatters.duration(45 * min))
        assertEquals("2h", Formatters.duration(2 * hour))
        assertEquals("<1m", Formatters.duration(5_000))
    }

    @Test
    fun `insights mention app change night use and phone free gap`() {
        val hourly = List(24) { if (it == 0) 45 * min else 0L }
        val thisWeek = WeekSummary(10 * hour, 100, mapOf("Instagram" to 7 * hour), hourly, 6 * hour)
        val lastWeek = WeekSummary(8 * hour, 90, mapOf("Instagram" to 5 * hour), hourly, 5 * hour)
        val text = InsightGenerator.generate(thisWeek, lastWeek)
        assertTrue(text.any { it.startsWith("Instagram +40%") })
        assertTrue(text.any { it.contains("Night use 11pm-2am: 45m") })
        assertTrue(text.any { it.contains("Longest phone-free gap: 6h") })
        assertTrue(text.any { it.contains("25% higher") })
    }

    @Test
    fun `insights explain missing data`() {
        val empty = WeekSummary(0, 0, emptyMap(), List(24) { 0L }, 0)
        assertTrue(InsightGenerator.generate(empty, null).single().startsWith("Not enough data"))
    }

    // ---- range + brand ----

    @Test
    fun `range resolver gives whole days starting at 4 AM IST`() {
        val now = 10 * hour + 5 * 24 * hour
        val today = RangeResolver.resolve(RangeSelection(RangeType.TODAY), now, zone)
        // 04:00 AM IST on 6 Jan 1970 is 22:30 UTC on 5 Jan.
        assertEquals(5 * 24 * hour - 90 * min, today.fromMs)
        assertEquals(24 * hour, today.lengthMs)
        assertEquals(7 * 24 * hour, RangeResolver.resolve(RangeSelection(RangeType.DAYS_7), now, zone).lengthMs)
    }
}
