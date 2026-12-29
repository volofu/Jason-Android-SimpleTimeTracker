package com.example.util.simpletimetracker.feature_task_sync.sync

/**
 * Task can't be started until the user tells what the delay was spent on.
 */
interface TaskPendingStartNotifier {
    fun show(taskTitle: String)
}
