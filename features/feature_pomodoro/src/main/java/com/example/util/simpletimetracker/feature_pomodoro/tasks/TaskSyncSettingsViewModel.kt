package com.example.util.simpletimetracker.feature_pomodoro.tasks

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.util.simpletimetracker.core.base.BaseViewModel
import com.example.util.simpletimetracker.core.extension.set
import com.example.util.simpletimetracker.core.mapper.TimeMapper
import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import com.example.util.simpletimetracker.feature_pomodoro.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TaskSyncSettingsViewModel @Inject constructor(
    private val taskSyncInteractor: TaskSyncInteractor,
    private val prefsInteractor: PrefsInteractor,
    private val resourceRepo: ResourceRepo,
    private val timeMapper: TimeMapper,
) : BaseViewModel() {

    val state: LiveData<TaskSyncSettingsState> = MutableLiveData()

    init {
        viewModelScope.launch { update(error = null) }
    }

    fun onConnectClicked(token: String, address: String) = execute {
        // First sync is done right away to see that everything works.
        taskSyncInteractor.connect(token, address) ?: taskSyncInteractor.sync()
    }

    fun onSyncClicked() = execute { taskSyncInteractor.sync() }

    fun onDisconnectClicked() = execute {
        taskSyncInteractor.disconnect()
        null
    }

    private fun execute(action: suspend () -> String?) {
        val current = state.value ?: return
        if (current.isInProgress) return
        state.set(
            current.copy(
                isInProgress = true,
                status = resourceRepo.getString(R.string.task_settings_in_progress),
                error = "",
            ),
        )
        viewModelScope.launch { update(error = action()) }
    }

    private suspend fun update(error: String?) {
        val data = taskSyncInteractor.getState()
        val lastSync = if (data.lastSyncMs == 0L) {
            resourceRepo.getString(R.string.task_settings_never)
        } else {
            timeMapper.formatDateTime(
                time = data.lastSyncMs,
                useMilitaryTime = prefsInteractor.getUseMilitaryTimeFormat(),
                showSeconds = false,
            )
        }
        TaskSyncSettingsState(
            isConnected = data.isConnected,
            isInProgress = false,
            status = if (data.isConnected) {
                resourceRepo.getString(R.string.task_settings_status, data.serverName, lastSync)
            } else {
                resourceRepo.getString(R.string.task_settings_not_connected)
            },
            error = error ?: data.lastError.takeIf { data.isConnected }.orEmpty(),
            address = data.address,
        ).let(state::set)
    }
}
