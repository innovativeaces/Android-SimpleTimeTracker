package com.example.util.simpletimetracker.utils

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.Visibility
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.example.util.simpletimetracker.feature_change_record_type.R as changeRecordTypeR

/**
 * The activity editor loads its "more fields" state from the preferences a moment after it opens. Waits for it and, if the
 * extra fields (note, default duration) are still collapsed, opens them, so the following scroll has something to scroll to.
 */
fun ensureTypeAdditionalFieldsShown() {
    Thread.sleep(SETTLE_MS)
    val shown = try {
        onView(withId(changeRecordTypeR.id.etChangeRecordTypeNote)).check(androidx.test.espresso.assertion.ViewAssertions.matches(withEffectiveVisibility(Visibility.VISIBLE)))
        true
    } catch (e: Throwable) {
        false
    }
    if (!shown) onView(withId(changeRecordTypeR.id.tvChangeRecordTypeMoreFields)).perform(click())
}

private const val SETTLE_MS = 1500L
