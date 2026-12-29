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
import com.example.util.simpletimetracker.domain.task.interactor.TaskSessionInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTypeInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskTimer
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
    private val taskSessionInteractor: TaskSessionInteractor,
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
    private var isDoneVisible: Boolean = false

    init {
        update()
    }

    fun onSearchChanged(text: String) {
        if (text.trim() == search) return
        search = text.trim()
        update()
    }

    fun onDoneClicked() {
        isDoneVisible = !isDoneVisible
        update()
    }

    fun onChanged() {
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
        val timer = taskTimerInteractor.getTimer()
        taskSessionInteractor.checkRecords()
        val durations = taskSessionInteractor.getDurations()
        val items = taskRepo.getAll()
            .filter { (isDoneVisible || !it.isDone) && it.title.contains(search, ignoreCase = true) }
            .sortedWith(
                compareByDescending<Task> { it.id == timer.taskId }
                    .thenBy { it.isDone }
                    .thenByDescending { it.lastEditedMs },
            )
            .map {
                TaskSelectionState.Item(
                    taskId = it.id,
                    title = it.title,
                    details = getDetails(it, types, timer, durations[it.id] ?: 0L),
                    isDone = it.isDone,
                )
            }

        // Only for the activity that is not a part of some task already.
        val runningTypeId = runningRecordInteractor.getAll().maxByOrNull { it.timeStarted }?.id
        val runningType = types.firstOrNull { it.id == runningTypeId }
        val createButton = if (runningType != null && timer.taskId == null && search.isNotEmpty()) {
            resourceRepo.getString(R.string.task_create, search, runningType.name)
        } else {
            ""
        }
        return TaskSelectionState(
            items = items,
            createButton = createButton,
            doneButton = resourceRepo.getString(if (isDoneVisible) R.string.task_hide_done else R.string.task_show_done),
        )
    }

    private suspend fun getDetails(
        task: Task,
        types: List<RecordType>,
        timer: TaskTimer,
        durationMs: Long,
    ): String {
        val state = when {
            task.isDone -> R.string.task_state_done
            task.id != timer.taskId -> null
            timer.state == TaskTimer.State.PAUSED -> R.string.task_state_paused
            else -> R.string.task_state_running
        }?.let(resourceRepo::getString)
        val estimate = task.estimateMinutes
            ?.let { timeMapper.formatDuration((it * TimeUnit.MINUTES.toSeconds(1)).toLong()) }
        val type = taskTypeInteractor.getType(task, types)?.name
            ?: resourceRepo.getString(R.string.task_no_activity).takeIf { estimate == null }
        val spent = durationMs.takeIf { it >= TimeUnit.MINUTES.toMillis(1) }?.let {
            val minutes = TimeUnit.MILLISECONDS.toMinutes(it)
            val duration = timeMapper.formatDuration(TimeUnit.MINUTES.toSeconds(minutes))
            resourceRepo.getString(R.string.task_time_spent, duration)
        }
        return listOfNotNull(state, estimate, type, spent).joinToString(separator = "  \u00B7  ")
    }
}
