package com.example.util.simpletimetracker.domain.task.interactor

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.deskMode.interactor.DeskModeInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroStateInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroBreakCategoryInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroPauseInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroResumeTargetInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroStartInteractor
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskStatus
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Starts and stops pomodoro on a task, from the app or from the external database.
 */
class TaskTimerInteractor @Inject constructor(
    private val taskRepo: TaskRepo,
    private val taskTypeInteractor: TaskTypeInteractor,
    private val taskSyncInteractor: TaskSyncInteractor,
    private val prefsInteractor: PrefsInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val pomodoroBreakCategoryInteractor: PomodoroBreakCategoryInteractor,
    private val deskModeInteractor: DeskModeInteractor,
    private val getPomodoroStateInteractor: GetPomodoroStateInteractor,
    private val pomodoroStartInteractor: PomodoroStartInteractor,
    private val pomodoroPauseInteractor: PomodoroPauseInteractor,
    private val pomodoroResumeTargetInteractor: PomodoroResumeTargetInteractor,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    /**
     * Task of the running activity.
     */
    suspend fun getCurrent(): Task? {
        val links = taskRepo.getLinks()
        if (links.isEmpty()) return null
        val taskId = runningRecordInteractor.getAll()
            .sortedByDescending { it.timeStarted }
            .firstNotNullOfOrNull { links[it.id] }
        return taskId?.let { taskRepo.get(it) }
    }

    /**
     * Status is null if the task was never started.
     */
    suspend fun getStatuses(tasks: List<Task>): Map<Task, TaskStatus?> {
        val currentId = getCurrent()?.id
        val waitingId = getWaitingId()
        val types = recordTypeInteractor.getAll()
        return tasks.associateWith { task ->
            val pushed = task.pushedStatus
            when {
                task.id == currentId -> TaskStatus.RUNNING
                task.id == waitingId -> TaskStatus.PAUSED
                pushed == TaskStatus.RUNNING || pushed == TaskStatus.PAUSED -> TaskStatus.STOPPED
                pushed == TaskStatus.NEEDS_ESTIMATE && taskTypeInteractor.getType(task, types) != null -> null
                else -> pushed
            }
        }
    }

    // Task that will be continued after a pause or a break.
    private suspend fun getWaitingId(): String? {
        val taskId = pomodoroResumeTargetInteractor.get()?.taskId ?: return null
        val isWaiting = when (getPomodoroStateInteractor.execute()) {
            is GetPomodoroStateInteractor.State.Stopped -> false
            is GetPomodoroStateInteractor.State.Paused -> true
            is GetPomodoroStateInteractor.State.Running -> {
                val runningTypeId = runningRecordInteractor.getAll().maxByOrNull { it.timeStarted }?.id
                runningTypeId in pomodoroBreakCategoryInteractor.getBreakTypeIds()
            }
        }
        return taskId.takeIf { isWaiting }
    }

    suspend fun start(taskId: String): StartResult {
        val task = taskRepo.get(taskId) ?: return StartResult.NotFound
        val typeId = taskTypeInteractor.getType(task)?.id ?: return StartResult.NeedsActivity
        val state = getPomodoroStateInteractor.execute()

        when (state) {
            is GetPomodoroStateInteractor.State.Stopped -> {
                if (deskModeInteractor.isEnabled()) {
                    val isStarted = deskModeInteractor.startFocus(typeId = typeId, taskId = taskId)
                    if (!isStarted) return StartResult.NeedsDelayReason
                } else {
                    deskModeInteractor.switchActivity(typeId = typeId, taskId = taskId)
                    // Could be started already by the activity.
                    if (prefsInteractor.getEnablePomodoroMode() &&
                        getPomodoroStateInteractor.execute() is GetPomodoroStateInteractor.State.Stopped
                    ) {
                        pomodoroStartInteractor.start()
                    }
                }
            }
            is GetPomodoroStateInteractor.State.Paused -> {
                deskModeInteractor.switchActivity(typeId = typeId, taskId = taskId)
                pomodoroResumeTargetInteractor.clear()
                pomodoroPauseInteractor.startAfterPause()
            }
            is GetPomodoroStateInteractor.State.Running -> {
                deskModeInteractor.switchActivity(typeId = typeId, taskId = taskId)
                pomodoroResumeTargetInteractor.clear()
            }
        }
        clearPending()
        return StartResult.Started
    }

    /**
     * Does nothing if some other task is running.
     */
    suspend fun stop(taskId: String) {
        val task = taskRepo.get(taskId) ?: return
        val status = getStatuses(listOf(task))[task]
        if (status != TaskStatus.RUNNING && status != TaskStatus.PAUSED) return
        // In desk mode it is a delay from now on.
        deskModeInteractor.restart()
    }

    /**
     * Activity that is chosen for the task from now on.
     */
    suspend fun setType(taskId: String, typeId: Long) {
        val task = taskRepo.get(taskId) ?: return
        taskRepo.save(task.copy(typeId = typeId, isDirty = true))
        taskSyncInteractor.requestSync()
    }

    /**
     * New task gets the activity that is running, with all of its time.
     */
    suspend fun createFromRunning(title: String) {
        val typeId = runningRecordInteractor.getAll().maxByOrNull { it.timeStarted }?.id ?: return
        val task = Task(
            id = UUID.randomUUID().toString(),
            pageId = null,
            title = title,
            estimateMinutes = null,
            typeId = typeId,
            isDone = false,
            lastEditedMs = currentTimestampProvider.get(),
            pushedStatus = null,
            isDirty = true,
        )
        taskRepo.save(task)
        taskRepo.saveLink(typeId, task.id)
        taskSyncInteractor.requestSync()
    }

    /**
     * Task that will be started after it is known what the delay was spent on.
     */
    suspend fun savePending(taskId: String) {
        prefsInteractor.setTaskPendingId(taskId)
        prefsInteractor.setTaskPendingTimestampMs(currentTimestampProvider.get())
    }

    suspend fun takePending(): String? {
        val taskId = prefsInteractor.getTaskPendingId().takeIf { it.isNotEmpty() } ?: return null
        val age = currentTimestampProvider.get() - prefsInteractor.getTaskPendingTimestampMs()
        clearPending()
        return taskId.takeIf { age in 0..PENDING_VALID_MS }
    }

    private suspend fun clearPending() {
        prefsInteractor.setTaskPendingId("")
    }

    sealed interface StartResult {
        data object Started : StartResult
        data object NotFound : StartResult

        // No estimate and no activity.
        data object NeedsActivity : StartResult
        data object NeedsDelayReason : StartResult
    }

    companion object {
        private val PENDING_VALID_MS = TimeUnit.MINUTES.toMillis(30)
    }
}
