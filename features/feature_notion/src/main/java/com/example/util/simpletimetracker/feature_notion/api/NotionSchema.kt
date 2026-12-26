package com.example.util.simpletimetracker.feature_notion.api

import com.google.gson.JsonObject

/**
 * Where everything is: ids of the databases and names of the properties that are not fixed.
 */
data class NotionSchema(
    val tasksName: String,
    val tasksId: String,
    val activitiesId: String,
    val sessionsId: String,
    val taskTitle: String,
    val activityTitle: String,
    val sessionTitle: String,
    // Null - there is no such property.
    val estimate: String?,
    val done: String?,
    val isDoneCheckbox: Boolean,
    // Values of a status that mean that the task is done.
    val doneValues: List<String>,
) {

    fun toJson(): JsonObject = json(
        "tasksName" to tasksName,
        "tasksId" to tasksId,
        "activitiesId" to activitiesId,
        "sessionsId" to sessionsId,
        "taskTitle" to taskTitle,
        "activityTitle" to activityTitle,
        "sessionTitle" to sessionTitle,
        "estimate" to estimate,
        "done" to done,
        "isDoneCheckbox" to isDoneCheckbox,
        "doneValues" to doneValues,
    )

    companion object {
        const val TASK_ACTIVITY = "STT Activity"
        const val TASK_REQUEST = "Timer request"
        const val TASK_STATUS = "Timer status"
        const val TASK_SESSIONS = "Sessions"

        const val ACTIVITY_ID = "STT id"
        const val ACTIVITY_ARCHIVED = "Archived"

        const val SESSION_TASK = "Task"
        const val SESSION_ACTIVITY = "Activity"
        const val SESSION_START = "Start"
        const val SESSION_END = "End"
        const val SESSION_MINUTES = "Minutes"
        const val SESSION_POMODOROS = "Pomodoros"
        const val SESSION_ID = "STT id"

        fun fromJson(data: JsonObject): NotionSchema? {
            return NotionSchema(
                tasksName = data.string("tasksName").orEmpty(),
                tasksId = data.string("tasksId") ?: return null,
                activitiesId = data.string("activitiesId") ?: return null,
                sessionsId = data.string("sessionsId") ?: return null,
                taskTitle = data.string("taskTitle") ?: return null,
                activityTitle = data.string("activityTitle") ?: return null,
                sessionTitle = data.string("sessionTitle") ?: return null,
                estimate = data.string("estimate"),
                done = data.string("done"),
                isDoneCheckbox = data.boolean("isDoneCheckbox"),
                doneValues = data.getAsJsonArray("doneValues")?.map { it.asString }.orEmpty(),
            )
        }
    }
}
