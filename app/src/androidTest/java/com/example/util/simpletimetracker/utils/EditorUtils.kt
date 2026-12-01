package com.example.util.simpletimetracker.utils

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.Visibility
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.example.util.simpletimetracker.feature_change_record_type.R as changeRecordTypeR

/**
 * The activity editor loads its "more fields" state from the preferences a moment after it opens (and after a chooser
 * closes). Waits, up to [WAIT_MS], until the note field is part of the screen, so the scroll that follows has a target.
 * It never taps "More": that would flip the saved preference and hide the fields.
 */
fun ensureTypeAdditionalFieldsShown() {
    val end = System.currentTimeMillis() + WAIT_MS
    while (System.currentTimeMillis() < end) {
        val shown = try {
            onView(withId(changeRecordTypeR.id.etChangeRecordTypeNote)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)))
            true
        } catch (e: Throwable) {
            false
        }
        if (shown) return
        Thread.sleep(POLL_MS)
    }
}

private const val WAIT_MS = 10_000L
private const val POLL_MS = 500L
