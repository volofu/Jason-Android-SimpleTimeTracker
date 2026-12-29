package com.example.util.simpletimetracker.feature_task_sync.api

import com.google.gson.JsonNull
import com.google.gson.JsonObject
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * Is checked before anything is saved, so a mistake in the task app is visible and does not break the data here.
 */
data class TaskSyncAnswer(
    val cursor: String,
    val nowMs: Long?,
    val tasks: List<RemoteTask>,
    val commands: List<Command>,
    val hasMore: Boolean,
) {

    data class RemoteTask(
        val id: String,
        val title: String,
        val estimateMinutes: Double?,
        val activityId: Long,
        val isDone: Boolean,
        val isDeleted: Boolean,
        val editedMs: Long,
    )

    data class Command(
        val id: String,
        val type: String,
        val taskId: String,
        val createdMs: Long,
    )

    companion object {

        fun fromJson(json: JsonObject): TaskSyncAnswer = TaskSyncAnswer(
            cursor = json.required("cursor", "cursor"),
            nowMs = json.string("now")?.let { parseTime(it, "now") },
            tasks = json.list("tasks").mapIndexed { index, item -> mapTask(item, "tasks[$index]") },
            commands = json.list("commands").mapIndexed { index, item -> mapCommand(item, "commands[$index]") },
            hasMore = json.boolean("hasMore"),
        )

        private fun mapTask(json: JsonObject, path: String): RemoteTask {
            val isDeleted = json.boolean("deleted")
            return RemoteTask(
                id = json.required("id", "$path.id"),
                title = if (isDeleted) "" else json.required("title", "$path.title"),
                estimateMinutes = json.optionalNumber("estimateMinutes", "$path.estimateMinutes")?.takeIf { it > 0 },
                activityId = json.optionalNumber("activityId", "$path.activityId")?.toLong() ?: 0L,
                isDone = json.boolean("done"),
                isDeleted = isDeleted,
                editedMs = parseTime(json.required("editedAt", "$path.editedAt"), "$path.editedAt"),
            )
        }

        private fun mapCommand(json: JsonObject, path: String): Command {
            return Command(
                id = json.required("id", "$path.id"),
                type = json.required("type", "$path.type"),
                taskId = json.required("taskId", "$path.taskId"),
                createdMs = parseTime(json.required("createdAt", "$path.createdAt"), "$path.createdAt"),
            )
        }

        private fun JsonObject.list(name: String): List<JsonObject> {
            val value = get(name) ?: return emptyList()
            if (!value.isJsonArray || value.asJsonArray.any { !it.isJsonObject }) {
                throw wrong("$name should be a list of objects")
            }
            return array(name)
        }

        private fun JsonObject.required(name: String, path: String): String {
            return string(name)?.takeIf { it.isNotBlank() } ?: throw wrong("$path should be a text")
        }

        private fun JsonObject.optionalNumber(name: String, path: String): Double? {
            val value = get(name) ?: return null
            if (value is JsonNull) return null
            return number(name) ?: throw wrong("$path should be a number or null")
        }

        private fun parseTime(text: String, path: String): Long {
            return try {
                OffsetDateTime.parse(text).toInstant().toEpochMilli()
            } catch (e: DateTimeParseException) {
                throw wrong("$path should be a time like 2026-01-31T09:30:00Z")
            }
        }

        private fun wrong(details: String) = TaskSyncException(TaskSyncException.Type.WRONG_ANSWER, details)
    }
}
