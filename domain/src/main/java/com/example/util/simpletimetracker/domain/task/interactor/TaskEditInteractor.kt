package com.example.util.simpletimetracker.domain.task.interactor

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import java.util.UUID
import javax.inject.Inject

class TaskEditInteractor @Inject constructor(
    private val taskRepo: TaskRepo,
    private val taskSyncInteractor: TaskSyncInteractor,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    /**
     * Creates a new task if [id] is null.
     */
    suspend fun save(
        id: String?,
        title: String,
        estimateMinutes: Double?,
        typeId: Long,
        isDone: Boolean,
    ) {
        val current = id?.let { taskRepo.get(it) }
        // Was deleted while it was edited.
        if (id != null && current?.isDeleted != false) return
        val task = Task(
            id = current?.id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            estimateMinutes = estimateMinutes,
            typeId = typeId,
            isDone = isDone,
            lastEditedMs = current?.lastEditedMs ?: 0,
            isDirty = current?.isDirty ?: true,
        )
        if (task == current) return
        taskRepo.save(task.copy(lastEditedMs = currentTimestampProvider.get(), isDirty = true))
        taskSyncInteractor.requestSync()
    }

    /**
     * Tracked time stays as records. If the task is running, its activity continues without it.
     */
    suspend fun delete(id: String) {
        val task = taskRepo.get(id) ?: return
        taskRepo.save(
            task.copy(isDeleted = true, isDirty = true, lastEditedMs = currentTimestampProvider.get()),
        )
        clearTime(id)
        taskSyncInteractor.requestSync()
    }

    /**
     * Task was deleted in the task app.
     */
    suspend fun onDeletedOutside(id: String) {
        taskRepo.remove(id)
        clearTime(id)
    }

    private suspend fun clearTime(taskId: String) {
        taskRepo.getSessions().filter { it.taskId == taskId }.forEach { taskRepo.removeSession(it.id) }
        taskRepo.getLinks().filterValues { it == taskId }.keys.forEach { taskRepo.removeLink(it) }
    }
}
