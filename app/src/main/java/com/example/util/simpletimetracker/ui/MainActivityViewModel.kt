package com.example.util.simpletimetracker.ui

import androidx.lifecycle.MediatorLiveData
import com.example.util.simpletimetracker.core.base.BaseViewModel
import com.example.util.simpletimetracker.core.extension.set
import com.example.util.simpletimetracker.core.repo.AutomaticBackupRepo
import com.example.util.simpletimetracker.core.repo.AutomaticExportRepo
import com.example.util.simpletimetracker.core.repo.DataEditRepo
import com.example.util.simpletimetracker.core.repo.FileWorkRepo
import com.example.util.simpletimetracker.domain.extension.orFalse
import com.example.util.simpletimetracker.feature_settings.viewModel.delegate.SettingsFileWorkDelegate
import com.example.util.simpletimetracker.sutra.SutraStarter
import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    private val dataEditRepo: DataEditRepo,
    private val automaticBackupRepo: AutomaticBackupRepo,
    private val automaticExportRepo: AutomaticExportRepo,
    private val fileWorkRepo: FileWorkRepo,
    private val settingsFileWorkDelegate: SettingsFileWorkDelegate,
    private val sutraStarter: SutraStarter,
) : BaseViewModel() {

    val progressVisibility: MediatorLiveData<Boolean> = MediatorLiveData<Boolean>().apply {
        addSource(automaticBackupRepo.inProgress) { updateProgress() }
        addSource(automaticExportRepo.inProgress) { updateProgress() }
        addSource(dataEditRepo.inProgress) { updateProgress() }
        addSource(fileWorkRepo.inProgress) { updateProgress() }
    }

    fun onVisible() {
        settingsFileWorkDelegate.onAppVisible()
        seedStarterActivities()
    }

    /** First run only. A failure here must never stop the app, so it is contained. */
    private fun seedStarterActivities() = viewModelScope.launch {
        try {
            sutraStarter.seedIfFirstRun()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Presets are a convenience; the user can still add activities by hand.
        }
    }

    private fun updateProgress() {
        val visible = dataEditRepo.inProgress.value.orFalse() ||
            automaticBackupRepo.inProgress.value.orFalse() ||
            automaticExportRepo.inProgress.value.orFalse() ||
            fileWorkRepo.inProgress.value.orFalse()

        progressVisibility.set(visible)
        // Here to check that if automatic update finishes with error while app is opened.
        settingsFileWorkDelegate.onFileWork()
    }
}
