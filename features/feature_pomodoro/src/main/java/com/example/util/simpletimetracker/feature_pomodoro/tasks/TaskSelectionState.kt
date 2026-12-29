package com.example.util.simpletimetracker.feature_pomodoro.tasks

data class TaskSelectionState(
    val items: List<Item>,
    // Empty - not visible.
    val createButton: String,
    val doneButton: String,
) {

    data class Item(
        val taskId: String,
        val title: String,
        val details: String,
        val isDone: Boolean,
    )
}
