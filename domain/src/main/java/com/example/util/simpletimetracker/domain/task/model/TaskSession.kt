package com.example.util.simpletimetracker.domain.task.model

/**
 * Time that was tracked on a task, always has a record.
 */
data class TaskSession(
    val id: String,
    val taskId: String,
    val recordId: Long,
    val typeId: Long,
    val timeStarted: Long,
    val timeEnded: Long,
    // Has changes that the task app does not know about.
    val isDirty: Boolean,
    // Is removed completely after the task app knows about it.
    val isDeleted: Boolean = false,
)
