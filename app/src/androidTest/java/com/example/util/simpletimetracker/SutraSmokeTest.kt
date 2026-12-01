package com.example.util.simpletimetracker

import android.content.Context
import android.os.StrictMode
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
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
        prefs.clearAll()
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
        InsightsPrefs.get(context).clearAll()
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
            onView(withText(label("pi_nav_dashboard"))).perform(click())
            Thread.sleep(SETTLE_MS)
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
        }
    }

    @Test
    fun setupWizardOpensByItselfOnceWithEveryFeatureOn() {
        InsightsPrefs.get(context).wizardAutoShown = false
        ActivityScenario.launch<PhoneInsightsActivity>(PhoneInsightsActivity.intent(context)).use { scenario ->
            Thread.sleep(SETTLE_MS * 2)
            assertEquals(true, InsightsPrefs.get(context).wizardAutoShown)
            assertEquals(true, scenario.state.isAtLeast(Lifecycle.State.STARTED))
        }
    }

    private companion object {
        const val SETTLE_MS = 2500L
    }
}
