package com.example.util.simpletimetracker.feature_notion.sync

import com.google.gson.JsonObject
import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.feature_notion.api.NotionClient
import com.example.util.simpletimetracker.feature_notion.api.NotionSchema
import com.example.util.simpletimetracker.feature_notion.api.boolean
import com.example.util.simpletimetracker.feature_notion.api.json
import com.example.util.simpletimetracker.feature_notion.api.number
import com.example.util.simpletimetracker.feature_notion.api.obj
import com.example.util.simpletimetracker.feature_notion.api.string
import com.example.util.simpletimetracker.feature_notion.storage.NotionStorage
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Keeps the list of activities in Notion the same as in the app.
 */
class NotionActivitiesSync @Inject constructor(
    private val storage: NotionStorage,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    suspend fun sync(client: NotionClient, schema: NotionSchema, force: Boolean) {
        val types = recordTypeInteractor.getAll()
        val hash = types.map { Triple(it.id, it.name, it.hidden) }.hashCode()
        val now = currentTimestampProvider.get()
        val isRecent = now - storage.activitiesSyncMs in 0..VALID_MS
        if (!force && isRecent && hash == storage.activitiesHash) return

        val rows = client.query(schema.activitiesId).mapNotNull { map(it, schema) }
        val matched = match(types, rows)
        val result = mutableMapOf<String, Long>()
        types.forEach { type ->
            val row = matched[type.id]
            val properties = getProperties(type, schema)
            when {
                row == null && type.hidden -> return@forEach
                row == null -> client.createPage(schema.activitiesId, properties).string("id")
                else -> {
                    val isSame = row.name == type.name && row.typeId == type.id && row.isArchived == type.hidden
                    if (!isSame) client.updatePage(row.pageId, properties)
                    row.pageId
                }
            }?.let { result[it] = type.id }
        }
        // Was deleted in the app. Rows without an id were added by hand.
        rows.filter { it.pageId !in result && it.typeId != null && !it.isArchived }.forEach {
            client.updatePage(it.pageId, json(NotionSchema.ACTIVITY_ARCHIVED to json("checkbox" to true)))
        }

        storage.activities = result
        storage.activitiesHash = hash
        storage.activitiesSyncMs = now
    }

    // Name goes first, because ids are different if the app was set up again.
    private fun match(types: List<RecordType>, rows: List<Row>): Map<Long, Row> {
        val left = rows.toMutableList()
        val result = mutableMapOf<Long, Row>()
        val rules = listOf<(RecordType, Row) -> Boolean>(
            { type, row -> row.typeId == type.id && isSameName(type.name, row.name) },
            { type, row -> isSameName(type.name, row.name) },
            { type, row -> row.typeId == type.id },
        )
        rules.forEach { rule ->
            types.filter { it.id !in result }.sortedBy { it.hidden }.forEach { type ->
                val row = left.firstOrNull { rule(type, it) } ?: return@forEach
                left -= row
                result[type.id] = row
            }
        }
        return result
    }

    // Same emoji can be written with or without an invisible variation selector.
    private fun isSameName(first: String, second: String): Boolean {
        fun String.clean() = replace("\uFE0F", "").trim()
        return first.clean().equals(second.clean(), ignoreCase = true)
    }

    private fun getProperties(type: RecordType, schema: NotionSchema): JsonObject = json(
        schema.activityTitle to json("title" to listOf(json("text" to json("content" to type.name)))),
        NotionSchema.ACTIVITY_ID to json("number" to type.id),
        NotionSchema.ACTIVITY_ARCHIVED to json("checkbox" to type.hidden),
    )

    private fun map(page: JsonObject, schema: NotionSchema): Row? {
        val properties = page.obj("properties") ?: return null
        return Row(
            pageId = page.string("id") ?: return null,
            name = NotionTaskPage.getText(properties.obj(schema.activityTitle), "title"),
            typeId = properties.obj(NotionSchema.ACTIVITY_ID)?.number("number")?.toLong(),
            isArchived = properties.obj(NotionSchema.ACTIVITY_ARCHIVED)?.boolean("checkbox") ?: false,
        )
    }

    private data class Row(
        val pageId: String,
        val name: String,
        val typeId: Long?,
        val isArchived: Boolean,
    )

    companion object {
        private val VALID_MS = TimeUnit.HOURS.toMillis(1)
    }
}
