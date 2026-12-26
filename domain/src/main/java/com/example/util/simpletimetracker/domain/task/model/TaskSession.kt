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
    // Null - not created in the external database yet.
    val pageId: String?,
    val isDirty: Boolean,
    // It was tried to create the page, but the result is unknown.
    val isCreateAttempted: Boolean = false,
)
