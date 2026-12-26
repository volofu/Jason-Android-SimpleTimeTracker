package com.example.util.simpletimetracker.feature_notion.api

class NotionException(
    val type: Type,
    val details: String = "",
) : Exception("$type $details") {

    enum class Type {
        // No connection, or no answer.
        OFFLINE,
        TOKEN_REJECTED,

        // Does not exist or is not shared with the integration.
        NOT_FOUND,
        WRONG_LINK,
        MISSING_PROPERTIES,

        // Request does not fit the database.
        INVALID_REQUEST,
        OTHER,
    }
}
