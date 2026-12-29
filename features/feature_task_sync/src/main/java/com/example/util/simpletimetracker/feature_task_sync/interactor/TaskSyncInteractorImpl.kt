package com.example.util.simpletimetracker.feature_task_sync.interactor

import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import com.example.util.simpletimetracker.feature_task_sync.R
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncException
import com.example.util.simpletimetracker.feature_task_sync.storage.TaskSyncStorage
import com.example.util.simpletimetracker.feature_task_sync.sync.TaskSyncEngine
import com.example.util.simpletimetracker.feature_task_sync.sync.TaskSyncScheduler
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

class TaskSyncInteractorImpl @Inject constructor(
    private val storage: TaskSyncStorage,
    // Engine starts activities, which in turn ask for a sync.
    private val engine: Lazy<TaskSyncEngine>,
    private val scheduler: TaskSyncScheduler,
    private val resourceRepo: ResourceRepo,
) : TaskSyncInteractor {

    override suspend fun getState(): TaskSyncInteractor.State = withContext(Dispatchers.IO) {
        TaskSyncInteractor.State(
            isConnected = storage.isConnected,
            serverName = storage.serverName,
            address = storage.address,
            lastSyncMs = storage.lastSyncMs,
            lastError = storage.lastError,
        )
    }

    override suspend fun connect(token: String, address: String): String? = withContext(Dispatchers.IO) {
        val error = getError { engine.get().connect(token, address) }
        if (error == null) scheduler.schedulePeriodic()
        error
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        scheduler.cancel()
        engine.get().disconnect()
    }

    override suspend fun sync(): String? = withContext(Dispatchers.IO) {
        if (!storage.isConnected) return@withContext null
        getError { engine.get().sync() }.also { storage.lastError = it.orEmpty() }
    }

    override suspend fun pull(): Unit = withContext(Dispatchers.IO) {
        if (!storage.isConnected) return@withContext
        var isDone = true
        val error = getError { isDone = engine.get().trySync() }
        if (isDone) storage.lastError = error.orEmpty()
    }

    override fun requestSync() {
        if (!storage.isConnected) return
        // Is called when activities are started and stopped, a problem here should not affect them.
        runCatching { scheduler.syncNow() }.onFailure(Timber::e)
    }

    override suspend fun onDataReplaced(): Unit = withContext(Dispatchers.IO) {
        storage.resetProgress()
        requestSync()
    }

    private suspend fun getError(block: suspend () -> Unit): String? {
        return try {
            block()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: TaskSyncException) {
            mapError(e)
        } catch (e: Exception) {
            Timber.e(e)
            resourceRepo.getString(R.string.task_error_other, e.javaClass.simpleName)
        }
    }

    private fun mapError(error: TaskSyncException): String {
        val textId = when (error.type) {
            TaskSyncException.Type.OFFLINE -> R.string.task_error_offline
            TaskSyncException.Type.TOKEN_REJECTED -> R.string.task_error_token
            TaskSyncException.Type.WRONG_ADDRESS -> R.string.task_error_address
            TaskSyncException.Type.NOT_FOUND -> R.string.task_error_not_found
            TaskSyncException.Type.WRONG_ANSWER -> R.string.task_error_answer
            TaskSyncException.Type.CURSOR_REJECTED,
            TaskSyncException.Type.OTHER,
            -> R.string.task_error_other
        }
        return resourceRepo.getString(textId, error.details)
    }
}
