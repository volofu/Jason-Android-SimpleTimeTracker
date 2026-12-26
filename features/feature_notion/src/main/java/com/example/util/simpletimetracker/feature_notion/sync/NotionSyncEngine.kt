package com.example.util.simpletimetracker.feature_notion.sync

import com.google.gson.JsonObject
import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskStatus
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_notion.api.NotionClient
import com.example.util.simpletimetracker.feature_notion.api.NotionClientFactory
import com.example.util.simpletimetracker.feature_notion.api.NotionException
import com.example.util.simpletimetracker.feature_notion.api.NotionSchema
import com.example.util.simpletimetracker.feature_notion.api.NotionSchemaLoader
import com.example.util.simpletimetracker.feature_notion.api.json
import com.example.util.simpletimetracker.feature_notion.api.string
import com.example.util.simpletimetracker.feature_notion.storage.NotionStorage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Notion owns tasks: title, estimate, chosen activity, completion.
 * The app owns time: timer status and sessions.
 * Throws [NotionException] if sync was not finished, what was already done is not lost.
 */
@Singleton
class NotionSyncEngine @Inject constructor(
    private val storage: NotionStorage,
    private val clientFactory: NotionClientFactory,
    private val schemaLoader: NotionSchemaLoader,
    private val activitiesSync: NotionActivitiesSync,
    private val sessionsSync: NotionSessionsSync,
    private val taskRepo: TaskRepo,
    private val taskTimerInteractor: TaskTimerInteractor,
    private val pendingStartNotifier: NotionPendingStartNotifier,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    private val mutex = Mutex()

    suspend fun connect(token: String, databaseLink: String): Unit = mutex.withLock {
        val newToken = token.trim().ifEmpty { storage.token.orEmpty() }
        if (newToken.isEmpty()) throw NotionException(NotionException.Type.TOKEN_REJECTED)
        val schema = schemaLoader.load(clientFactory.create(newToken), databaseLink)

        // Tasks from another database do not exist here. Tracked time stays in the app.
        val prevSchema = storage.schema
        if (prevSchema != null && prevSchema.tasksId != schema.tasksId) taskRepo.clear()
        storage.resetProgress()
        storage.token = newToken
        storage.databaseLink = databaseLink.trim()
        storage.schema = schema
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
        var schema = storage.schema ?: return
        val token = storage.token ?: throw NotionException(NotionException.Type.TOKEN_REJECTED)
        val client = clientFactory.create(token)
        val errors = NotionErrorCollector()
        val now = currentTimestampProvider.get()
        val isFull = now - storage.lastFullSyncMs !in 0..FULL_SYNC_PERIOD_MS

        if (isFull) {
            schema = schemaLoader.reload(client, schema)
            storage.schema = schema
        }
        activitiesSync.sync(client, schema, force = isFull)

        val pages = pull(client, schema, isFull)
        handleRequests(client, pages, errors)
        pushTasks(client, schema, errors)
        sessionsSync.checkRecords(client, errors)
        sessionsSync.push(client, schema, errors)

        errors.first?.let { error ->
            // Something could have been renamed, look at everything next time.
            if (error.type == NotionException.Type.INVALID_REQUEST) storage.lastFullSyncMs = 0
            throw error
        }
        if (isFull) storage.lastFullSyncMs = now
        storage.lastSyncMs = now
    }

    private suspend fun pull(
        client: NotionClient,
        schema: NotionSchema,
        isFull: Boolean,
    ): List<NotionTaskPage> {
        val filter = if (isFull) {
            getNotDoneFilter(schema)
        } else {
            json(
                "timestamp" to "last_edited_time",
                "last_edited_time" to json("on_or_after" to Instant.ofEpochMilli(storage.cursorMs).toString()),
            )
        }
        val pages = client.query(schema.tasksId, filter, MAX_TASKS)
            .mapNotNull { NotionTaskPage.fromJson(it, schema) }

        // Activity could be added to the list just now.
        val isUnknownActivity = pages.any { it.activityPageId != null && it.activityPageId !in storage.activities }
        if (isUnknownActivity && !isFull) activitiesSync.sync(client, schema, force = true)

        val activities = storage.activities
        pages.forEach { save(it, activities) }
        if (isFull && pages.size < MAX_TASKS) hideMissing(pages)

        // Edit time is rounded to a minute and pages can appear in the results a bit later.
        val lastEdited = pages.maxOfOrNull { it.lastEditedMs } ?: 0L
        val fallback = if (isFull) currentTimestampProvider.get() else 0L
        val newCursor = (if (lastEdited != 0L) lastEdited else fallback) - CURSOR_MARGIN_MS
        storage.cursorMs = maxOf(storage.cursorMs, newCursor)
        return pages
    }

    private suspend fun save(page: NotionTaskPage, activities: Map<String, Long>) {
        val local = taskRepo.getByPageId(page.id) ?: findCreated(page)
        // Finished tasks are not needed, unless they are known already.
        if (local == null && page.isDone) return
        val typeId = page.activityPageId?.let(activities::get) ?: 0L
        val task = Task(
            id = local?.id ?: UUID.randomUUID().toString(),
            pageId = page.id,
            title = page.title,
            estimateMinutes = page.estimateMinutes,
            // Choice that was made in the app is not sent yet.
            typeId = if (local?.isDirty == true) local.typeId else typeId,
            isDone = page.isDone,
            lastEditedMs = page.lastEditedMs,
            pushedStatus = page.status,
            isDirty = local?.isDirty ?: false,
        )
        if (task != local) taskRepo.save(task)
    }

    // Page was created, but the app does not know about it.
    private suspend fun findCreated(page: NotionTaskPage): Task? {
        return taskRepo.getAll().firstOrNull {
            it.pageId == null && it.isCreateAttempted && it.title == page.title
        }
    }

    // Deleted, or done while the app did not look.
    private suspend fun hideMissing(pages: List<NotionTaskPage>) {
        val pageIds = pages.map { it.id }.toSet()
        taskRepo.getAll()
            .filter { it.pageId != null && !it.isDone && it.pageId !in pageIds }
            .forEach { taskRepo.save(it.copy(isDone = true)) }
    }

    private suspend fun handleRequests(
        client: NotionClient,
        pages: List<NotionTaskPage>,
        errors: NotionErrorCollector,
    ) {
        val requested = pages.filter { it.request != null }
        if (requested.isEmpty()) return
        val now = currentTimestampProvider.get()

        // Is cleared first: otherwise, if it fails, the same request would be executed again later.
        val cleared = mutableListOf<NotionTaskPage>()
        requested.forEach { page ->
            errors.collect {
                client.updatePage(page.id, json(NotionSchema.TASK_REQUEST to json("select" to null)))
                cleared += page
            }
        }

        val valid = cleared.filter { now - it.lastEditedMs <= REQUEST_VALID_MS }
        valid.filter { it.request == NotionTaskPage.Request.STOP }.forEach { page ->
            taskRepo.getByPageId(page.id)?.let { taskTimerInteractor.stop(it.id) }
        }
        // Only one can be running.
        valid.filter { it.request == NotionTaskPage.Request.START }
            .maxByOrNull { it.lastEditedMs }
            ?.let { taskRepo.getByPageId(it.id) }
            ?.let { start(it) }
    }

    private suspend fun start(task: Task) {
        when (taskTimerInteractor.start(task.id)) {
            is TaskTimerInteractor.StartResult.NeedsDelayReason -> {
                taskTimerInteractor.savePending(task.id)
                pendingStartNotifier.show(task.title)
            }
            is TaskTimerInteractor.StartResult.NeedsActivity -> {
                needsEstimateIds += task.id
            }
            is TaskTimerInteractor.StartResult.Started,
            is TaskTimerInteractor.StartResult.NotFound,
            -> Unit
        }
    }

    // Tasks that could not be started, until it is written on their pages.
    private val needsEstimateIds = mutableSetOf<String>()

    private suspend fun pushTasks(
        client: NotionClient,
        schema: NotionSchema,
        errors: NotionErrorCollector,
    ) {
        val activityPageIds = storage.activities.entries.associate { it.value to it.key }
        taskRepo.getAll().filter { it.pageId == null }.forEach { task ->
            errors.collect { create(client, schema, task, activityPageIds) }
        }

        taskTimerInteractor.getStatuses(taskRepo.getAll()).forEach { (task, currentStatus) ->
            val pageId = task.pageId ?: return@forEach
            val status = if (task.id in needsEstimateIds) TaskStatus.NEEDS_ESTIMATE else currentStatus
            val properties = JsonObject()
            if (task.isDirty) {
                properties.add(NotionSchema.TASK_ACTIVITY, getActivityProperty(activityPageIds[task.typeId]))
            }
            if (status != task.pushedStatus) {
                val value = status?.let { json("name" to NotionTaskPage.statusNames[it]) }
                properties.add(NotionSchema.TASK_STATUS, json("select" to value))
            }
            if (properties.size() == 0) return@forEach

            errors.collect {
                try {
                    client.updatePage(pageId, properties)
                    needsEstimateIds -= task.id
                    update(task) { it.copy(pushedStatus = status) }
                } catch (e: NotionException) {
                    if (e.type != NotionException.Type.NOT_FOUND) throw e
                    // Was deleted in Notion.
                    update(task) { it.copy(pushedStatus = status, isDone = true) }
                }
            }
        }
        needsEstimateIds.clear()
    }

    private suspend fun create(
        client: NotionClient,
        schema: NotionSchema,
        task: Task,
        activityPageIds: Map<Long, String>,
    ) {
        val existing = if (task.isCreateAttempted) {
            val filter = json("property" to schema.taskTitle, "title" to json("equals" to task.title))
            client.query(schema.tasksId, filter, limit = 1).firstOrNull()?.string("id")
                // Known one just has the same title.
                ?.takeIf { taskRepo.getByPageId(it) == null }
        } else {
            null
        }
        if (existing == null) taskRepo.save(task.copy(isCreateAttempted = true))
        val pageId = existing ?: client.createPage(
            dataSourceId = schema.tasksId,
            properties = json(
                schema.taskTitle to json("title" to listOf(json("text" to json("content" to task.title)))),
                NotionSchema.TASK_ACTIVITY to getActivityProperty(activityPageIds[task.typeId]),
            ),
        ).string("id")
        update(task) { it.copy(pageId = pageId, isCreateAttempted = false) }
    }

    // Could be changed in the app during the request, then it is sent again.
    private suspend fun update(sent: Task, change: (Task) -> Task) {
        val current = taskRepo.get(sent.id) ?: return
        val isChanged = current.typeId != sent.typeId
        taskRepo.save(change(current).copy(isDirty = isChanged))
    }

    private fun getActivityProperty(activityPageId: String?): JsonObject {
        return json("relation" to listOfNotNull(activityPageId).map { json("id" to it) })
    }

    private fun getNotDoneFilter(schema: NotionSchema): JsonObject? {
        val name = schema.done ?: return null
        if (schema.isDoneCheckbox) {
            return json("property" to name, "checkbox" to json("equals" to false))
        }
        if (schema.doneValues.isEmpty()) return null
        return json(
            "and" to schema.doneValues.map {
                json("property" to name, "status" to json("does_not_equal" to it))
            },
        )
    }

    companion object {
        private const val MAX_TASKS = 500
        private val FULL_SYNC_PERIOD_MS = TimeUnit.HOURS.toMillis(12)
        private val CURSOR_MARGIN_MS = TimeUnit.MINUTES.toMillis(2)

        // Background check is every 15 minutes, older request is not what the user wants now.
        private val REQUEST_VALID_MS = TimeUnit.MINUTES.toMillis(20)
    }
}
