package com.example.util.simpletimetracker.data_local.task

import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.model.TaskStatus
import javax.inject.Inject

class TaskDataLocalMapper @Inject constructor() {

    fun map(dbo: TaskDBO): Task {
        return Task(
            id = dbo.id,
            pageId = dbo.pageId,
            title = dbo.title,
            estimateMinutes = dbo.estimateMinutes,
            typeId = dbo.typeId,
            isDone = dbo.isDone,
            lastEditedMs = dbo.lastEditedMs,
            pushedStatus = mapStatus(dbo.pushedStatus),
            isDirty = dbo.isDirty,
            isCreateAttempted = dbo.isCreateAttempted,
        )
    }

    fun map(domain: Task): TaskDBO {
        return TaskDBO(
            id = domain.id,
            pageId = domain.pageId,
            title = domain.title,
            estimateMinutes = domain.estimateMinutes,
            typeId = domain.typeId,
            isDone = domain.isDone,
            lastEditedMs = domain.lastEditedMs,
            pushedStatus = mapStatus(domain.pushedStatus),
            isDirty = domain.isDirty,
            isCreateAttempted = domain.isCreateAttempted,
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
            pageId = dbo.pageId,
            isDirty = dbo.isDirty,
            isCreateAttempted = dbo.isCreateAttempted,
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
            pageId = domain.pageId,
            isDirty = domain.isDirty,
            isCreateAttempted = domain.isCreateAttempted,
        )
    }

    fun mapStatus(dbo: Long?): TaskStatus? {
        return when (dbo) {
            0L -> TaskStatus.RUNNING
            1L -> TaskStatus.PAUSED
            2L -> TaskStatus.STOPPED
            3L -> TaskStatus.NEEDS_ESTIMATE
            else -> null
        }
    }

    fun mapStatus(domain: TaskStatus?): Long? {
        return when (domain) {
            TaskStatus.RUNNING -> 0L
            TaskStatus.PAUSED -> 1L
            TaskStatus.STOPPED -> 2L
            TaskStatus.NEEDS_ESTIMATE -> 3L
            null -> null
        }
    }
}
