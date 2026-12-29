package com.example.util.simpletimetracker.feature_task_sync.sync

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleLogEntry
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.domain.task.interactor.TaskTypeInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.model.TaskTimer
import com.example.util.simpletimetracker.feature_task_sync.api.json
import com.example.util.simpletimetracker.feature_task_sync.storage.TaskSyncStorage
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.math.roundToLong

class TaskSyncRequestMapper @Inject constructor() {

    fun mapText(value: String?): JsonElement = value?.let(::JsonPrimitive) ?: JsonNull.INSTANCE

    fun mapActivities(types: List<RecordType>, longTypeId: Long?, shortTypeId: Long?): JsonObject = json(
        "activities" to types.map { json("id" to it.id, "name" to it.name, "archived" to it.hidden) },
        "activityRule" to json(
            "minutes" to TaskTypeInteractor.LONG_TASK_MINUTES,
            "overActivityId" to longTypeId,
            "upToActivityId" to shortTypeId,
        ),
    )

    fun mapTasks(tasks: List<Task>): JsonArray = tasks.toJsonArray {
        json(
            "id" to it.id,
            "title" to it.title,
            "estimateMinutes" to it.estimateMinutes,
            "activityId" to it.typeId.takeIf { id -> id != 0L },
            "done" to it.isDone,
            "deleted" to it.isDeleted,
            "editedAt" to mapTime(it.lastEditedMs),
        )
    }

    fun mapSessions(sessions: List<TaskSession>, cycles: List<PomodoroCycleLogEntry>): JsonArray {
        return sessions.toJsonArray { session ->
            val minutes = (session.timeEnded - session.timeStarted).toDouble() / TimeUnit.MINUTES.toMillis(1)
            val pomodoros = cycles.count {
                it.type == PomodoroCycleType.Focus && it.isCompleted &&
                    it.endMs > session.timeStarted && it.endMs <= session.timeEnded + TIME_MARGIN_MS
            }
            json(
                "id" to session.id,
                "taskId" to session.taskId,
                "activityId" to session.typeId,
                "startedAt" to mapTime(session.timeStarted),
                "endedAt" to mapTime(session.timeEnded),
                "minutes" to (minutes * 10).roundToLong() / 10.0,
                "pomodoros" to pomodoros,
                "deleted" to session.isDeleted,
            )
        }
    }

    fun mapTimer(timer: TaskTimer): JsonObject = json(
        "state" to when (timer.state) {
            TaskTimer.State.RUNNING -> "running"
            TaskTimer.State.PAUSED -> "paused"
            TaskTimer.State.STOPPED -> "stopped"
        },
        "taskId" to timer.taskId,
        "activityId" to timer.typeId,
        "startedAt" to timer.timeStarted?.let(::mapTime),
    )

    fun mapResults(commands: List<TaskSyncStorage.HandledCommand>): JsonArray {
        return commands.toJsonArray { json("id" to it.id, "result" to it.result) }
    }

    private fun mapTime(timestamp: Long): String = Instant.ofEpochMilli(timestamp).toString()

    private fun <T> List<T>.toJsonArray(map: (T) -> JsonObject): JsonArray {
        return JsonArray().also { array -> forEach { array.add(map(it)) } }
    }

    companion object {
        private const val TIME_MARGIN_MS = 1000L
    }
}
