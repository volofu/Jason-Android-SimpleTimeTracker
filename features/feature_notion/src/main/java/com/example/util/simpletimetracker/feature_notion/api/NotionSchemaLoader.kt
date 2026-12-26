package com.example.util.simpletimetracker.feature_notion.api

import com.google.gson.JsonObject
import javax.inject.Inject

/**
 * Finds everything starting from the task database, relations lead to the other ones.
 */
class NotionSchemaLoader @Inject constructor() {

    suspend fun load(client: NotionClient, databaseLink: String): NotionSchema {
        val id = parseId(databaseLink) ?: throw NotionException(NotionException.Type.WRONG_LINK)
        val dataSourceIds = try {
            client.getDatabase(id).array("data_sources").mapNotNull { it.string("id") }
        } catch (e: NotionException) {
            // Could be an id of a data source itself.
            if (e.type != NotionException.Type.NOT_FOUND) throw e
            listOf(id)
        }
        val sources = dataSourceIds.map { client.getDataSource(it) }
        val tasks = sources.minByOrNull { getMissing(it, taskProperties).size }
            ?: throw NotionException(NotionException.Type.NOT_FOUND)
        return load(client, tasks)
    }

    suspend fun reload(client: NotionClient, schema: NotionSchema): NotionSchema {
        return load(client, client.getDataSource(schema.tasksId))
    }

    private suspend fun load(client: NotionClient, tasks: JsonObject): NotionSchema {
        checkProperties(tasks, taskProperties)
        val activities = client.getDataSource(getRelatedId(tasks, NotionSchema.TASK_ACTIVITY))
        checkProperties(activities, activityProperties)
        val sessions = client.getDataSource(getRelatedId(tasks, NotionSchema.TASK_SESSIONS))
        checkProperties(sessions, sessionProperties)

        val done = findDone(tasks)
        return NotionSchema(
            tasksName = getName(tasks),
            tasksId = tasks.string("id").orEmpty(),
            activitiesId = activities.string("id").orEmpty(),
            sessionsId = sessions.string("id").orEmpty(),
            taskTitle = getTitleProperty(tasks),
            activityTitle = getTitleProperty(activities),
            sessionTitle = getTitleProperty(sessions),
            estimate = findEstimate(tasks),
            done = done?.first,
            isDoneCheckbox = done?.second?.string("type") == "checkbox",
            doneValues = done?.second?.let(::getDoneValues).orEmpty(),
        )
    }

    private fun checkProperties(source: JsonObject, expected: Map<String, String>) {
        val missing = getMissing(source, expected)
        if (missing.isEmpty()) return
        throw NotionException(
            type = NotionException.Type.MISSING_PROPERTIES,
            details = "${getName(source)}: ${missing.joinToString()}",
        )
    }

    private fun getMissing(source: JsonObject, expected: Map<String, String>): List<String> {
        val properties = source.obj("properties")
        return expected
            .filter { (name, type) -> properties?.obj(name)?.string("type") != type }
            .map { (name, type) -> "$name ($type)" }
    }

    private fun getRelatedId(source: JsonObject, name: String): String {
        return source.obj("properties")?.obj(name)?.obj("relation")?.string("data_source_id")
            ?: throw NotionException(NotionException.Type.MISSING_PROPERTIES, name)
    }

    private fun getName(source: JsonObject): String {
        return source.array("title").joinToString(separator = "") { it.string("plain_text").orEmpty() }
    }

    private fun getProperties(source: JsonObject): List<Pair<String, JsonObject>> {
        return source.obj("properties")?.entrySet()
            ?.mapNotNull { (name, value) -> (value as? JsonObject)?.let { name to it } }
            .orEmpty()
    }

    private fun getTitleProperty(source: JsonObject): String {
        return getProperties(source).firstOrNull { it.second.string("type") == "title" }?.first
            ?: throw NotionException(NotionException.Type.MISSING_PROPERTIES, "title")
    }

    private fun findEstimate(source: JsonObject): String? {
        val candidates = getProperties(source)
            .filter { it.second.string("type") in listOf("number", "formula") }
            .map { it.first }
        return candidates.firstOrNull { it.trim().equals(ESTIMATE, ignoreCase = true) }
            ?: candidates.firstOrNull { it.trim().startsWith("estimate", ignoreCase = true) }
    }

    private fun findDone(source: JsonObject): Pair<String, JsonObject>? {
        val properties = getProperties(source)
        val statuses = properties.filter { it.second.string("type") == "status" }
        return statuses.firstOrNull { it.first.equals("Status", ignoreCase = true) }
            ?: statuses.firstOrNull()
            ?: properties.firstOrNull { (name, value) ->
                value.string("type") == "checkbox" && doneNames.any { it.equals(name.trim(), ignoreCase = true) }
            }
    }

    private fun getDoneValues(property: JsonObject): List<String> {
        val status = property.obj("status") ?: return emptyList()
        val options = status.array("options").associate { it.string("id") to it.string("name").orEmpty() }
        val completeIds = status.array("groups")
            .firstOrNull { it.string("name").equals("Complete", ignoreCase = true) }
            ?.getAsJsonArray("option_ids")
            ?.map { it.asString }
            .orEmpty()
        return completeIds.mapNotNull(options::get).ifEmpty {
            options.values.filter { name -> doneNames.any { it.equals(name, ignoreCase = true) } }
        }
    }

    companion object {
        private const val ESTIMATE = "Estimate (Mins.)"
        private val doneNames = listOf("Done", "Complete", "Completed")
        private val idRegex = Regex("[0-9a-f]{32}")

        private val taskProperties = mapOf(
            NotionSchema.TASK_ACTIVITY to "relation",
            NotionSchema.TASK_REQUEST to "select",
            NotionSchema.TASK_STATUS to "select",
            NotionSchema.TASK_SESSIONS to "relation",
        )
        private val activityProperties = mapOf(
            NotionSchema.ACTIVITY_ID to "number",
            NotionSchema.ACTIVITY_ARCHIVED to "checkbox",
        )
        private val sessionProperties = mapOf(
            NotionSchema.SESSION_TASK to "relation",
            NotionSchema.SESSION_ACTIVITY to "relation",
            NotionSchema.SESSION_START to "date",
            NotionSchema.SESSION_END to "date",
            NotionSchema.SESSION_MINUTES to "number",
            NotionSchema.SESSION_POMODOROS to "number",
            NotionSchema.SESSION_ID to "rich_text",
        )

        // View id is in the query of the link, it is not needed.
        fun parseId(link: String): String? {
            return link.trim().substringBefore('?').substringBefore('#')
                .substringAfterLast('/')
                .replace("-", "")
                .lowercase()
                // Name of the database goes before the id.
                .takeLast(ID_LENGTH)
                .takeIf { it.matches(idRegex) }
        }

        private const val ID_LENGTH = 32
    }
}
