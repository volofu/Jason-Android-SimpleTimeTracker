package com.example.util.simpletimetracker.data_local.task

import com.example.util.simpletimetracker.domain.extension.orZero
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import javax.inject.Inject

/**
 * Access token is never a part of a backup.
 */
class TaskBackupMapper @Inject constructor(
    private val taskDataLocalMapper: TaskDataLocalMapper,
) {

    fun toBackupString(task: Task): String {
        return listOf(
            ROW_TASK,
            task.id,
            task.pageId.orEmpty(),
            task.title.replace("\t", " ").replace("\r", " ").replace("\n", " "),
            task.estimateMinutes?.toString().orEmpty(),
            task.typeId.toString(),
            mapBoolean(task.isDone),
            task.lastEditedMs.toString(),
            taskDataLocalMapper.mapStatus(task.pushedStatus)?.toString().orEmpty(),
            mapBoolean(task.isDirty),
            mapBoolean(task.isCreateAttempted),
        ).joinToString(separator = "\t", postfix = "\n")
    }

    fun toBackupString(session: TaskSession): String {
        return listOf(
            ROW_TASK_SESSION,
            session.id,
            session.taskId,
            session.recordId.toString(),
            session.typeId.toString(),
            session.timeStarted.toString(),
            session.timeEnded.toString(),
            session.pageId.orEmpty(),
            mapBoolean(session.isDirty),
            mapBoolean(session.isCreateAttempted),
        ).joinToString(separator = "\t", postfix = "\n")
    }

    fun taskFromBackupString(parts: List<String>): Task? {
        if (parts.firstOrNull() != ROW_TASK) return null
        return Task(
            id = parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: return null,
            pageId = parts.getOrNull(2)?.takeIf { it.isNotEmpty() },
            title = parts.getOrNull(3).orEmpty(),
            estimateMinutes = parts.getOrNull(4)?.toDoubleOrNull(),
            typeId = parts.getOrNull(5)?.toLongOrNull().orZero(),
            isDone = parts.getOrNull(6) == "1",
            lastEditedMs = parts.getOrNull(7)?.toLongOrNull().orZero(),
            pushedStatus = taskDataLocalMapper.mapStatus(parts.getOrNull(8)?.toLongOrNull()),
            isDirty = parts.getOrNull(9) == "1",
            isCreateAttempted = parts.getOrNull(10) == "1",
        )
    }

    fun sessionFromBackupString(parts: List<String>): TaskSession? {
        if (parts.firstOrNull() != ROW_TASK_SESSION) return null
        return TaskSession(
            id = parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: return null,
            taskId = parts.getOrNull(2).orEmpty(),
            recordId = parts.getOrNull(3)?.toLongOrNull().orZero(),
            typeId = parts.getOrNull(4)?.toLongOrNull().orZero(),
            timeStarted = parts.getOrNull(5)?.toLongOrNull().orZero(),
            timeEnded = parts.getOrNull(6)?.toLongOrNull().orZero(),
            pageId = parts.getOrNull(7)?.takeIf { it.isNotEmpty() },
            isDirty = parts.getOrNull(8) == "1",
            isCreateAttempted = parts.getOrNull(9) == "1",
        )
    }

    private fun mapBoolean(value: Boolean): String = if (value) "1" else "0"

    companion object {
        const val ROW_TASK = "task"
        const val ROW_TASK_SESSION = "taskSession"
    }
}
