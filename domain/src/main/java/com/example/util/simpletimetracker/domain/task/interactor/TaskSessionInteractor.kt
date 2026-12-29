package com.example.util.simpletimetracker.domain.task.interactor

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class TaskSessionInteractor @Inject constructor(
    private val taskRepo: TaskRepo,
    private val recordInteractor: RecordInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    /**
     * Records can be changed or deleted later.
     */
    suspend fun checkRecords() {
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
        // Many at once is more like data being cleared than a correction, history should stay.
        val isKept = deleted.size > MAX_DELETED
        deleted.forEach { session ->
            taskRepo.saveSession(
                if (isKept) session.copy(recordId = NO_RECORD) else session.copy(isDeleted = true, isDirty = true),
            )
        }
    }

    /**
     * Task id to time that was spent on it, including what is tracked right now.
     */
    suspend fun getDurations(): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        taskRepo.getSessions().forEach {
            result[it.taskId] = (result[it.taskId] ?: 0L) + it.timeEnded - it.timeStarted
        }
        val links = taskRepo.getLinks()
        val now = currentTimestampProvider.get()
        runningRecordInteractor.getAll().forEach { record ->
            val taskId = links[record.id] ?: return@forEach
            result[taskId] = (result[taskId] ?: 0L) + (now - record.timeStarted).coerceAtLeast(0)
        }
        return result
    }

    /**
     * Newest first.
     */
    suspend fun getSessions(taskId: String): List<TaskSession> {
        return taskRepo.getSessions().filter { it.taskId == taskId }.sortedByDescending { it.timeStarted }
    }

    companion object {
        private const val NO_RECORD = 0L

        // Pomodoro cycles are kept a bit longer than that.
        private const val CHECK_DAYS = 30L
        private const val MAX_DELETED = 5
    }
}
