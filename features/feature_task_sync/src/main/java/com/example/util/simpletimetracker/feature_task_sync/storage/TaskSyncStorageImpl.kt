package com.example.util.simpletimetracker.feature_task_sync.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.example.util.simpletimetracker.feature_task_sync.api.json
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TaskSyncStorageImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val tokenCipher: TaskSyncTokenCipher,
) : TaskSyncStorage {

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override val isConnected: Boolean
        get() = prefs.contains(KEY_TOKEN)

    override var token: String?
        get() = prefs.getString(KEY_TOKEN, null)?.let(tokenCipher::decrypt)
        set(value) = prefs.edit { putString(KEY_TOKEN, value?.let(tokenCipher::encrypt)) }

    override var address: String
        get() = prefs.getString(KEY_ADDRESS, null).orEmpty()
        set(value) = prefs.edit { putString(KEY_ADDRESS, value) }

    override var serverName: String
        get() = prefs.getString(KEY_SERVER_NAME, null).orEmpty()
        set(value) = prefs.edit { putString(KEY_SERVER_NAME, value) }

    override var cursor: String?
        get() = prefs.getString(KEY_CURSOR, null)
        set(value) = prefs.edit { putString(KEY_CURSOR, value) }

    override var lastSyncMs: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0)
        set(value) = prefs.edit { putLong(KEY_LAST_SYNC, value) }

    override var lastError: String
        get() = prefs.getString(KEY_LAST_ERROR, null).orEmpty()
        set(value) = prefs.edit { putString(KEY_LAST_ERROR, value) }

    override var activitiesHash: Int
        get() = prefs.getInt(KEY_ACTIVITIES_HASH, 0)
        set(value) = prefs.edit { putInt(KEY_ACTIVITIES_HASH, value) }

    override var commands: List<TaskSyncStorage.HandledCommand>
        get() {
            val text = prefs.getString(KEY_COMMANDS, null) ?: return emptyList()
            return runCatching {
                JsonParser.parseString(text).asJsonArray.map {
                    val item = it.asJsonObject
                    TaskSyncStorage.HandledCommand(
                        id = item.get("id").asString,
                        result = item.get("result").asString,
                        isSent = item.get("isSent").asBoolean,
                    )
                }
            }.getOrDefault(emptyList())
        }
        set(value) {
            val data = JsonArray()
            value.takeLast(MAX_COMMANDS).forEach {
                data.add(json("id" to it.id, "result" to it.result, "isSent" to it.isSent))
            }
            // Should be there even if the app is closed right after.
            prefs.edit(commit = true) { putString(KEY_COMMANDS, data.toString()) }
        }

    override fun disconnect() {
        prefs.edit { remove(KEY_TOKEN) }
        resetProgress()
    }

    override fun resetProgress() = prefs.edit {
        listOf(KEY_CURSOR, KEY_LAST_SYNC, KEY_LAST_ERROR, KEY_ACTIVITIES_HASH).forEach(::remove)
    }

    companion object {
        private const val PREFS_NAME = "task_sync"
        private const val KEY_TOKEN = "token"
        private const val KEY_ADDRESS = "address"
        private const val KEY_SERVER_NAME = "serverName"
        private const val KEY_CURSOR = "cursor"
        private const val KEY_LAST_SYNC = "lastSync"
        private const val KEY_LAST_ERROR = "lastError"
        private const val KEY_ACTIVITIES_HASH = "activitiesHash"
        private const val KEY_COMMANDS = "commands"
        private const val MAX_COMMANDS = 100
    }
}
