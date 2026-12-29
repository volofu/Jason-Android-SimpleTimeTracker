package com.example.util.simpletimetracker.data_local.task

import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import javax.inject.Inject

class TaskRepoImpl @Inject constructor(
    private val taskDao: TaskDao,
    private val mapper: TaskDataLocalMapper,
) : TaskRepo {

    override suspend fun getAll(): List<Task> {
        return taskDao.getAll().map(mapper::map)
    }

    override suspend fun get(id: String): Task? {
        return taskDao.get(id)?.let(mapper::map)
    }

    override suspend fun getDirty(): List<Task> {
        return taskDao.getDirty().map(mapper::map)
    }

    override suspend fun save(task: Task) {
        taskDao.insert(mapper.map(task))
    }

    override suspend fun remove(id: String) {
        taskDao.delete(id)
    }

    override suspend fun getSessions(): List<TaskSession> {
        return taskDao.getSessions().map(mapper::map)
    }

    override suspend fun getDirtySessions(): List<TaskSession> {
        return taskDao.getDirtySessions().map(mapper::map)
    }

    override suspend fun saveSession(session: TaskSession) {
        taskDao.insertSession(mapper.map(session))
    }

    override suspend fun removeSession(id: String) {
        taskDao.deleteSession(id)
    }

    override suspend fun markAllDirty() {
        taskDao.markAllDirty()
        taskDao.markAllSessionsDirty()
    }

    override suspend fun getLinks(): Map<Long, String> {
        return taskDao.getLinks().associate { it.typeId to it.taskId }
    }

    override suspend fun saveLink(typeId: Long, taskId: String) {
        taskDao.insertLink(TaskLinkDBO(typeId = typeId, taskId = taskId))
    }

    override suspend fun removeLink(typeId: Long) {
        taskDao.deleteLink(typeId)
    }

    override suspend fun clear() {
        taskDao.clear()
        taskDao.clearSessions()
        taskDao.clearLinks()
    }
}
