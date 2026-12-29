package com.example.util.simpletimetracker.feature_task_sync.sync

import com.google.gson.JsonObject
import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroCycleLogInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskEditInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskSessionInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTypeInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncAnswer
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncClient
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncClientFactory
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncException
import com.example.util.simpletimetracker.feature_task_sync.api.string
import com.example.util.simpletimetracker.feature_task_sync.storage.TaskSyncStorage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tasks are edited on both sides, last edit wins. The app owns time: timer and sessions.
 * Throws [TaskSyncException] if sync was not finished, what was already done is not lost.
 */
@Singleton
class TaskSyncEngine @Inject constructor(
    private val storage: TaskSyncStorage,
    private val clientFactory: TaskSyncClientFactory,
    private val requestMapper: TaskSyncRequestMapper,
    private val commandHandler: TaskSyncCommandHandler,
    private val taskRepo: TaskRepo,
    private val taskEditInteractor: TaskEditInteractor,
    private val taskSessionInteractor: TaskSessionInteractor,
    private val taskTimerInteractor: TaskTimerInteractor,
    private val taskTypeInteractor: TaskTypeInteractor,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val pomodoroCycleLogInteractor: PomodoroCycleLogInteractor,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    private val mutex = Mutex()

    suspend fun connect(token: String, address: String): Unit = mutex.withLock {
        val newAddress = TaskSyncClient.parseAddress(address)
            ?: throw TaskSyncException(TaskSyncException.Type.WRONG_ADDRESS)
        // Saved one is not for some other address.
        val savedToken = if (newAddress == storage.address) storage.token.orEmpty() else ""
        val newToken = token.trim().ifEmpty { savedToken }
        if (newToken.isEmpty()) throw TaskSyncException(TaskSyncException.Type.TOKEN_REJECTED)
        val name = clientFactory.create(newAddress, newToken).getInfo().string("name")
            ?: throw TaskSyncException(TaskSyncException.Type.WRONG_ANSWER, "name should be a text")

        storage.resetProgress()
        storage.address = newAddress
        storage.serverName = name
        storage.token = newToken
    }

    suspend fun disconnect(): Unit = mutex.withLock {
        storage.disconnect()
    }

    suspend fun sync(): Unit = mutex.withLock {
        syncInternal()
    }

    /**
     * Returns false if sync is already going.
     */
    suspend fun trySync(): Boolean {
        if (!mutex.tryLock()) return false
        try {
            syncInternal()
        } finally {
            mutex.unlock()
        }
        return true
    }

    private suspend fun syncInternal() {
        if (!storage.isConnected) return
        val token = storage.token ?: throw TaskSyncException(TaskSyncException.Type.TOKEN_REJECTED)
        val client = clientFactory.create(storage.address, token)
        taskSessionInteractor.checkRecords()

        try {
            exchangeAll(client)
        } catch (e: TaskSyncException) {
            if (e.type != TaskSyncException.Type.CURSOR_REJECTED || storage.cursor == null) throw e
            storage.resetProgress()
            exchangeAll(client)
        }
        storage.lastSyncMs = currentTimestampProvider.get()
    }

    private suspend fun exchangeAll(client: TaskSyncClient) {
        if (storage.cursor == null) taskRepo.markAllDirty()
        var round = 0
        while (exchange(client) && round < MAX_ROUNDS) round++
    }

    /**
     * Returns true if there is something more to send or to receive.
     */
    private suspend fun exchange(client: TaskSyncClient): Boolean {
        val tasks = taskRepo.getDirty()
        val sentTasks = tasks.take(MAX_ITEMS)
        // Session should not come before its task.
        val sessions = if (sentTasks.size == tasks.size) taskRepo.getDirtySessions() else emptyList()
        val sentSessions = sessions.sortedBy { it.timeStarted }.take(MAX_ITEMS)
        val results = storage.commands.filter { !it.isSent }

        val types = recordTypeInteractor.getAll()
        val activities = requestMapper.mapActivities(
            types = types,
            longTypeId = taskTypeInteractor.getLongTaskType(types)?.id,
            shortTypeId = taskTypeInteractor.getShortTaskType(types)?.id,
        )
        val activitiesHash = activities.hashCode()
        // Log is updated only on some events.
        if (sentSessions.isNotEmpty()) pomodoroCycleLogInteractor.sync()

        val request = JsonObject()
        request.add("cursor", requestMapper.mapText(storage.cursor))
        if (activitiesHash != storage.activitiesHash) {
            activities.entrySet().forEach { (key, value) -> request.add(key, value) }
        }
        request.add("tasks", requestMapper.mapTasks(sentTasks))
        request.add(
            "sessions",
            requestMapper.mapSessions(
                sessions = sentSessions,
                cycles = if (sentSessions.isEmpty()) emptyList() else pomodoroCycleLogInteractor.getAll(),
            ),
        )
        request.add("timer", requestMapper.mapTimer(taskTimerInteractor.getTimer()))
        request.add("commandResults", requestMapper.mapResults(results))

        val answer = TaskSyncAnswer.fromJson(client.sync(request))

        sentTasks.forEach { onSent(it) }
        onSessionsSent(sentSessions)
        storage.activitiesHash = activitiesHash
        val resultIds = results.map { it.id }.toSet()
        storage.commands = storage.commands.map { if (it.id in resultIds) it.copy(isSent = true) else it }
        answer.tasks.forEach { save(it) }
        storage.cursor = answer.cursor

        val hasNewResults = commandHandler.handle(answer.commands, answer.nowMs)
        val isMoreToSend = sentTasks.size < tasks.size || sentSessions.size < sessions.size
        return hasNewResults || isMoreToSend || answer.hasMore
    }

    // Could be changed in the app during the request, then it is sent again.
    private suspend fun onSent(task: Task) {
        when {
            taskRepo.get(task.id) != task -> return
            task.isDeleted -> taskRepo.remove(task.id)
            else -> taskRepo.save(task.copy(isDirty = false))
        }
    }

    private suspend fun onSessionsSent(sessions: List<TaskSession>) {
        if (sessions.isEmpty()) return
        val current = taskRepo.getDirtySessions().toSet()
        sessions.filter { it in current }.forEach {
            if (it.isDeleted) taskRepo.removeSession(it.id) else taskRepo.saveSession(it.copy(isDirty = false))
        }
    }

    private suspend fun save(remote: TaskSyncAnswer.RemoteTask) {
        val local = taskRepo.get(remote.id)
        if (local != null && local.isDirty && local.lastEditedMs > remote.editedMs) return
        if (remote.isDeleted) {
            if (local != null) taskEditInteractor.onDeletedOutside(remote.id)
            return
        }
        val task = Task(
            id = remote.id,
            title = remote.title.trim(),
            estimateMinutes = remote.estimateMinutes,
            typeId = remote.activityId,
            isDone = remote.isDone,
            lastEditedMs = remote.editedMs,
            isDirty = false,
        )
        if (task != local) taskRepo.save(task)
    }

    companion object {
        private const val MAX_ITEMS = 500
        private const val MAX_ROUNDS = 50
    }
}
