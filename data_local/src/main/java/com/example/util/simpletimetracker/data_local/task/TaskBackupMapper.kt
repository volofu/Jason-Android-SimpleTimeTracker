package com.example.util.simpletimetracker.data_local.task

import com.example.util.simpletimetracker.domain.extension.orZero
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import javax.inject.Inject

/**
 * Access token is never a part of a backup.
 */
class TaskBackupMapper @Inject constructor() {

    fun toBackupString(task: Task): String {
        return listOf(
            ROW_TASK,
            task.id,
            task.title.replace("\t", " ").replace("\r", " ").replace("\n", " "),
            task.estimateMinutes?.toString().orEmpty(),
            task.typeId.toString(),
            if (task.isDone) "1" else "0",
            task.lastEditedMs.toString(),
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
        ).joinToString(separator = "\t", postfix = "\n")
    }

    fun taskFromBackupString(parts: List<String>): Task? {
        if (parts.firstOrNull() != ROW_TASK) return null
        return Task(
            id = parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: return null,
            title = parts.getOrNull(2).orEmpty(),
            estimateMinutes = parts.getOrNull(3)?.toDoubleOrNull(),
            typeId = parts.getOrNull(4)?.toLongOrNull().orZero(),
            isDone = parts.getOrNull(5) == "1",
            lastEditedMs = parts.getOrNull(6)?.toLongOrNull().orZero(),
            // Task app could have been changed since then.
            isDirty = true,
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
            isDirty = true,
        )
    }

    companion object {
        const val ROW_TASK = "task"
        const val ROW_TASK_SESSION = "taskSession"
    }
}
