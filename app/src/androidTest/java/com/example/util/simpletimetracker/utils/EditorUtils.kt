package com.example.util.simpletimetracker.utils

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.Visibility
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.example.util.simpletimetracker.feature_change_record_type.R as changeRecordTypeR

/**
 * The activity editor takes the "more fields" state from the preferences a moment after it opens. On a slow emulator the
 * first value can be lost and the note and default duration stay collapsed. Waits for them and, if they never show, taps
 * "More" (one tap can only restore the saved flag, so it is repeated) until the note field is part of the screen.
 */
fun ensureTypeAdditionalFieldsShown() {
    repeat(MAX_TAPS) {
        if (waitForNote()) return
        try {
            onView(withId(changeRecordTypeR.id.tvChangeRecordTypeMoreFields)).perform(click())
        } catch (e: Throwable) {
            // The editor is not in its closed state yet; the next round waits again.
        }
    }
    waitForNote()
}

private fun waitForNote(): Boolean {
    val end = System.currentTimeMillis() + WAIT_MS
    while (System.currentTimeMillis() < end) {
        val shown = try {
            onView(withId(changeRecordTypeR.id.etChangeRecordTypeNote)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)))
            true
        } catch (e: Throwable) {
            false
        }
        if (shown) return true
        Thread.sleep(POLL_MS)
    }
    return false
}

private const val MAX_TAPS = 3
private const val WAIT_MS = 4_000L
private const val POLL_MS = 500L
