package com.example.util.simpletimetracker.feature_notion

import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_notion.api.NotionSchema
import com.example.util.simpletimetracker.feature_notion.storage.NotionStorage

class FakeTaskRepo : TaskRepo {
    val tasks = linkedMapOf<String, Task>()
    val sessions = linkedMapOf<String, TaskSession>()
    private val links = mutableMapOf<Long, String>()

    override suspend fun getAll(): List<Task> = tasks.values.toList()
    override suspend fun get(id: String): Task? = tasks[id]
    override suspend fun getByPageId(pageId: String): Task? = tasks.values.firstOrNull { it.pageId == pageId }
    override suspend fun save(task: Task) {
        tasks[task.id] = task
    }
    override suspend fun remove(id: String) {
        tasks.remove(id)
    }
    override suspend fun getSessions(): List<TaskSession> = sessions.values.toList()
    override suspend fun getSessionByRecord(recordId: Long): TaskSession? =
        sessions.values.firstOrNull { it.recordId == recordId }
    override suspend fun saveSession(session: TaskSession) {
        sessions[session.id] = session
    }
    override suspend fun removeSession(id: String) {
        sessions.remove(id)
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

class FakeNotionStorage : NotionStorage {
    override val isConnected: Boolean get() = token != null && schema != null
    override var token: String? = null
    override var databaseLink: String = ""

    // Goes through the saved form.
    override var schema: NotionSchema? = null
        set(value) {
            field = value?.toJson()?.let(NotionSchema::fromJson)
        }
    override var cursorMs: Long = 0
    override var lastFullSyncMs: Long = 0
    override var lastSyncMs: Long = 0
    override var lastError: String = ""
    override var activities: Map<String, Long> = emptyMap()
    override var activitiesHash: Int = 0
    override var activitiesSyncMs: Long = 0

    override fun disconnect() {
        token = null
        resetProgress()
    }

    override fun resetProgress() {
        cursorMs = 0
        lastFullSyncMs = 0
        lastSyncMs = 0
        lastError = ""
        activities = emptyMap()
        activitiesHash = 0
        activitiesSyncMs = 0
    }
}
