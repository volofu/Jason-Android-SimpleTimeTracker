package com.example.util.simpletimetracker.feature_pomodoro.tasks

data class TaskSyncSettingsState(
    val isConnected: Boolean,
    val isInProgress: Boolean,
    val status: String,
    // Empty - not visible.
    val error: String,
    val address: String,
)
