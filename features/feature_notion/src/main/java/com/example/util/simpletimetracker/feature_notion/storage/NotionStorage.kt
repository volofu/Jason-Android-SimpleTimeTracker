package com.example.util.simpletimetracker.feature_notion.storage

import com.example.util.simpletimetracker.feature_notion.api.NotionSchema

/**
 * State of the connection. It belongs to this device and is not a part of a backup.
 */
interface NotionStorage {
    // Fast, does not check if token can be read.
    val isConnected: Boolean

    // Null if not connected or can't be read.
    var token: String?
    var databaseLink: String
    var schema: NotionSchema?

    // Last edit that was seen.
    var cursorMs: Long
    var lastFullSyncMs: Long
    var lastSyncMs: Long
    var lastError: String

    // Page id to activity id.
    var activities: Map<String, Long>
    var activitiesHash: Int
    var activitiesSyncMs: Long

    /**
     * Forgets the token, but not the database.
     */
    fun disconnect()

    /**
     * Next sync starts from the beginning.
     */
    fun resetProgress()
}
