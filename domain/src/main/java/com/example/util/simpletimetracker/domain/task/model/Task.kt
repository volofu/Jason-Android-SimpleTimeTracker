package com.example.util.simpletimetracker.domain.task.model

/**
 * A to-do item from an external task database. Has an activity, activity does not need a task.
 */
data class Task(
    // Local id, task can exist before it is created in the external database.
    val id: String,
    // Null - not created there yet.
    val pageId: String?,
    val title: String,
    // Null - no estimate.
    val estimateMinutes: Double?,
    // Activity that was chosen for the task, 0 - depends on the estimate.
    val typeId: Long,
    val isDone: Boolean,
    val lastEditedMs: Long,
    // What was last written to the external database.
    val pushedStatus: TaskStatus?,
    // Has local changes to send.
    val isDirty: Boolean,
    // It was tried to create the page, but the result is unknown.
    val isCreateAttempted: Boolean = false,
)
