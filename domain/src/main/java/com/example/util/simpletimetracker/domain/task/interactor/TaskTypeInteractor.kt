package com.example.util.simpletimetracker.domain.task.interactor

import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.domain.task.model.Task
import javax.inject.Inject

/**
 * Activity of a task: chosen for this task, otherwise depends on how long the task is.
 */
class TaskTypeInteractor @Inject constructor(
    private val prefsInteractor: PrefsInteractor,
    private val recordTypeInteractor: RecordTypeInteractor,
) {

    /**
     * Null if there is no estimate or no activity for it.
     */
    suspend fun getType(task: Task): RecordType? {
        return getType(task, recordTypeInteractor.getAll())
    }

    suspend fun getType(task: Task, types: List<RecordType>): RecordType? {
        val available = types.filter { !it.hidden }
        available.firstOrNull { it.id == task.typeId }?.let { return it }
        val estimate = task.estimateMinutes ?: return null
        return if (estimate > LONG_TASK_MINUTES) getLongTaskType(available) else getShortTaskType(available)
    }

    suspend fun getLongTaskType(types: List<RecordType>): RecordType? {
        return find(types, prefsInteractor.getTaskLongTypeId(), LONG_TASK_TYPE_NAME)
    }

    suspend fun getShortTaskType(types: List<RecordType>): RecordType? {
        return find(types, prefsInteractor.getTaskShortTypeId(), SHORT_TASK_TYPE_NAME)
    }

    // Emoji in the name can be typed in different ways, so only the ending is compared.
    private fun find(types: List<RecordType>, id: Long, defaultName: String): RecordType? {
        return types.firstOrNull { it.id == id }
            ?: types.firstOrNull { !it.hidden && it.name.trim().endsWith(defaultName, ignoreCase = true) }
    }

    companion object {
        const val LONG_TASK_MINUTES = 25
        private const val LONG_TASK_TYPE_NAME = "Desk Time: Rocks"
        private const val SHORT_TASK_TYPE_NAME = "Desk Time: Pebbles"
    }
}
