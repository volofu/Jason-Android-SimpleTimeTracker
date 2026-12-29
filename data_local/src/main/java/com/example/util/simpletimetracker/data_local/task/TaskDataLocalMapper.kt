package com.example.util.simpletimetracker.data_local.task

import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import javax.inject.Inject

class TaskDataLocalMapper @Inject constructor() {

    fun map(dbo: TaskDBO): Task {
        return Task(
            id = dbo.id,
            title = dbo.title,
            estimateMinutes = dbo.estimateMinutes,
            typeId = dbo.typeId,
            isDone = dbo.isDone,
            lastEditedMs = dbo.lastEditedMs,
            isDirty = dbo.isDirty,
            isDeleted = dbo.isDeleted,
        )
    }

    fun map(domain: Task): TaskDBO {
        return TaskDBO(
            id = domain.id,
            title = domain.title,
            estimateMinutes = domain.estimateMinutes,
            typeId = domain.typeId,
            isDone = domain.isDone,
            lastEditedMs = domain.lastEditedMs,
            isDirty = domain.isDirty,
            isDeleted = domain.isDeleted,
        )
    }

    fun map(dbo: TaskSessionDBO): TaskSession {
        return TaskSession(
            id = dbo.id,
            taskId = dbo.taskId,
            recordId = dbo.recordId,
            typeId = dbo.typeId,
            timeStarted = dbo.timeStarted,
            timeEnded = dbo.timeEnded,
            isDirty = dbo.isDirty,
            isDeleted = dbo.isDeleted,
        )
    }

    fun map(domain: TaskSession): TaskSessionDBO {
        return TaskSessionDBO(
            id = domain.id,
            taskId = domain.taskId,
            recordId = domain.recordId,
            typeId = domain.typeId,
            timeStarted = domain.timeStarted,
            timeEnded = domain.timeEnded,
            isDirty = domain.isDirty,
            isDeleted = domain.isDeleted,
        )
    }
}
