package com.example.util.simpletimetracker.feature_pomodoro.notion

data class NotionSettingsState(
    val isConnected: Boolean,
    val isInProgress: Boolean,
    val status: String,
    // Empty - not visible.
    val error: String,
    val databaseLink: String,
)
