package com.example.util.simpletimetracker.ui

import android.os.SystemClock
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.viewModelScope
import com.example.util.simpletimetracker.core.base.BaseViewModel
import com.example.util.simpletimetracker.core.base.SingleLiveEvent
import com.example.util.simpletimetracker.core.extension.set
import com.example.util.simpletimetracker.core.repo.AutomaticBackupRepo
import com.example.util.simpletimetracker.core.repo.AutomaticExportRepo
import com.example.util.simpletimetracker.core.repo.DataEditRepo
import com.example.util.simpletimetracker.core.repo.FileWorkRepo
import com.example.util.simpletimetracker.domain.deskMode.interactor.DeskModeInteractor
import com.example.util.simpletimetracker.domain.extension.orFalse
import com.example.util.simpletimetracker.feature_settings.viewModel.delegate.SettingsFileWorkDelegate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    private val dataEditRepo: DataEditRepo,
    private val automaticBackupRepo: AutomaticBackupRepo,
    private val automaticExportRepo: AutomaticExportRepo,
    private val fileWorkRepo: FileWorkRepo,
    private val settingsFileWorkDelegate: SettingsFileWorkDelegate,
    private val deskModeInteractor: DeskModeInteractor,
) : BaseViewModel() {

    val progressVisibility: MediatorLiveData<Boolean> = MediatorLiveData<Boolean>().apply {
        addSource(automaticBackupRepo.inProgress) { updateProgress() }
        addSource(automaticExportRepo.inProgress) { updateProgress() }
        addSource(dataEditRepo.inProgress) { updateProgress() }
        addSource(fileWorkRepo.inProgress) { updateProgress() }
    }

    val openPomodoro: SingleLiveEvent<Unit> = SingleLiveEvent()

    private var isOpened: Boolean = false
    private var hiddenTimestamp: Long? = null

    // In desk mode pomodoro is the default screen: on start and after coming back to the app.
    // View model survives configuration changes, so rotation does not count as a start.
    fun onStarted(isShortcutNavigation: Boolean) {
        val timeHidden = hiddenTimestamp?.let { SystemClock.elapsedRealtime() - it }
        val needToOpen = if (isOpened) {
            // Do not interrupt short visits to other apps, for example to choose a file.
            timeHidden != null && timeHidden >= DESK_MODE_REOPEN_MS
        } else {
            !isShortcutNavigation
        }
        isOpened = true
        hiddenTimestamp = null
        if (!needToOpen) return
        viewModelScope.launch {
            if (deskModeInteractor.isEnabled()) openPomodoro.set(Unit)
        }
    }

    fun onStopped(isChangingConfigurations: Boolean) {
        if (!isChangingConfigurations) hiddenTimestamp = SystemClock.elapsedRealtime()
    }

    fun onVisible() {
        settingsFileWorkDelegate.onAppVisible()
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

    companion object {
        private const val DESK_MODE_REOPEN_MS = 30_000L
    }
}
