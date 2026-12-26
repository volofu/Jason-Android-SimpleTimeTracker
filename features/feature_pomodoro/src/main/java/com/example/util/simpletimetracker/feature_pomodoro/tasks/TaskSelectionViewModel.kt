package com.example.util.simpletimetracker.feature_pomodoro.tasks

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.util.simpletimetracker.core.base.BaseViewModel
import com.example.util.simpletimetracker.core.base.SingleLiveEvent
import com.example.util.simpletimetracker.core.extension.set
import com.example.util.simpletimetracker.core.mapper.TimeMapper
import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTypeInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_pomodoro.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class TaskSelectionViewModel @Inject constructor(
    private val taskRepo: TaskRepo,
    private val taskTimerInteractor: TaskTimerInteractor,
    private val taskTypeInteractor: TaskTypeInteractor,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val resourceRepo: ResourceRepo,
    private val timeMapper: TimeMapper,
) : BaseViewModel() {

    val state: LiveData<TaskSelectionState> = MutableLiveData()
    val close: SingleLiveEvent<Unit> = SingleLiveEvent()

    private var search: String = ""
    private var updateJob: Job? = null
    private var isCreating: Boolean = false

    init {
        update()
    }

    fun onSearchChanged(text: String) {
        if (text.trim() == search) return
        search = text.trim()
        update()
    }

    fun onCreateClicked() {
        if (search.isEmpty() || isCreating) return
        isCreating = true
        viewModelScope.launch {
            taskTimerInteractor.createFromRunning(search)
            close.set(Unit)
        }
    }

    private fun update() {
        updateJob?.cancel()
        updateJob = viewModelScope.launch { state.set(loadState()) }
    }

    private suspend fun loadState(): TaskSelectionState {
        val types = recordTypeInteractor.getAll()
        val current = taskTimerInteractor.getCurrent()
        val items = taskRepo.getAll()
            .filter { !it.isDone && it.id != current?.id && it.title.contains(search, ignoreCase = true) }
            .sortedByDescending { it.lastEditedMs }
            .map { TaskSelectionState.Item(taskId = it.id, title = it.title, details = getDetails(it, types)) }

        // Only for the activity that is not a part of some task already.
        val runningTypeId = runningRecordInteractor.getAll().maxByOrNull { it.timeStarted }?.id
        val runningType = types.firstOrNull { it.id == runningTypeId }
        val createButton = if (runningType != null && current == null && search.isNotEmpty()) {
            resourceRepo.getString(R.string.notion_task_create, search, runningType.name)
        } else {
            ""
        }
        return TaskSelectionState(items = items, createButton = createButton)
    }

    private suspend fun getDetails(task: Task, types: List<RecordType>): String {
        val estimate = task.estimateMinutes
            ?.let { timeMapper.formatDuration((it * TimeUnit.MINUTES.toSeconds(1)).toLong()) }
        val type = taskTypeInteractor.getType(task, types)?.name
            ?: resourceRepo.getString(R.string.notion_task_no_activity).takeIf { estimate == null }
        return listOfNotNull(estimate, type).joinToString(separator = "  \u00B7  ")
    }
}
