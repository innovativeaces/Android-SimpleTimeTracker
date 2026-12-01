package com.example.util.simpletimetracker.feature_settings.interactor

import com.example.util.simpletimetracker.core.mapper.DayOfWeekViewDataMapper
import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.widget.model.WidgetTransparencyPercent
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.feature_base_adapter.ViewHolderType
import com.example.util.simpletimetracker.feature_base_adapter.dayOfWeek.DayOfWeekViewData
import com.example.util.simpletimetracker.feature_settings.R
import com.example.util.simpletimetracker.feature_settings.api.SettingsBlock
import com.example.util.simpletimetracker.feature_settings.views.SettingsCheckboxWithRangeViewData.RangeViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsSpinnerEvenViewData
import com.example.util.simpletimetracker.feature_settings.mapper.SettingsMapper
import com.example.util.simpletimetracker.feature_settings.viewData.CalendarTypeViewData
import com.example.util.simpletimetracker.feature_settings.viewData.DaysInCalendarViewData
import com.example.util.simpletimetracker.feature_settings.viewData.DurationFormatViewData
import com.example.util.simpletimetracker.feature_settings.viewData.RepeatButtonViewData
import com.example.util.simpletimetracker.feature_settings.viewData.WidgetTransparencyViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsBottomViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsCheckboxViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsCheckboxWithButtonViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsCheckboxWithRangeViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsCollapseViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsHintViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsSelectorViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsSpinnerViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsSpinnerWithButtonViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsTextViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsTopViewData
import com.example.util.simpletimetracker.feature_settings.views.SettingsWeekdaysViewData
import com.example.util.simpletimetracker.navigation.params.screen.CardOrderDialogParams
import javax.inject.Inject

class SettingsDisplayViewDataInteractor @Inject constructor(
    private val resourceRepo: ResourceRepo,
    private val settingsMapper: SettingsMapper,
    private val prefsInteractor: PrefsInteractor,
    private val dayOfWeekViewDataMapper: DayOfWeekViewDataMapper,
) {

    suspend fun execute(
        isCollapsed: Boolean,
    ): List<ViewHolderType> {
        val isDarkTheme = prefsInteractor.getDarkMode()
        val result = mutableListOf<ViewHolderType>()

        result += SettingsTopViewData(
            block = SettingsBlock.DisplayTop,
        )

        result += SettingsCollapseViewData(
            block = SettingsBlock.DisplayCollapse,
            title = resourceRepo.getString(R.string.settings_display_title),
            opened = !isCollapsed,
            iconResId = R.drawable.display,
            iconColor = (if (isDarkTheme) R.color.blue_300 else R.color.blue_200)
                .let(resourceRepo::getColor),
            dividerIsVisible = !isCollapsed,
        )

        if (!isCollapsed) {
            // Sutra cut-down: only "show seconds" is left; the other display options are hidden (code kept).
            result += SettingsCheckboxViewData(
                block = SettingsBlock.DisplayShowSeconds,
                title = resourceRepo.getString(R.string.settings_show_seconds),
                subtitle = "",
                isChecked = prefsInteractor.getShowSeconds(),
            )
        }

        result += SettingsBottomViewData(
            block = SettingsBlock.DisplayBottom,
        )

        return result
    }

    suspend fun executeUntrackedOptions(): List<ViewHolderType> {
        val result = mutableListOf<ViewHolderType>()

        result += SettingsCheckboxViewData(
            block = SettingsBlock.DisplayUntrackedInRecords,
            title = resourceRepo.getString(R.string.settings_show_untracked_time),
            subtitle = "",
            isChecked = prefsInteractor.getShowUntrackedInRecords(),
        )
        result += SettingsCheckboxViewData(
            block = SettingsBlock.DisplayUntrackedInStatistics,
            title = resourceRepo.getString(R.string.settings_show_untracked_time_statistics),
            subtitle = "",
            isChecked = prefsInteractor.getShowUntrackedInStatistics(),
        )
        result += SettingsSelectorViewData(
            block = SettingsBlock.DisplayUntrackedIgnoreShort,
            title = resourceRepo.getString(R.string.settings_ignore_short_untracked),
            subtitle = resourceRepo.getString(R.string.settings_ignore_short_untracked_hint),
            selectedValue = loadIgnoreShortUntrackedViewData(),
        )
        val untrackedRangeViewData = loadUntrackedRangeViewData()
        result += SettingsCheckboxWithRangeViewData(
            blockCheckbox = SettingsBlock.DisplayUntrackedRangeCheckbox,
            blockStart = SettingsBlock.DisplayUntrackedRangeStart,
            blockEnd = SettingsBlock.DisplayUntrackedRangeEnd,
            title = resourceRepo.getString(R.string.settings_untracked_range),
            subtitle = resourceRepo.getString(R.string.settings_untracked_range_hint),
            isChecked = untrackedRangeViewData is RangeViewData.Enabled,
            range = untrackedRangeViewData,
        )
        result += SettingsWeekdaysViewData(
            block = SettingsBlock.DisplayUntrackedDaysOfWeek,
            title = resourceRepo.getString(R.string.settings_reminder_active_days),
            subtitle = resourceRepo.getString(R.string.settings_untracked_days_hint),
            items = dayOfWeekViewDataMapper.mapViewData(
                selectedDaysOfWeek = prefsInteractor.getUntrackedDaysOfWeek(),
                isDarkTheme = prefsInteractor.getDarkMode(),
                firstDayOfWeek = prefsInteractor.getFirstDayOfWeek(),
                width = DayOfWeekViewData.Width.MatchParent,
                paddingHorizontalDp = 4,
            ),
        )

        return result
    }

    private fun mapOrderData(
        type: CardOrderDialogParams.Type,
    ): SettingsSpinnerWithButtonViewData {
        val cardOrderViewData = when (type) {
            is CardOrderDialogParams.Type.RecordType -> {
                type.order.let(settingsMapper::toCardOrderViewData)
            }
            is CardOrderDialogParams.Type.Category -> {
                type.order.let(settingsMapper::toCardOrderViewData)
            }
            is CardOrderDialogParams.Type.Tag -> {
                type.order.let(settingsMapper::toCardTagOrderViewData)
            }
        }

        val block = when (type) {
            is CardOrderDialogParams.Type.RecordType -> SettingsBlock.DisplaySortActivities
            is CardOrderDialogParams.Type.Category -> SettingsBlock.DisplaySortCategories
            is CardOrderDialogParams.Type.Tag -> SettingsBlock.DisplaySortTags
        }

        val title = when (type) {
            is CardOrderDialogParams.Type.RecordType -> R.string.settings_sort_order
            is CardOrderDialogParams.Type.Category -> R.string.settings_sort_order_category
            is CardOrderDialogParams.Type.Tag -> R.string.settings_sort_order_tag
        }.let(resourceRepo::getString)

        return SettingsSpinnerWithButtonViewData(
            data = SettingsSpinnerViewData(
                block = block,
                title = title,
                value = cardOrderViewData.items
                    .getOrNull(cardOrderViewData.selectedPosition)?.text.orEmpty(),
                items = cardOrderViewData.items,
                selectedPosition = cardOrderViewData.selectedPosition,
                processSameItemSelected = false,
            ),
            isButtonVisible = cardOrderViewData.isManualConfigButtonVisible,
        )
    }

    private suspend fun loadIgnoreShortUntrackedViewData(): String {
        return prefsInteractor.getIgnoreShortUntrackedDuration()
            .let(settingsMapper::toDurationViewData)
            .text
    }

    private suspend fun loadUntrackedRangeViewData(): RangeViewData {
        val enabled = prefsInteractor.getUntrackedRangeEnabled()

        return if (enabled) {
            val start = prefsInteractor.getUntrackedRangeStart()
            val end = prefsInteractor.getUntrackedRangeEnd()
            val useMilitaryTime = prefsInteractor.getUseMilitaryTimeFormat()
            RangeViewData.Enabled(
                settingsMapper.toStartOfDayText(start, useMilitaryTime),
                settingsMapper.toStartOfDayText(end, useMilitaryTime),
            )
        } else {
            RangeViewData.Disabled
        }
    }

    private suspend fun loadDaysInCalendarViewData(): DaysInCalendarViewData {
        return prefsInteractor.getDaysInCalendar()
            .let(settingsMapper::toDaysInCalendarViewData)
    }

    private suspend fun loadCalendarTypeViewData(): CalendarTypeViewData {
        return prefsInteractor.getCalendarType()
            .let(settingsMapper::toCalendarTypeViewData)
    }

    private suspend fun loadWidgetTransparencyViewData(): WidgetTransparencyViewData {
        return prefsInteractor.getWidgetBackgroundTransparencyPercent()
            .let(::WidgetTransparencyPercent)
            .let(settingsMapper::toWidgetTransparencyViewData)
    }

    private suspend fun loadUseMilitaryTimeViewData(): String {
        return prefsInteractor.getUseMilitaryTimeFormat()
            .let(settingsMapper::toUseMilitaryTimeHint)
    }

    private suspend fun loadUseMonthDayTimeViewData(): String {
        return prefsInteractor.getUseMonthDayTimeFormat()
            .let(settingsMapper::toUseMonthDayTimeHint)
    }

    private suspend fun loadDurationFormatViewData(): DurationFormatViewData {
        return prefsInteractor.getDurationFormat()
            .let(settingsMapper::toDurationFormatViewData)
    }

    private suspend fun loadDurationFormatHintViewData(): String {
        return prefsInteractor.getDurationFormat()
            .let(settingsMapper::toDurationFormatHint)
    }

    private suspend fun loadRepeatButtonViewData(): RepeatButtonViewData {
        return prefsInteractor.getRepeatButtonType()
            .let(settingsMapper::toRepeatButtonViewData)
    }
}