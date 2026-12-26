package com.example.util.simpletimetracker.feature_notion.interactor

import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import com.example.util.simpletimetracker.feature_notion.R
import com.example.util.simpletimetracker.feature_notion.api.NotionException
import com.example.util.simpletimetracker.feature_notion.storage.NotionStorage
import com.example.util.simpletimetracker.feature_notion.sync.NotionSyncEngine
import com.example.util.simpletimetracker.feature_notion.sync.NotionSyncScheduler
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

class NotionTaskSyncInteractorImpl @Inject constructor(
    private val storage: NotionStorage,
    // Engine starts activities, which in turn ask for a sync.
    private val engine: Lazy<NotionSyncEngine>,
    private val scheduler: NotionSyncScheduler,
    private val resourceRepo: ResourceRepo,
) : TaskSyncInteractor {

    override suspend fun getState(): TaskSyncInteractor.State = withContext(Dispatchers.IO) {
        TaskSyncInteractor.State(
            isConnected = storage.isConnected,
            databaseName = storage.schema?.tasksName.orEmpty(),
            databaseLink = storage.databaseLink,
            lastSyncMs = storage.lastSyncMs,
            lastError = storage.lastError,
        )
    }

    override suspend fun connect(token: String, databaseLink: String): String? = withContext(Dispatchers.IO) {
        val error = getError { engine.get().connect(token, databaseLink) }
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

    private suspend fun getError(block: suspend () -> Unit): String? {
        return try {
            block()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: NotionException) {
            mapError(e)
        } catch (e: Exception) {
            Timber.e(e)
            resourceRepo.getString(R.string.notion_error_other, e.javaClass.simpleName)
        }
    }

    private fun mapError(error: NotionException): String {
        return when (error.type) {
            NotionException.Type.OFFLINE -> resourceRepo.getString(R.string.notion_error_offline)
            NotionException.Type.TOKEN_REJECTED -> resourceRepo.getString(R.string.notion_error_token)
            NotionException.Type.NOT_FOUND -> resourceRepo.getString(R.string.notion_error_access)
            NotionException.Type.WRONG_LINK -> resourceRepo.getString(R.string.notion_error_link)
            NotionException.Type.MISSING_PROPERTIES ->
                resourceRepo.getString(R.string.notion_error_missing, error.details)
            NotionException.Type.INVALID_REQUEST,
            NotionException.Type.OTHER,
            -> resourceRepo.getString(R.string.notion_error_other, error.details)
        }
    }
}
