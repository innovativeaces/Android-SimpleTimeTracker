package com.example.util.simpletimetracker

import android.view.View
import androidx.annotation.ColorInt
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.action.GeneralLocation
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isSelected
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withParent
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.util.simpletimetracker.core.mapper.ColorMapper
import com.example.util.simpletimetracker.utils.BaseUiTest
import com.example.util.simpletimetracker.utils.NavUtils
import com.example.util.simpletimetracker.utils.checkSliderValue
import com.example.util.simpletimetracker.utils.checkViewDoesNotExist
import com.example.util.simpletimetracker.utils.checkViewIsDisplayed
import com.example.util.simpletimetracker.utils.checkViewIsNotDisplayed
import com.example.util.simpletimetracker.utils.clickLocation
import com.example.util.simpletimetracker.utils.clickOnRecyclerItem
import com.example.util.simpletimetracker.utils.clickOnViewWithId
import com.example.util.simpletimetracker.utils.clickOnViewWithText
import com.example.util.simpletimetracker.utils.longClickOnView
import com.example.util.simpletimetracker.utils.scrollRecyclerToView
import com.example.util.simpletimetracker.utils.tryAction
import com.example.util.simpletimetracker.utils.typeTextIntoView
import com.example.util.simpletimetracker.utils.withCardColorInt
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.Matcher
import org.junit.Test
import org.junit.runner.RunWith
import com.example.util.simpletimetracker.core.R as coreR
import com.example.util.simpletimetracker.feature_base_adapter.R as baseR
import com.example.util.simpletimetracker.feature_change_category.R as changeCategoryR
import com.example.util.simpletimetracker.feature_change_record_tag.R as changeRecordTagR
import com.example.util.simpletimetracker.feature_change_activity_filter.R as changeActivityFilterTagR
import com.example.util.simpletimetracker.feature_change_record_type.R as changeRecordTypeR
import com.example.util.simpletimetracker.feature_dialogs.R as dialogsR

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class CustomColorTest : BaseUiTest() {

    @Test
    fun colorSelectionDialog() {
        tryAction { clickOnViewWithText(coreR.string.running_records_add_type) }

        // Open color selection dialog
        clickOnViewWithText(coreR.string.change_record_type_color_hint)
        scrollRecyclerToView(changeRecordTypeR.id.rvChangeRecordTypeColor, withId(baseR.id.layoutColorPaletteItem))
        clickOnRecyclerItem(changeRecordTypeR.id.rvChangeRecordTypeColor, withId(baseR.id.layoutColorPaletteItem))

        checkViewIsDisplayed(withText(coreR.string.color_selection_base_color_hint))
        checkViewIsDisplayed(withText(coreR.string.color_selection_adjust_color_hint))
        checkViewIsDisplayed(withText(coreR.string.color_selection_final_color_hint))

        // Change slider hue
        onView(withId(dialogsR.id.sliderColorSelectionHue)).perform(clickLocation(GeneralLocation.CENTER_LEFT))
        checkSliderValue(dialogsR.id.sliderColorSelectionHue, 0)
        checkViewIsDisplayed(allOf(withId(dialogsR.id.etColorSelectionHue), withText("0")))

        onView(withId(dialogsR.id.sliderColorSelectionHue)).perform(clickLocation(GeneralLocation.CENTER_RIGHT))
        checkSliderValue(dialogsR.id.sliderColorSelectionHue, 360)
        checkViewIsDisplayed(allOf(withId(dialogsR.id.etColorSelectionHue), withText("360")))

        // Change hex
        typeTextIntoView(dialogsR.id.etColorSelectionHex, "#FF0000")
        checkColorState(
            finalColorInt = 0xffff0000.toInt(),
            colorRed = 255,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionHex, "#00FF00")
        checkColorState(
            finalColorInt = 0xff00ff00.toInt(),
            colorGreen = 255,
            colorHue = 120,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionHex, "#0000FF")
        checkColorState(
            finalColorInt = 0xff0000ff.toInt(),
            colorBlue = 255,
            colorHue = 240,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionHex, "#29a674")
        checkColorState(
            finalColorInt = 0xff29a674.toInt(),
            colorRed = 41,
            colorGreen = 166,
            colorBlue = 116,
            colorHue = 156,
            colorSaturation = 75,
            colorValue = 65,
        )

        // Change RGB
        typeTextIntoView(dialogsR.id.etColorSelectionRed, "255")
        typeTextIntoView(dialogsR.id.etColorSelectionGreen, "0")
        typeTextIntoView(dialogsR.id.etColorSelectionBlue, "0")
        checkColorState(
            finalColorInt = 0xffff0000.toInt(),
            colorRed = 255,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionRed, "0")
        typeTextIntoView(dialogsR.id.etColorSelectionGreen, "255")
        typeTextIntoView(dialogsR.id.etColorSelectionBlue, "0")
        checkColorState(
            finalColorInt = 0xff00ff00.toInt(),
            colorGreen = 255,
            colorHue = 120,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionRed, "0")
        typeTextIntoView(dialogsR.id.etColorSelectionGreen, "0")
        typeTextIntoView(dialogsR.id.etColorSelectionBlue, "255")
        checkColorState(
            finalColorInt = 0xff0000ff.toInt(),
            colorBlue = 255,
            colorHue = 240,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionRed, "41")
        typeTextIntoView(dialogsR.id.etColorSelectionGreen, "166")
        typeTextIntoView(dialogsR.id.etColorSelectionBlue, "116")
        checkColorState(
            finalColorInt = 0xff29a674.toInt(),
            colorRed = 41,
            colorGreen = 166,
            colorBlue = 116,
            colorHue = 156,
            colorSaturation = 75,
            colorValue = 65,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionRed, "999")
        typeTextIntoView(dialogsR.id.etColorSelectionGreen, "999")
        typeTextIntoView(dialogsR.id.etColorSelectionBlue, "999")
        checkColorState(
            finalColorInt = 0xffffffff.toInt(),
            colorRed = 255,
            colorGreen = 255,
            colorBlue = 255,
            colorHue = 0,
            colorSaturation = 0,
            colorValue = 100,
        )

        // Change HSV
        typeTextIntoView(dialogsR.id.etColorSelectionHue, "0")
        typeTextIntoView(dialogsR.id.etColorSelectionSaturation, "100")
        typeTextIntoView(dialogsR.id.etColorSelectionValue, "100")
        checkColorState(
            finalColorInt = 0xffff0000.toInt(),
            colorRed = 255,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionHue, "120")
        checkColorState(
            finalColorInt = 0xff00ff00.toInt(),
            colorGreen = 255,
            colorHue = 120,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionHue, "240")
        checkColorState(
            finalColorInt = 0xff0000ff.toInt(),
            colorBlue = 255,
            colorHue = 240,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionHue, "156")
        typeTextIntoView(dialogsR.id.etColorSelectionSaturation, "75")
        typeTextIntoView(dialogsR.id.etColorSelectionValue, "65")
        checkColorState(
            finalColorInt = 0xff29a674.toInt(),
            colorRed = 41,
            colorGreen = 166,
            colorBlue = 116,
            colorHue = 156,
            colorSaturation = 75,
            colorValue = 65,
        )

        typeTextIntoView(dialogsR.id.etColorSelectionHue, "999")
        typeTextIntoView(dialogsR.id.etColorSelectionSaturation, "999")
        typeTextIntoView(dialogsR.id.etColorSelectionValue, "999")
        checkColorState(
            finalColorInt = 0xffff0000.toInt(),
            colorRed = 255,
            colorGreen = 0,
            colorBlue = 0,
            colorHue = 360,
            colorSaturation = 100,
            colorValue = 100,
        )

        // Check random
        clickOnViewWithId(dialogsR.id.btnColorSelectionRandom)
        clickOnViewWithId(dialogsR.id.btnColorSelectionRandom)
        clickOnViewWithId(dialogsR.id.btnColorSelectionRandom)
    }

    private fun checkColorState(
        @ColorInt finalColorInt: Int,
        colorRed: Int = 0,
        colorGreen: Int = 0,
        colorBlue: Int = 0,
        colorHue: Int = 0,
        colorSaturation: Int = 100,
        colorValue: Int = 100,
    ) {
        checkSliderValue(dialogsR.id.sliderColorSelectionHue, colorHue)
        checkViewIsDisplayed(
            allOf(withId(dialogsR.id.cardColorSelectionSelectedColor), withCardColorInt(finalColorInt)),
        )
        checkViewIsDisplayed(
            allOf(withId(dialogsR.id.etColorSelectionRed), withText(colorRed.toString())),
        )
        checkViewIsDisplayed(
            allOf(withId(dialogsR.id.etColorSelectionGreen), withText(colorGreen.toString())),
        )
        checkViewIsDisplayed(
            allOf(withId(dialogsR.id.etColorSelectionBlue), withText(colorBlue.toString())),
        )
        checkViewIsDisplayed(
            allOf(withId(dialogsR.id.etColorSelectionHue), withText(colorHue.toString())),
        )
        checkViewIsDisplayed(
            allOf(withId(dialogsR.id.etColorSelectionSaturation), withText(colorSaturation.toString())),
        )
        checkViewIsDisplayed(
            allOf(withId(dialogsR.id.etColorSelectionValue), withText(colorValue.toString())),
        )
    }
}
