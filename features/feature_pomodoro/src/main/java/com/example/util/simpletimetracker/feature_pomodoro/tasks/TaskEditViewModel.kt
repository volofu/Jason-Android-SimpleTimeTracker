package com.example.util.simpletimetracker.feature_pomodoro.tasks

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.util.simpletimetracker.core.base.BaseViewModel
import com.example.util.simpletimetracker.core.base.SingleLiveEvent
import com.example.util.simpletimetracker.core.extension.set
import com.example.util.simpletimetracker.core.mapper.TimeMapper
import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskEditInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskSessionInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTypeInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.navigation.Router
import com.example.util.simpletimetracker.navigation.params.screen.TypesSelectionDialogParams
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class TaskEditViewModel @Inject constructor(
    private val router: Router,
    private val savedState: SavedStateHandle,
    private val taskRepo: TaskRepo,
    private val taskEditInteractor: TaskEditInteractor,
    private val taskSessionInteractor: TaskSessionInteractor,
    private val taskTypeInteractor: TaskTypeInteractor,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val prefsInteractor: PrefsInteractor,
    private val resourceRepo: ResourceRepo,
    private val timeMapper: TimeMapper,
) : BaseViewModel() {

    val state: LiveData<TaskEditState> = MutableLiveData()
    val close: SingleLiveEvent<Unit> = SingleLiveEvent()

    private val taskId: String? = savedState[TaskEditDialogFragment.ARG_TASK_ID]
    private var task: Task? = null

    // Should survive if the app is closed while the activity is chosen.
    private var typeId: Long
        get() = savedState[KEY_TYPE_ID] ?: task?.typeId ?: 0L
        set(value) {
            savedState[KEY_TYPE_ID] = value
        }
    private var estimate: Double? = null
    private var isSaving: Boolean = false

    init {
        viewModelScope.launch {
            task = taskId?.let { taskRepo.get(it) }
            if (taskId != null && task == null) {
                close.set(Unit)
                return@launch
            }
            estimate = task?.estimateMinutes
            update()
        }
    }

    fun onEstimateChanged(text: String) {
        val value = parseEstimate(text)
        if (value == estimate) return
        estimate = value
        viewModelScope.launch { update() }
    }

    fun onActivityClicked() {
        TypesSelectionDialogParams(
            tag = TYPE_SELECTION_TAG,
            title = resourceRepo.getString(R.string.task_edit_activity),
            subtitle = "",
            type = TypesSelectionDialogParams.Type.Activity,
            selectedTypeIds = listOfNotNull(typeId.takeIf { it != 0L }),
            selectedTagValues = emptyList(),
            selectedTagValueOnStart = emptyList(),
            isMultiSelectAvailable = false,
            idsShouldBeVisible = emptyList(),
            excludedTypeIds = emptyList(),
            showHints = false,
            allowTagValueSelection = false,
        ).let(router::navigate)
    }

    fun onActivitySelected(tag: String, dataIds: List<Long>) {
        if (tag != TYPE_SELECTION_TAG) return
        setType(dataIds.firstOrNull() ?: 0L)
    }

    fun onActivityResetClicked() {
        setType(0L)
    }

    fun onSaveClicked(title: String, estimate: String, isDone: Boolean) = finish {
        if (title.isBlank()) return@finish false
        taskEditInteractor.save(
            id = taskId,
            title = title,
            estimateMinutes = parseEstimate(estimate),
            typeId = typeId,
            isDone = isDone,
        )
        true
    }

    fun onDeleteConfirmed() = finish {
        taskId?.let { taskEditInteractor.delete(it) }
        true
    }

    private fun finish(action: suspend () -> Boolean) {
        if (isSaving) return
        isSaving = true
        viewModelScope.launch {
            if (action()) close.set(Unit)
            isSaving = false
        }
    }

    private fun setType(value: Long) {
        typeId = value
        viewModelScope.launch { update() }
    }

    // Estimate from the task app can have a fraction, it stays if it was not edited.
    private fun parseEstimate(text: String): Double? {
        val saved = task?.estimateMinutes
        if (text.trim() == formatEstimate(saved)) return saved
        return text.trim().toLongOrNull()?.takeIf { it > 0 }?.toDouble()
    }

    private fun formatEstimate(value: Double?): String = value?.toLong()?.toString().orEmpty()

    private suspend fun update() {
        val types = recordTypeInteractor.getAll()
        val chosen = types.firstOrNull { it.id == typeId }
        val sessions = taskId?.let { taskSessionInteractor.getSessions(it) }.orEmpty()
        val total = taskId?.let { taskSessionInteractor.getDurations()[it] } ?: 0L
        val useMilitaryTime = prefsInteractor.getUseMilitaryTimeFormat()

        TaskEditState(
            initial = TaskEditState.Initial(
                title = task?.title.orEmpty(),
                estimate = formatEstimate(task?.estimateMinutes),
                isDone = task?.isDone ?: false,
            ),
            header = resourceRepo.getString(if (taskId == null) R.string.task_new else R.string.task_edit_title),
            activity = chosen?.name ?: listOfNotNull(
                resourceRepo.getString(R.string.task_edit_activity_auto),
                getEstimatedTypeName(),
            ).joinToString(separator = ": "),
            isActivityResetVisible = chosen != null,
            sessionsTitle = if (total == 0L) {
                ""
            } else {
                resourceRepo.getString(R.string.task_edit_sessions, formatDuration(total))
            },
            sessions = sessions.take(MAX_SESSIONS).joinToString(separator = "\n") { session ->
                listOfNotNull(
                    timeMapper.formatDateTime(
                        time = session.timeStarted,
                        useMilitaryTime = useMilitaryTime,
                        showSeconds = false,
                    ),
                    formatDuration(session.timeEnded - session.timeStarted),
                    types.firstOrNull { it.id == session.typeId }?.name,
                ).joinToString(separator = "  \u00B7  ")
            },
            isDeleteVisible = taskId != null,
        ).let(state::set)
    }

    private suspend fun getEstimatedTypeName(): String? {
        val data = Task(
            id = "",
            title = "",
            estimateMinutes = estimate,
            typeId = 0L,
            isDone = false,
            lastEditedMs = 0L,
            isDirty = false,
        )
        return taskTypeInteractor.getType(data)?.name
    }

    private fun formatDuration(durationMs: Long): String {
        return timeMapper.formatDuration(TimeUnit.MILLISECONDS.toSeconds(durationMs))
    }

    companion object {
        private const val TYPE_SELECTION_TAG = "TASK_EDIT_TYPE_SELECTION_TAG"
        private const val KEY_TYPE_ID = "TASK_EDIT_TYPE_ID"
        private const val MAX_SESSIONS = 50
    }
}
