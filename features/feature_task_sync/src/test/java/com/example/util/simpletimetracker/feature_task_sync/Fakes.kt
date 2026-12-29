package com.example.util.simpletimetracker.feature_task_sync

import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_task_sync.storage.TaskSyncStorage

class FakeTaskRepo : TaskRepo {
    val tasks = linkedMapOf<String, Task>()
    val sessions = linkedMapOf<String, TaskSession>()
    private val links = mutableMapOf<Long, String>()

    override suspend fun getAll(): List<Task> = tasks.values.filter { !it.isDeleted }
    override suspend fun getDirty(): List<Task> = tasks.values.filter { it.isDirty }
    override suspend fun get(id: String): Task? = tasks[id]
    override suspend fun save(task: Task) {
        tasks[task.id] = task
    }
    override suspend fun remove(id: String) {
        tasks.remove(id)
    }
    override suspend fun getSessions(): List<TaskSession> = sessions.values.filter { !it.isDeleted }
    override suspend fun getDirtySessions(): List<TaskSession> = sessions.values.filter { it.isDirty }
    override suspend fun saveSession(session: TaskSession) {
        sessions[session.id] = session
    }
    override suspend fun removeSession(id: String) {
        sessions.remove(id)
    }
    override suspend fun markAllDirty() {
        tasks.replaceAll { _, value -> value.copy(isDirty = true) }
        sessions.replaceAll { _, value -> value.copy(isDirty = true) }
    }
    override suspend fun getLinks(): Map<Long, String> = links.toMap()
    override suspend fun saveLink(typeId: Long, taskId: String) {
        links[typeId] = taskId
    }
    override suspend fun removeLink(typeId: Long) {
        links.remove(typeId)
    }
    override suspend fun clear() {
        tasks.clear()
        sessions.clear()
        links.clear()
    }
}

class FakeStorage : TaskSyncStorage {
    override val isConnected: Boolean get() = token != null
    override var token: String? = null
    override var address: String = ""
    override var serverName: String = ""
    override var cursor: String? = null
    override var lastSyncMs: Long = 0
    override var lastError: String = ""
    override var activitiesHash: Int = 0
    override var commands: List<TaskSyncStorage.HandledCommand> = emptyList()

    override fun disconnect() {
        token = null
        resetProgress()
    }

    override fun resetProgress() {
        cursor = null
        lastSyncMs = 0
        lastError = ""
        activitiesHash = 0
    }
}
