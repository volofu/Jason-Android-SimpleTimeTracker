package com.example.util.simpletimetracker.feature_notion.sync

import com.google.gson.JsonObject
import com.example.util.simpletimetracker.domain.task.model.TaskStatus
import com.example.util.simpletimetracker.feature_notion.api.NotionSchema
import com.example.util.simpletimetracker.feature_notion.api.array
import com.example.util.simpletimetracker.feature_notion.api.boolean
import com.example.util.simpletimetracker.feature_notion.api.number
import com.example.util.simpletimetracker.feature_notion.api.obj
import com.example.util.simpletimetracker.feature_notion.api.string
import java.time.Instant

data class NotionTaskPage(
    val id: String,
    val title: String,
    val estimateMinutes: Double?,
    val activityPageId: String?,
    val isDone: Boolean,
    val lastEditedMs: Long,
    val status: TaskStatus?,
    val request: Request?,
) {

    enum class Request { START, STOP }

    companion object {
        val statusNames: Map<TaskStatus, String> = mapOf(
            TaskStatus.RUNNING to "Running",
            TaskStatus.PAUSED to "Paused",
            TaskStatus.STOPPED to "Stopped",
            TaskStatus.NEEDS_ESTIMATE to "Needs estimate",
        )

        fun fromJson(page: JsonObject, schema: NotionSchema): NotionTaskPage? {
            val properties = page.obj("properties") ?: return null
            val estimate = schema.estimate?.let(properties::obj)
            val done = schema.done?.let(properties::obj)
            val status = properties.obj(NotionSchema.TASK_STATUS)?.obj("select")?.string("name")
            return NotionTaskPage(
                id = page.string("id") ?: return null,
                title = getText(properties.obj(schema.taskTitle), "title"),
                estimateMinutes = estimate?.number("number") ?: estimate?.obj("formula")?.number("number"),
                activityPageId = properties.obj(NotionSchema.TASK_ACTIVITY)
                    ?.array("relation")?.firstOrNull()?.string("id"),
                isDone = if (schema.isDoneCheckbox) {
                    done?.boolean("checkbox") ?: false
                } else {
                    done?.obj("status")?.string("name") in schema.doneValues
                },
                lastEditedMs = page.string("last_edited_time")
                    ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                    ?: 0L,
                status = statusNames.entries.firstOrNull { it.value == status }?.key,
                request = when (properties.obj(NotionSchema.TASK_REQUEST)?.obj("select")?.string("name")) {
                    "Start" -> Request.START
                    "Stop" -> Request.STOP
                    else -> null
                },
            )
        }

        fun getText(property: JsonObject?, type: String): String {
            return property?.array(type).orEmpty()
                .joinToString(separator = "") { it.string("plain_text").orEmpty() }
        }
    }
}
