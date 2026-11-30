package com.example.util.simpletimetracker.feature_settings.interactor

import com.example.util.simpletimetracker.feature_base_adapter.ViewHolderType
import javax.inject.Inject

/** Contributor credits are kept in the source repository only, so nothing is shown in the app. */
class SettingsContributorsViewDataInteractor @Inject constructor() {

    fun execute(): List<ViewHolderType> = emptyList()
}
