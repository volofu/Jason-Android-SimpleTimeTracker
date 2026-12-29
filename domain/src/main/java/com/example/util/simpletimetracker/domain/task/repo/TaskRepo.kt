package com.example.util.simpletimetracker.domain.task.repo

import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession

interface TaskRepo {

    /**
     * Without the deleted ones.
     */
    suspend fun getAll(): List<Task>

    /**
     * Changes to send, with the deleted ones.
     */
    suspend fun getDirty(): List<Task>

    suspend fun get(id: String): Task?

    suspend fun save(task: Task)

    suspend fun remove(id: String)

    suspend fun getSessions(): List<TaskSession>

    suspend fun getDirtySessions(): List<TaskSession>

    suspend fun saveSession(session: TaskSession)

    suspend fun removeSession(id: String)

    /**
     * Everything is sent again.
     */
    suspend fun markAllDirty()

    /**
     * Activity id to id of the task that is being worked on. Running activity is identified by its type.
     */
    suspend fun getLinks(): Map<Long, String>

    suspend fun saveLink(typeId: Long, taskId: String)

    suspend fun removeLink(typeId: Long)

    suspend fun clear()
}
