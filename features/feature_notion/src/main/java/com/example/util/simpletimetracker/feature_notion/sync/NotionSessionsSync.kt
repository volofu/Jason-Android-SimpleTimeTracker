package com.example.util.simpletimetracker.feature_notion.sync

import com.google.gson.JsonObject
import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroCycleLogInteractor
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleLogEntry
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_notion.api.NotionClient
import com.example.util.simpletimetracker.feature_notion.api.NotionException
import com.example.util.simpletimetracker.feature_notion.api.NotionSchema
import com.example.util.simpletimetracker.feature_notion.api.json
import com.example.util.simpletimetracker.feature_notion.api.string
import com.example.util.simpletimetracker.feature_notion.storage.NotionStorage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.math.roundToLong

/**
 * Sends time that was tracked on tasks. The app is the only one that knows it, nothing is read back.
 */
class NotionSessionsSync @Inject constructor(
    private val storage: NotionStorage,
    private val taskRepo: TaskRepo,
    private val recordInteractor: RecordInteractor,
    private val pomodoroCycleLogInteractor: PomodoroCycleLogInteractor,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    /**
     * Records can be changed or deleted later.
     */
    suspend fun checkRecords(client: NotionClient, errors: NotionErrorCollector) {
        val threshold = currentTimestampProvider.get() - TimeUnit.DAYS.toMillis(CHECK_DAYS)
        val sessions = taskRepo.getSessions()
            .filter { it.recordId != NO_RECORD && it.timeEnded >= threshold }
            .map { it to recordInteractor.get(it.recordId) }

        sessions.forEach { (session, record) ->
            if (record == null) return@forEach
            val updated = session.copy(
                typeId = record.typeId,
                timeStarted = record.timeStarted,
                timeEnded = record.timeEnded,
            )
            if (updated != session) taskRepo.saveSession(updated.copy(isDirty = true))
        }

        val deleted = sessions.filter { it.second == null }.map { it.first }
        // Many at once is more like data being cleared than a correction, history in Notion should stay.
        val isKept = deleted.size > MAX_DELETED
        deleted.forEach { session ->
            if (isKept) {
                taskRepo.saveSession(session.copy(recordId = NO_RECORD))
                return@forEach
            }
            val pageId = session.pageId
            errors.collect {
                if (pageId != null) {
                    try {
                        client.trashPage(pageId)
                    } catch (e: NotionException) {
                        // Is already deleted there.
                        if (e.type != NotionException.Type.NOT_FOUND) throw e
                    }
                }
                taskRepo.removeSession(session.id)
            }
        }
    }

    suspend fun push(client: NotionClient, schema: NotionSchema, errors: NotionErrorCollector) {
        val sessions = taskRepo.getSessions().filter { it.isDirty }
        if (sessions.isEmpty()) return
        val tasks = taskRepo.getAll().associateBy { it.id }
        val activityPageIds = storage.activities.entries.associate { it.value to it.key }
        // Log is updated only on some events.
        pomodoroCycleLogInteractor.sync()
        val cycles = pomodoroCycleLogInteractor.getAll()

        sessions.sortedBy { it.timeStarted }.forEach { session ->
            val task = tasks[session.taskId] ?: return@forEach
            val taskPageId = task.pageId ?: return@forEach
            errors.collect {
                val properties = getProperties(
                    session = session,
                    title = task.title,
                    taskPageId = taskPageId,
                    activityPageId = activityPageIds[session.typeId],
                    cycles = cycles,
                    schema = schema,
                )
                val pageId = push(client, schema, session, properties)
                taskRepo.saveSession(session.copy(pageId = pageId, isDirty = false))
            }
        }
    }

    private suspend fun push(
        client: NotionClient,
        schema: NotionSchema,
        session: TaskSession,
        properties: JsonObject,
    ): String? {
        val pageId = session.pageId ?: if (session.isCreateAttempted) find(client, schema, session) else null
        if (pageId != null) {
            try {
                client.updatePage(pageId, properties)
                return pageId
            } catch (e: NotionException) {
                // Was deleted in Notion, create again.
                if (e.type != NotionException.Type.NOT_FOUND) throw e
            }
        }
        // If the answer is lost, page is searched next time to not have the same session twice.
        taskRepo.saveSession(session.copy(pageId = null, isCreateAttempted = true))
        return client.createPage(schema.sessionsId, properties).string("id")
    }

    private suspend fun find(client: NotionClient, schema: NotionSchema, session: TaskSession): String? {
        return client.query(
            dataSourceId = schema.sessionsId,
            filter = json(
                "property" to NotionSchema.SESSION_ID,
                "rich_text" to json("equals" to session.id),
            ),
            limit = 1,
        ).firstOrNull()?.string("id")
    }

    private fun getProperties(
        session: TaskSession,
        title: String,
        taskPageId: String,
        activityPageId: String?,
        cycles: List<PomodoroCycleLogEntry>,
        schema: NotionSchema,
    ): JsonObject {
        val minutes = (session.timeEnded - session.timeStarted).toDouble() / TimeUnit.MINUTES.toMillis(1)
        val pomodoros = cycles.count {
            it.type == PomodoroCycleType.Focus && it.isCompleted &&
                it.endMs > session.timeStarted && it.endMs <= session.timeEnded + TIME_MARGIN_MS
        }
        return json(
            schema.sessionTitle to json("title" to listOf(json("text" to json("content" to title)))),
            NotionSchema.SESSION_TASK to json("relation" to listOf(json("id" to taskPageId))),
            NotionSchema.SESSION_ACTIVITY to json("relation" to listOfNotNull(activityPageId).map { json("id" to it) }),
            NotionSchema.SESSION_START to json("date" to json("start" to formatTime(session.timeStarted))),
            NotionSchema.SESSION_END to json("date" to json("start" to formatTime(session.timeEnded))),
            NotionSchema.SESSION_MINUTES to json("number" to (minutes * 10).roundToLong() / 10.0),
            NotionSchema.SESSION_POMODOROS to json("number" to pomodoros),
            NotionSchema.SESSION_ID to json("rich_text" to listOf(json("text" to json("content" to session.id)))),
        )
    }

    private fun formatTime(timestamp: Long): String {
        return Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
    }

    companion object {
        private const val NO_RECORD = 0L

        // Pomodoro cycles are kept a bit longer than that.
        private const val CHECK_DAYS = 30L
        private const val MAX_DELETED = 5
        private const val TIME_MARGIN_MS = 1000L
    }
}
