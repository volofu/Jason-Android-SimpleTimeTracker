package com.example.util.simpletimetracker.domain.task.interactor

/**
 * Connection with an external task app. Tasks work without it too.
 */
interface TaskSyncInteractor {

    suspend fun getState(): State

    /**
     * Checks access and remembers it. Returns error text or null.
     */
    suspend fun connect(token: String, address: String): String?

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

    /**
     * Data of the app was cleared or replaced, next sync compares everything.
     */
    suspend fun onDataReplaced()

    data class State(
        val isConnected: Boolean,
        val serverName: String,
        val address: String,
        // 0 - never.
        val lastSyncMs: Long,
        // Empty if last sync was successful.
        val lastError: String,
    )
}
