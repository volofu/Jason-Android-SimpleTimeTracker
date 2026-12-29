package com.example.util.simpletimetracker.feature_task_sync.api

class TaskSyncException(
    val type: Type,
    val details: String = "",
) : Exception("$type $details") {

    enum class Type {
        OFFLINE,
        TOKEN_REJECTED,
        WRONG_ADDRESS,

        // Something else answers at this address.
        NOT_FOUND,

        // Task app does not know the cursor, everything should be compared again.
        CURSOR_REJECTED,
        WRONG_ANSWER,
        OTHER,
    }
}
