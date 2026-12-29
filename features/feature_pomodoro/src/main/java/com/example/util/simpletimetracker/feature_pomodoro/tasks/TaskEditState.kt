package com.example.util.simpletimetracker.feature_pomodoro.tasks

data class TaskEditState(
    // Null - while loading.
    val initial: Initial?,
    val header: String,
    val activity: String,
    val isActivityResetVisible: Boolean,
    // Empty - not visible.
    val sessionsTitle: String,
    val sessions: String,
    val isDeleteVisible: Boolean,
) {

    // Fields that are edited, are set once.
    data class Initial(
        val title: String,
        val estimate: String,
        val isDone: Boolean,
    )
}
