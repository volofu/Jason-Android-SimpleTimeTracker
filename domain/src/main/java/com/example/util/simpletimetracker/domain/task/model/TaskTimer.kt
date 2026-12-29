package com.example.util.simpletimetracker.domain.task.model

/**
 * What is tracked right now.
 */
data class TaskTimer(
    val state: State,
    // Null - activity without a task.
    val taskId: String?,
    // During a pause it is what the pause is spent on. Null - nothing is tracked.
    val typeId: Long?,
    val timeStarted: Long?,
) {

    enum class State {
        RUNNING,

        // Task will be continued after a pause or a break.
        PAUSED,
        STOPPED,
    }
}
