package com.example.util.simpletimetracker

import android.content.Context
import android.os.StrictMode
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Launches the real Sutra screens with the same strict main-thread policy the debug app uses, but
 * with penaltyDeath, so any disk or network access on the main thread fails the test instead of
 * only showing a dialog. Runs without the Hilt test app on purpose: Sutra does not use Hilt.
 */
@RunWith(AndroidJUnit4::class)
class SutraSmokeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private var oldPolicy: StrictMode.ThreadPolicy? = null

    @Before
    fun setUp() {
        try {
            seedPrefsAndStrictMode()
        } catch (e: Throwable) {
            throw AssertionError("setUp failed: $e", e)
        }
    }

    private fun seedPrefsAndStrictMode() {
        val prefs = InsightsPrefs.get(context)
        prefs.consentTimeMs = System.currentTimeMillis()
        prefs.consentVersion = InsightsPrefs.CONSENT_VERSION
        prefs.onboardingDone = true
        prefs.wizardAutoShown = true
        instrumentation.runOnMainSync {
            oldPolicy = StrictMode.getThreadPolicy()
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().penaltyDeath().build())
        }
    }

    @After
    fun tearDown() {
        oldPolicy?.let { old -> instrumentation.runOnMainSync { StrictMode.setThreadPolicy(old) } }
    }

    private fun label(name: String): String {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        return context.getString(id)
    }

    @Test
    fun dashboardThenSettingsThenBackToDashboard() {
        ActivityScenario.launch<PhoneInsightsActivity>(PhoneInsightsActivity.intent(context)).use { scenario ->
            Thread.sleep(SETTLE_MS)
            onView(withText(label("pi_nav_settings"))).perform(click())
            Thread.sleep(SETTLE_MS)
            onView(withContentDescription(label("pi_nav_today"))).perform(click())
            Thread.sleep(SETTLE_MS)
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    @Test
    fun allFeaturesStartOnAndNoPermissionPageOpensByItself() {
        ActivityScenario.launch<PhoneInsightsActivity>(PhoneInsightsActivity.intent(context)).use { scenario ->
            Thread.sleep(SETTLE_MS * 2)
            val gate = InsightsPrefs.get(context).gate
            listOf(FeatureFlag.PLACES, FeatureFlag.STEPS, FeatureFlag.ACTIVITY, FeatureFlag.NOTIFICATION_COUNTS, FeatureFlag.DATA_USAGE)
                .forEach { assertEquals(it.name, true, gate.isEnabled(it)) }
            // The dashboard stays in front: no permission page is opened without a tap.
            assertEquals(true, scenario.state.isAtLeast(Lifecycle.State.RESUMED))
            onView(withText(label("pi_nav_settings"))).check(matches(isDisplayed()))
            // Consent given and nothing left to ask: the first screen is Today, not a setup page.
            onView(withContentDescription(label("pi_nav_today"))).check(matches(isDisplayed()))
        }
    }

    private companion object {
        const val SETTLE_MS = 2500L
    }
}
