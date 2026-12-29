package com.example.util.simpletimetracker.domain.task.interactor

import com.example.util.simpletimetracker.domain.record.model.RunningRecord
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import java.util.UUID
import javax.inject.Inject

/**
 * Follows running activities to know which time was spent on which task.
 */
class TaskTimeInteractor @Inject constructor(
    private val taskRepo: TaskRepo,
    private val taskSyncInteractor: TaskSyncInteractor,
) {

    suspend fun getTaskId(typeId: Long): String? {
        return taskRepo.getLinks()[typeId]
    }

    suspend fun onStarted(typeId: Long, taskId: String?) {
        if (taskId == null) {
            // Could be left from the activity that was removed.
            taskRepo.removeLink(typeId)
        } else {
            taskRepo.saveLink(typeId, taskId)
        }
        taskSyncInteractor.requestSync()
    }

    suspend fun onTypeChanged(prevTypeId: Long, typeId: Long) {
        if (prevTypeId == typeId) return
        getTaskId(prevTypeId)?.let { taskId ->
            taskRepo.removeLink(prevTypeId)
            taskRepo.saveLink(typeId, taskId)
        }
        taskSyncInteractor.requestSync()
    }

    /**
     * [recordId] is null if record was not saved, because it was too short.
     */
    suspend fun onStopped(runningRecord: RunningRecord, recordId: Long?, timeEnded: Long) {
        val taskId = getTaskId(runningRecord.id)
        if (taskId == null) {
            taskSyncInteractor.requestSync()
            return
        }
        taskRepo.removeLink(runningRecord.id)
        if (recordId != null) {
            TaskSession(
                id = UUID.randomUUID().toString(),
                taskId = taskId,
                recordId = recordId,
                typeId = runningRecord.id,
                timeStarted = runningRecord.timeStarted,
                timeEnded = timeEnded,
                isDirty = true,
            ).let { taskRepo.saveSession(it) }
        }
        taskSyncInteractor.requestSync()
    }
}
