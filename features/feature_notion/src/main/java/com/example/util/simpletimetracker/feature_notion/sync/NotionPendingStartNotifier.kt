package com.example.util.simpletimetracker.feature_notion.sync

/**
 * Task can't be started until the user tells what the delay was spent on.
 */
interface NotionPendingStartNotifier {
    fun show(taskTitle: String)
}
