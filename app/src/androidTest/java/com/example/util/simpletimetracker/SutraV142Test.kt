package com.example.util.simpletimetracker

import android.app.NotificationManager
import android.content.Context
import android.widget.FrameLayout
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withTagValue
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.UsageHistory
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitBridge
import com.example.util.simpletimetracker.feature_phone_insights.habit.RecapWorker
import com.example.util.simpletimetracker.feature_phone_insights.ui.HistoryViews
import com.example.util.simpletimetracker.feature_phone_insights.ui.OffPhoneUi
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity
import com.example.util.simpletimetracker.feature_phone_insights.ui.ReportTabFragment
import com.example.util.simpletimetracker.feature_phone_insights.ui.SutraTodayWidget
import com.example.util.simpletimetracker.feature_phone_insights.ui.Ui
import com.example.util.simpletimetracker.sutra.SutraEntryPoint
import com.example.util.simpletimetracker.utils.BaseUiTest
import com.example.util.simpletimetracker.utils.nestedScrollTo
import com.example.util.simpletimetracker.utils.tryAction
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matchers.`is`
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * v1.4.2 parts: daily recap notification, home widget, usage history charts, "Now doing" quick switch,
 * fill-gap sheet and typed activities. Starts from an empty tracker (BaseUiTest clears it).
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SutraV142Test : BaseUiTest() {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext

    @Before
    fun consentAndBridge() {
        val prefs = InsightsPrefs.get(context)
        prefs.consentTimeMs = System.currentTimeMillis()
        prefs.consentVersion = InsightsPrefs.CONSENT_VERSION
        prefs.onboardingDone = true
        prefs.wizardAutoShown = true
        prefs.recapEnabled = true
        // The Hilt test application does not run TimeTrackerApp, so connect Sutra to the tracker here.
        HabitBridge.install { EntryPointAccessors.fromApplication(context, SutraEntryPoint::class.java).habitSource() }
    }

    private fun runningName(): String? = runBlocking {
        val now = System.currentTimeMillis()
        HabitBridge.blocks(now - DAY_MS, now).firstOrNull { it.running }?.name
    }

    private fun waitFor(timeoutMs: Long = 8_000, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (check()) return true
            Thread.sleep(POLL_MS)
        }
        return check()
    }

    // ---- recap ----

    @Test
    fun recapIsPostedAndTappingItOpensTheReportTab() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(RecapWorker.NOTIFICATION_ID)

        assertTrue("recap should be posted", runBlocking { RecapWorker.postNow(context) })

        assertTrue("notification visible", waitFor { manager.activeNotifications.any { it.id == RecapWorker.NOTIFICATION_ID } })
        val posted = manager.activeNotifications.first { it.id == RecapWorker.NOTIFICATION_ID }
        val monitor = instrumentation.addMonitor(PhoneInsightsActivity::class.java.name, null, false)
        posted.notification.contentIntent.send()
        val activity = instrumentation.waitForMonitorWithTimeout(monitor, ACTIVITY_WAIT_MS)
        assertNotNull("tapping the recap opens Sutra", activity)
        val fragmentActivity = activity as FragmentActivity
        assertTrue(
            "Report tab is shown",
            waitFor { fragmentActivity.supportFragmentManager.fragments.any { it is ReportTabFragment } },
        )
        manager.cancel(RecapWorker.NOTIFICATION_ID)
        instrumentation.runOnMainSync { fragmentActivity.finish() }
    }

    // ---- widget ----

    @Test
    fun widgetBuildsWithEmptyData() {
        val views = runBlocking { SutraTodayWidget.buildViews(context) }
        instrumentation.runOnMainSync { views.apply(context, FrameLayout(context)) }
    }

    @Test
    fun widgetBuildsWithSampleData() {
        testUtils.addActivity("Office Work")
        val id = runBlocking { HabitBridge.activityForTypedName("Office Work") }
        assertTrue(id != 0L)
        runBlocking { HabitBridge.switchTo(id) }
        val views = runBlocking { SutraTodayWidget.buildViews(context) }
        instrumentation.runOnMainSync { views.apply(context, FrameLayout(context)) }
    }

    // ---- usage history ----

    @Test
    fun weekStripAndHeatmapRenderWithSampleData() {
        val day = 86_400_000L
        val first = System.currentTimeMillis() - 7 * day
        val heat = Array(7) { d -> LongArray(UsageHistory.HOURS) { h -> if (h % 3 == 0) (d + 1) * 600_000L else 0L } }
        val sample = UsageHistory(first, LongArray(7) { (it + 1) * 3_600_000L }, heat)
        val empty = UsageHistory(first, LongArray(7), Array(7) { LongArray(UsageHistory.HOURS) })
        instrumentation.runOnMainSync {
            val ui = Ui(context)
            listOf(sample, empty).forEach { history ->
                listOf(HistoryViews.weekStrip(ui, history), HistoryViews.heatmap(ui, history)).forEach { view ->
                    val parent = FrameLayout(context)
                    parent.addView(view)
                    parent.measure(
                        android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
                    )
                    parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)
                    // Recording draws every operation without allocating a bitmap (the test process heap is small).
                    val picture = android.graphics.Picture()
                    parent.draw(picture.beginRecording(parent.measuredWidth.coerceAtLeast(1), parent.measuredHeight.coerceAtLeast(1)))
                    picture.endRecording()
                    assertTrue(picture.width > 0)
                }
            }
        }
    }

    // ---- quick switch ----

    @Test
    fun quickSwitchStartsOneActivityAndStopsTheOther() {
        testUtils.addActivity("Office Work")
        testUtils.addActivity("Meeting")
        ActivityScenario.launch<PhoneInsightsActivity>(PhoneInsightsActivity.intent(context)).use {
            tryAction { onView(withText("Now doing")).check(matches(isDisplayed())) }
            tryAction { onView(withText("Office Work")).perform(scrollTo(), click()) }
            assertTrue(waitFor { runningName() == "Office Work" })
            tryAction { onView(withText("Meeting")).perform(scrollTo(), click()) }
            assertTrue(waitFor { runningName() == "Meeting" })
            val running = runBlocking {
                val now = System.currentTimeMillis()
                HabitBridge.blocks(now - DAY_MS, now).count { it.running }
            }
            assertEquals("only one activity runs after a switch", 1, running)
            tryAction { onView(withText("Stop")).perform(scrollTo(), click()) }
            assertTrue(waitFor { runningName() == null })
        }
    }

    // ---- fill gap and typed activity ----

    @Test
    fun fillGapSheetSavesAChosenActivity() {
        testUtils.addActivity("Office Work")
        ActivityScenario.launch<PhoneInsightsActivity>(PhoneInsightsActivity.intent(context)).use {
            tryAction { onView(withText("What were you doing? Tap to add")).perform(nestedScrollTo(), click()) }
            tryAction { onView(withText("What were you doing?")).check(matches(isDisplayed())) }
            tryAction { onView(withText("Office Work")).perform(scrollTo(), click()) }
            onView(withText(OffPhoneUi.SAVE_LABEL)).perform(click())
            assertTrue(waitFor { recordNames().contains("Office Work") })
        }
    }

    @Test
    fun typedActivityIsCreatedAndSavedForTheGap() {
        ActivityScenario.launch<PhoneInsightsActivity>(PhoneInsightsActivity.intent(context)).use {
            tryAction { onView(withText("What were you doing? Tap to add")).perform(nestedScrollTo(), click()) }
            tryAction { onView(withTagValue(`is`(OffPhoneUi.FIELD_TAG))).perform(replaceText("Bank visit"), closeSoftKeyboard()) }
            onView(withText(OffPhoneUi.SAVE_LABEL)).perform(click())
            assertTrue(waitFor { recordNames().contains("Bank visit") })
            // Typing the same name in other letters reuses the activity instead of making a second one.
            val again = runBlocking { HabitBridge.activityForTypedName("  bank   VISIT ") }
            val first = runBlocking { HabitBridge.activityForTypedName("Bank visit") }
            assertEquals(first, again)
        }
    }

    @Test
    fun savingOverAnExistingRecordIsTrimmedNotOverlapped() {
        // Records are stored in whole seconds.
        val now = System.currentTimeMillis() / 1000 * 1000
        testUtils.addActivity("Meeting")
        testUtils.addActivity("Lunch")
        testUtils.addRecord("Meeting", timeStarted = now - 3 * HOUR_MS, timeEnded = now - 2 * HOUR_MS)
        val lunch = runBlocking { HabitBridge.activityForTypedName("Lunch") }
        val existing = runBlocking { HabitBridge.blocks(now - DAY_MS, now) }
        val saved = runBlocking { HabitBridge.saveRange(lunch, now - 4 * HOUR_MS, now - HOUR_MS, existing, now) }
        assertEquals(2, saved.size)
        assertEquals(now - 4 * HOUR_MS, saved.first().startMs)
        assertEquals(now - 3 * HOUR_MS, saved.first().endMs)
        assertEquals(now - 2 * HOUR_MS, saved.last().startMs)
        val blocks = runBlocking { HabitBridge.blocks(now - DAY_MS, now) }.sortedBy { it.startMs }
        blocks.zipWithNext().forEach { (a, b) -> assertTrue("no overlap", a.endMs <= b.startMs) }
    }

    // ---- default activities ----

    @Test
    fun defaultActivitiesIncludeWashroomLunchAndTeaBreak() {
        val names = com.example.util.simpletimetracker.sutra.SutraPresets.groups.flatMap { g -> g.activities.map { it.name } }
        listOf("Washroom / Break", "Lunch", "Tea break", "Break").forEach { assertTrue(it, names.contains(it)) }
    }

    @Test
    fun peopleWhoAlreadyHadTheFirstSetGetTheExtrasOnce() {
        testUtils.addActivity("Meeting")
        context.getSharedPreferences("sutra_starter", Context.MODE_PRIVATE).edit()
            .putBoolean("presets_seeded", true).putBoolean("extras_v142", false).commit()
        val first = runBlocking { HabitBridge.pickerActivities() }.map { it.name }
        listOf("Washroom / Break", "Lunch", "Tea break").forEach { assertTrue(it, first.contains(it)) }
        val second = runBlocking { HabitBridge.pickerActivities() }.map { it.name }
        assertEquals("added only once", first.size, second.size)
    }

    @Test
    fun savingTheSameRangeTwiceWithAStaleListStillDoesNotOverlap() {
        val now = System.currentTimeMillis() / 1000 * 1000
        testUtils.addActivity("Meeting")
        val id = runBlocking { HabitBridge.activityForTypedName("Meeting") }
        val first = runBlocking { HabitBridge.saveRange(id, now - 2 * HOUR_MS, now - HOUR_MS, emptyList(), now) }
        val second = runBlocking { HabitBridge.saveRange(id, now - 2 * HOUR_MS, now - HOUR_MS, emptyList(), now) }
        assertEquals(1, first.size)
        assertTrue("second save is trimmed away", second.isEmpty())
        assertEquals(1, recordNames().count { it == "Meeting" })
    }

    private fun recordNames(): List<String> = runBlocking {
        val now = System.currentTimeMillis()
        HabitBridge.blocks(now - DAY_MS, now).map { it.name }
    }

    private companion object {
        const val DAY_MS = 86_400_000L
        const val HOUR_MS = 3_600_000L
        const val POLL_MS = 250L
        const val ACTIVITY_WAIT_MS = 10_000L
    }
}
