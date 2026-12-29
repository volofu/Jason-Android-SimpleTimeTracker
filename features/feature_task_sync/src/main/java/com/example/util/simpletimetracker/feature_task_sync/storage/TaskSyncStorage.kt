package com.example.util.simpletimetracker.feature_task_sync.storage

/**
 * State of the connection. It belongs to this device and is not a part of a backup.
 */
interface TaskSyncStorage {
    // Fast, does not check if token can be read.
    val isConnected: Boolean

    // Null if not connected or can't be read.
    var token: String?
    var address: String
    var serverName: String

    // Position in the changes of the task app, null - from the beginning.
    var cursor: String?
    var lastSyncMs: Long
    var lastError: String

    // Activities that were last sent.
    var activitiesHash: Int

    // Commands that were already executed, oldest first.
    var commands: List<HandledCommand>

    /**
     * Forgets the token, but not the address.
     */
    fun disconnect()

    /**
     * Next sync starts from the beginning. Commands are kept to not execute them twice.
     */
    fun resetProgress()

    data class HandledCommand(
        val id: String,
        val result: String,
        val isSent: Boolean,
    )
}
