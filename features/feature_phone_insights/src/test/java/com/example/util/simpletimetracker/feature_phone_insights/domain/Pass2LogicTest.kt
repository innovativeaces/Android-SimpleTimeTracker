package com.example.util.simpletimetracker.feature_phone_insights.domain

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class MemoryStore : FlagStore {
    val states = HashMap<FeatureFlag, FlagState>()
    override fun read(flag: FeatureFlag): FlagState = states[flag] ?: FlagState()
    override fun write(flag: FeatureFlag, state: FlagState) {
        states[flag] = state
    }
}

class FeatureGateTest {

    private val gate = FeatureGate(MemoryStore())

    @Test
    fun `every feature starts on until the user switches it off`() {
        FeatureFlag.values().forEach { assertTrue(it.name, gate.isEnabled(it)) }
        gate.setEnabled(FeatureFlag.PLACES, false)
        assertFalse(gate.isEnabled(FeatureFlag.PLACES))
        assertFalse(gate.isEnabled(FeatureFlag.OUTDOOR_ESTIMATE))
    }

    @Test
    fun `consent queue asks usage access first then only what the on features need`() {
        val flags = com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
        val none: (com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem) -> Boolean = { false }
        val all = flags.consentQueue(FeatureFlag.values().toSet(), none).map { it.name }
        assertEquals("USAGE_ACCESS", all.first())
        assertFalse(all.contains("BACKGROUND_LOCATION"))
        assertEquals(all.size, all.toSet().size)
        val granted: (com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem) -> Boolean = { true }
        assertEquals(emptyList<Any>(), flags.consentQueue(FeatureFlag.values().toSet(), granted))
        val off = flags.consentQueue(setOf(FeatureFlag.DATA_USAGE), none).map { it.name }
        assertEquals(listOf("USAGE_ACCESS", "BATTERY"), off)
    }

    @Test
    fun `a feature the user switched off stays off`() {
        gate.setEnabled(FeatureFlag.STEPS, false)
        assertFalse(gate.isEnabled(FeatureFlag.STEPS))
    }

    @Test
    fun `a switched-on feature auto-disables after repeated failures`() {
        gate.setEnabled(FeatureFlag.DATA_USAGE, true)
        repeat(FeatureGate.MAX_FAILURES) { gate.recordFailure(FeatureFlag.DATA_USAGE) }
        assertFalse(gate.isEnabled(FeatureFlag.DATA_USAGE))
    }

    @Test
    fun `outdoor estimate needs places`() {
        gate.setEnabled(FeatureFlag.PLACES, false)
        gate.setEnabled(FeatureFlag.OUTDOOR_ESTIMATE, true)
        assertFalse(gate.isEnabled(FeatureFlag.OUTDOOR_ESTIMATE))
        gate.setEnabled(FeatureFlag.PLACES, true)
        assertTrue(gate.isEnabled(FeatureFlag.OUTDOOR_ESTIMATE))
    }

    @Test
    fun `guard returns null and does not run a disabled feature`() = runBlocking {
        gate.setEnabled(FeatureFlag.STEPS, false)
        var ran = false
        val result = gate.guard(FeatureFlag.STEPS) {
            ran = true
            1
        }
        assertNull(result)
        assertFalse(ran)
    }

    @Test
    fun `three failures in a row switch the feature off and the app keeps going`() = runBlocking {
        gate.setEnabled(FeatureFlag.DATA_USAGE, true)
        repeat(FeatureGate.MAX_FAILURES) {
            assertNull(gate.guard(FeatureFlag.DATA_USAGE) { error("boom") })
        }
        assertFalse(gate.isEnabled(FeatureFlag.DATA_USAGE))
        assertTrue(gate.wasAutoDisabled(FeatureFlag.DATA_USAGE))
    }

    @Test
    fun `a success resets the failure count`() = runBlocking {
        gate.setEnabled(FeatureFlag.STEPS, true)
        gate.guard(FeatureFlag.STEPS) { error("boom") }
        gate.guard(FeatureFlag.STEPS) { error("boom") }
        assertEquals(5, gate.guard(FeatureFlag.STEPS) { 5 })
        gate.guard(FeatureFlag.STEPS) { error("boom") }
        gate.guard(FeatureFlag.STEPS) { error("boom") }
        assertTrue(gate.isEnabled(FeatureFlag.STEPS))
    }

    @Test
    fun `turning a feature on again clears the automatic-off note`() {
        gate.setEnabled(FeatureFlag.ACTIVITY, true)
        repeat(FeatureGate.MAX_FAILURES) { gate.guardSync(FeatureFlag.ACTIVITY) { error("x") } }
        gate.setEnabled(FeatureFlag.ACTIVITY, true)
        assertTrue(gate.isEnabled(FeatureFlag.ACTIVITY))
        assertFalse(gate.wasAutoDisabled(FeatureFlag.ACTIVITY))
    }

    @Test
    fun `setup asks for usage access only`() {
        val none: (com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem) -> Boolean = { false }
        val missing = com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags.onboardingMissing(none)
        assertEquals(listOf("USAGE_ACCESS"), missing.map { it.name })
    }

    @Test
    fun `places asks location first then the tracking note, never background`() {
        val flags = com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
        val none: (com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem) -> Boolean = { false }
        assertEquals("LOCATION", flags.firstStep(FeatureFlag.PLACES, none)?.name)
        assertEquals("NOTIFICATIONS", flags.nextStep(FeatureFlag.PLACES, FeatureFlag.PLACES.permissions[0], none)?.name)
        assertNull(flags.nextStep(FeatureFlag.PLACES, FeatureFlag.PLACES.permissions[1], none))
        assertFalse(FeatureFlag.PLACES.permissions.map { it.name }.contains("BACKGROUND_LOCATION"))
    }

    @Test
    fun `express walk lists only what is missing, in the agreed order`() {
        val flags = com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
        val none: (com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem) -> Boolean = { false }
        assertEquals(
            listOf("USAGE_ACCESS", "BATTERY", "LOCATION", "NOTIFICATIONS", "BACKGROUND_LOCATION", "ACTIVITY_RECOGNITION", "NOTIFICATION_ACCESS"),
            flags.expressPending(none).map { it.name },
        )
        val usageOnly: (com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem) -> Boolean = { it.name == "USAGE_ACCESS" }
        assertEquals("BATTERY", flags.expressPending(usageOnly).first().name)
        assertTrue(flags.expressPending { true }.isEmpty())
    }

    @Test
    fun `granting location switches on places and activity switches on steps`() {
        val flags = com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
        val loc = com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem.LOCATION
        val act = com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem.ACTIVITY_RECOGNITION
        assertTrue(flags.expressFlags(loc).contains(FeatureFlag.PLACES))
        assertTrue(flags.expressFlags(act).containsAll(listOf(FeatureFlag.STEPS, FeatureFlag.ACTIVITY)))
    }

    @Test
    fun `steps and activity ask for activity recognition alone`() {
        listOf(FeatureFlag.STEPS, FeatureFlag.ACTIVITY).forEach {
            assertEquals(listOf("ACTIVITY_RECOGNITION"), it.permissions.map { p -> p.name })
        }
    }
}

class RestrictedSettingsTest {

    @Test
    fun `file install on android 13 is likely restricted`() {
        assertTrue(com.example.util.simpletimetracker.feature_phone_insights.permissions.RestrictedSettings.isLikelyRestricted(33, 3, null))
        assertTrue(com.example.util.simpletimetracker.feature_phone_insights.permissions.RestrictedSettings.isLikelyRestricted(34, 4, 1))
    }

    @Test
    fun `store install or older android is not restricted`() {
        val r = com.example.util.simpletimetracker.feature_phone_insights.permissions.RestrictedSettings
        assertFalse(r.isLikelyRestricted(33, 2, null))
        assertFalse(r.isLikelyRestricted(33, null, null))
        assertFalse(r.isLikelyRestricted(32, 3, null))
    }

    @Test
    fun `app op saying ignored is restricted even with unknown install source`() {
        val r = com.example.util.simpletimetracker.feature_phone_insights.permissions.RestrictedSettings
        assertTrue(r.isLikelyRestricted(33, 0, 1))
        assertTrue(r.isLikelyRestricted(34, null, 1))
        assertFalse(r.isLikelyRestricted(32, 0, 1))
    }

    @Test
    fun `app op saying allowed means already unlocked`() {
        assertFalse(com.example.util.simpletimetracker.feature_phone_insights.permissions.RestrictedSettings.isLikelyRestricted(33, 3, 0))
    }
}

class PlaceStayClusteringTest {

    private val min = 60_000L
    private val office = SavedPlace(7, "Office", 18.5, 73.8, 100f)

    private fun fix(t: Long, lat: Double, lon: Double) = Fix(t, lat, lon, 20f, 0f, false, true)

    @Test
    fun `exactly ten minutes at a saved place is a stay`() {
        val stays = PlaceTimeline.stays(listOf(fix(0, 18.5, 73.8), fix(10 * min, 18.5, 73.8)), listOf(office))
        assertEquals(1, stays.size)
        assertEquals(7L, stays[0].placeId)
        assertEquals(10 * min, stays[0].durationMs)
    }

    @Test
    fun `nine minutes is not a stay`() {
        val stays = PlaceTimeline.stays(listOf(fix(0, 18.5, 73.8), fix(9 * min, 18.5, 73.8)), listOf(office))
        assertTrue(stays.isEmpty())
    }

    @Test
    fun `two visits to the same place with an away trip between are two stays`() {
        val fixes = listOf(
            fix(0, 18.5, 73.8), fix(15 * min, 18.5, 73.8),
            fix(20 * min, 18.6, 73.9),
            fix(25 * min, 18.5, 73.8), fix(45 * min, 18.5, 73.8),
        )
        val stays = PlaceTimeline.stays(fixes, listOf(office))
        assertEquals(listOf<Long?>(7L, 7L), stays.map { it.placeId })
    }

    @Test
    fun `away fixes that drift beyond the cluster radius are split`() {
        // 0.01 degrees is about 1.1 km, far outside 150 m.
        val fixes = listOf(fix(0, 18.60, 73.9), fix(12 * min, 18.60, 73.9), fix(24 * min, 18.61, 73.9), fix(30 * min, 18.61, 73.9))
        val stays = PlaceTimeline.stays(fixes, emptyList())
        assertEquals(1, stays.size)
        assertNull(stays[0].placeId)
        assertEquals(12 * min, stays[0].durationMs)
    }

    @Test
    fun `time per place counts away as null and clips to the day`() {
        val fixes = listOf(fix(0, 18.5, 73.8), fix(10 * min, 18.5, 73.8), fix(20 * min, 18.5, 73.8))
        val per = PlaceTimeline.timePerPlace(PlaceTimeline.segments(fixes, listOf(office)), 5 * min, 15 * min)
        assertEquals(10 * min, per[7L])
        assertFalse(per.containsKey(null))
    }
}

class ActivityAggregationTest {

    private val min = 60_000L

    @Test
    fun `each event lasts until the next one and is clipped to the range`() {
        val events = listOf(
            ActivityEvent(0, MotionType.STILL),
            ActivityEvent(30 * min, MotionType.WALKING),
            ActivityEvent(40 * min, MotionType.VEHICLE),
        )
        val totals = ActivitySegmenter.timePerMotion(events, 10 * min, 50 * min, 50 * min)
        assertEquals(20 * min, totals[MotionType.STILL])
        assertEquals(10 * min, totals[MotionType.WALKING])
        assertEquals(10 * min, totals[MotionType.VEHICLE])
    }

    @Test
    fun `one old event does not run forever`() {
        val day = 24 * 60 * min
        val totals = ActivitySegmenter.timePerMotion(listOf(ActivityEvent(0, MotionType.STILL)), 0, 3 * day, 3 * day)
        assertEquals(12 * 60 * min, totals[MotionType.STILL])
    }

    @Test
    fun `motion estimated from fixes follows speed`() {
        // 0.0009 degrees latitude is about 100 m.
        fun f(t: Long, lat: Double) = Fix(t, lat, 73.8, 10f, 0f, false, false)
        val events = MotionFromFixes.estimate(listOf(f(0, 18.5), f(5 * min, 18.5), f(6 * min, 18.5009), f(7 * min, 18.55)))
        assertEquals(MotionType.STILL, events[0].motion)
        assertEquals(MotionType.WALKING, events[1].motion)
        assertEquals(MotionType.VEHICLE, events[2].motion)
    }
}

class StepBaselineTest {

    @Test
    fun `steps add up from the counter during one day`() {
        var state = StepAccumulator.startOfDay(null, 1000)
        state = StepAccumulator.apply(state, 1500)
        state = StepAccumulator.apply(state, 1800)
        assertEquals(800L, state.steps)
    }

    @Test
    fun `new day continues from yesterday's last reading`() {
        val yesterday = StepAccumulator.State(steps = 4000, lastRaw = 9000)
        val today = StepAccumulator.startOfDay(yesterday, 9250)
        assertEquals(250L, today.steps)
        assertEquals(9250L, today.lastRaw)
    }

    @Test
    fun `reboot resets the counter without losing the day total`() {
        val before = StepAccumulator.State(steps = 3000, lastRaw = 12000)
        val after = StepAccumulator.apply(before, 120)
        assertEquals(3120L, after.steps)
    }

    @Test
    fun `first ever reading counts zero steps`() {
        assertEquals(0L, StepAccumulator.startOfDay(null, 5555).steps)
    }
}

class DataUsageAggregationTest {

    @Test
    fun `uids are mapped to packages and mobile plus wifi are kept apart`() {
        val rows = DataUsageAggregator.rowsForDay(
            1000L,
            mobileByUid = mapOf(1 to 100L, 2 to 50L),
            wifiByUid = mapOf(1 to 400L, 3 to 10L),
            uidToPackage = mapOf(1 to "chat", 2 to "maps"),
        )
        assertEquals(2, rows.size)
        val chat = rows.first { it.packageName == "chat" }
        assertEquals(100L, chat.mobileBytes)
        assertEquals(400L, chat.wifiBytes)
    }

    @Test
    fun `two uids of the same package are summed and empty rows are dropped`() {
        val rows = DataUsageAggregator.rowsForDay(
            0L, mapOf(1 to 10L, 2 to 5L, 3 to 0L), emptyMap(), mapOf(1 to "a", 2 to "a", 3 to "b"),
        )
        assertEquals(1, rows.size)
        assertEquals(15L, rows[0].mobileBytes)
    }

    @Test
    fun `per app sums days and sorts biggest first`() {
        val rows = listOf(
            DataUsageRow("a", 0, 10, 10),
            DataUsageRow("a", 1, 10, 0),
            DataUsageRow("b", 0, 0, 100),
            DataUsageRow("c", 0, 0, 0),
        )
        val apps = DataUsageAggregator.perApp(rows)
        assertEquals(listOf("b", "a"), apps.map { it.packageName })
        assertEquals(30L, apps[1].totalBytes)
    }
}

class RetentionTest {

    private val day = 24L * 3_600_000

    @Test
    fun `cutoff is the chosen number of days back`() {
        assertEquals(1000 * day - 30 * day, Retention.cutoffMs(1000 * day, 30))
        assertEquals(1000 * day - 14 * day, Retention.cutoffMs(1000 * day, 14))
    }

    @Test
    fun `unknown values fall back to ninety days so data is never wiped by mistake`() {
        assertEquals(90, Retention.sanitize(0))
        assertEquals(90, Retention.sanitize(-5))
        assertEquals(1000 * day - 90 * day, Retention.cutoffMs(1000 * day, 1))
    }
}

class IndiaTimeTest {

    // 2026-11-30T22:30:00Z is exactly 04:00 AM IST on 1 December 2026, the start of a Sutra day.
    private val dayStart = java.time.Instant.parse("2026-11-30T22:30:00Z").toEpochMilli()
    private val dayMs = 86_400_000L

    @Test
    fun `day starts at 4 AM IST`() {
        assertEquals(dayStart, IndiaTime.startOfDay(dayStart))
        assertEquals(dayStart, IndiaTime.startOfDay(dayStart + dayMs - 1))
    }

    @Test
    fun `3 59 AM is still the previous day and 4 00 AM starts the next`() {
        assertEquals(dayStart - dayMs, IndiaTime.startOfDay(dayStart - 1))
        assertEquals(java.time.LocalDate.of(2026, 11, 30), IndiaTime.toLocalDate(dayStart - 1))
        assertEquals(java.time.LocalDate.of(2026, 12, 1), IndiaTime.toLocalDate(dayStart))
    }

    @Test
    fun `1 30 AM at night belongs to the previous day`() {
        val oneThirtyAm = dayStart + dayMs - (2 * 60 + 30) * 60_000L // 01:30 AM on 2 Dec IST
        assertEquals("01:30 AM", IndiaTime.time(oneThirtyAm))
        assertEquals(dayStart, IndiaTime.startOfDay(oneThirtyAm))
    }

    @Test
    fun `times use a 12 hour clock with AM and PM and dates are dd mm yyyy`() {
        val nineTwelveAm = dayStart + (5 * 60 + 12) * 60_000L // 09:12 AM IST
        val twoThirtyPm = dayStart + (10 * 60 + 30) * 60_000L // 02:30 PM IST
        assertEquals("09:12 AM", IndiaTime.time(nineTwelveAm))
        assertEquals("02:30 PM", IndiaTime.time(twoThirtyPm))
        assertEquals("01/12/2026", IndiaTime.numericDate(nineTwelveAm))
        assertEquals("Tue, 1 Dec 2026", IndiaTime.date(nineTwelveAm))
    }

    @Test
    fun `report label names the 4 AM window`() {
        assertEquals("Tue, 1 Dec 2026 (4:00 AM – 4:00 AM)", IndiaTime.dayLabel(dayStart + 3_600_000L))
    }

    @Test
    fun `week starts on Monday at 4 AM`() {
        // Tue 1 Dec 2026 is in the week that began Mon 30 Nov 2026 04:00 IST = 29 Nov 22:30 UTC.
        assertEquals(java.time.Instant.parse("2026-11-29T22:30:00Z").toEpochMilli(), IndiaTime.startOfWeek(dayStart + 3_600_000L))
    }
}
