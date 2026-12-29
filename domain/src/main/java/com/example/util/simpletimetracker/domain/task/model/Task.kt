package com.example.util.simpletimetracker.domain.task.model

/**
 * A to-do item. Has an activity, activity does not need a task.
 * Can be shared with an external task app, id is the same there.
 */
data class Task(
    val id: String,
    val title: String,
    // Null - no estimate.
    val estimateMinutes: Double?,
    // Activity that was chosen for the task, 0 - depends on the estimate.
    val typeId: Long,
    val isDone: Boolean,
    val lastEditedMs: Long,
    // Has changes that the task app does not know about.
    val isDirty: Boolean,
    // Is removed completely after the task app knows about it.
    val isDeleted: Boolean = false,
)
