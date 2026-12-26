package com.example.util.simpletimetracker.domain.task.interactor

/**
 * Connection with the external task database.
 */
interface TaskSyncInteractor {

    suspend fun getState(): State

    /**
     * Checks access and remembers it. Returns error text or null.
     */
    suspend fun connect(token: String, databaseLink: String): String?

    suspend fun disconnect()

    /**
     * Syncs right now. Returns error text or null.
     */
    suspend fun sync(): String?

    /**
     * Quick check for changes, for when the app is opened. Does nothing if not connected or already syncing.
     */
    suspend fun pull()

    /**
     * Syncs in the background, does nothing if not connected.
     */
    fun requestSync()

    data class State(
        val isConnected: Boolean,
        val databaseName: String,
        val databaseLink: String,
        // 0 - never.
        val lastSyncMs: Long,
        // Empty if last sync was successful.
        val lastError: String,
    )
}
