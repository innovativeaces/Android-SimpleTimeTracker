package com.example.util.simpletimetracker

import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withSubstring
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.util.simpletimetracker.utils.BaseUiTest
import com.example.util.simpletimetracker.utils.NavUtils
import com.example.util.simpletimetracker.utils.checkViewDoesNotExist
import com.example.util.simpletimetracker.utils.checkViewIsDisplayed
import com.example.util.simpletimetracker.utils.clickOnViewWithId
import com.example.util.simpletimetracker.utils.clickOnViewWithText
import com.example.util.simpletimetracker.utils.longClickOnView
import com.example.util.simpletimetracker.utils.tryAction
import com.example.util.simpletimetracker.utils.withCardColor
import com.example.util.simpletimetracker.utils.withTag
import com.google.android.material.R
import dagger.hilt.android.testing.HiltAndroidTest
import org.hamcrest.Matchers.allOf
import org.junit.Test
import org.junit.runner.RunWith
import com.example.util.simpletimetracker.core.R as coreR
import com.example.util.simpletimetracker.feature_base_adapter.R as baseR
import com.example.util.simpletimetracker.feature_change_record_type.R as changeRecordTypeR

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class DeleteRecordTypeTest : BaseUiTest() {

    @Test
    fun quickDelete() {
        val name = "Test"

        // Add data
        testUtils.addActivity(name)
        testUtils.addRecord(name)
        Thread.sleep(1000)

        // Check
        checkViewIsDisplayed(allOf(withId(baseR.id.viewRecordTypeItem), hasDescendant(withText(name))))
        NavUtils.openRecordsScreen()
        checkViewIsDisplayed(allOf(withId(baseR.id.viewRecordItem), hasDescendant(withText(name))))
        NavUtils.openRunningRecordsScreen()

        // Delete
        longClickOnView(allOf(withId(baseR.id.viewRecordTypeItem), hasDescendant(withText(name))))
        clickOnViewWithId(changeRecordTypeR.id.btnChangeRecordTypeDelete)
        clickOnViewWithText(coreR.string.ok)

        // Check
        checkViewDoesNotExist(allOf(withId(baseR.id.viewRecordTypeItem), hasDescendant(withText(name))))
        NavUtils.openRecordsScreen()
        checkViewDoesNotExist(withText(name))
    }
}
