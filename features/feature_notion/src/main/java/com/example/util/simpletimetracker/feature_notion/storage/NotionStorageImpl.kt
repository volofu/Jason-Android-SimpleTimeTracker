package com.example.util.simpletimetracker.feature_notion.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.example.util.simpletimetracker.feature_notion.api.NotionSchema
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotionStorageImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val tokenCipher: NotionTokenCipher,
) : NotionStorage {

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override val isConnected: Boolean
        get() = prefs.contains(KEY_TOKEN) && prefs.contains(KEY_SCHEMA)

    override var token: String?
        get() = prefs.getString(KEY_TOKEN, null)?.let(tokenCipher::decrypt)
        set(value) = prefs.edit { putString(KEY_TOKEN, value?.let(tokenCipher::encrypt)) }

    override var databaseLink: String
        get() = prefs.getString(KEY_LINK, null).orEmpty()
        set(value) = prefs.edit { putString(KEY_LINK, value) }

    override var schema: NotionSchema?
        get() = getJson(KEY_SCHEMA)?.let(NotionSchema::fromJson)
        set(value) = prefs.edit { putString(KEY_SCHEMA, value?.toJson()?.toString()) }

    override var cursorMs: Long
        get() = prefs.getLong(KEY_CURSOR, 0)
        set(value) = prefs.edit { putLong(KEY_CURSOR, value) }

    override var lastFullSyncMs: Long
        get() = prefs.getLong(KEY_LAST_FULL_SYNC, 0)
        set(value) = prefs.edit { putLong(KEY_LAST_FULL_SYNC, value) }

    override var lastSyncMs: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0)
        set(value) = prefs.edit { putLong(KEY_LAST_SYNC, value) }

    override var lastError: String
        get() = prefs.getString(KEY_LAST_ERROR, null).orEmpty()
        set(value) = prefs.edit { putString(KEY_LAST_ERROR, value) }

    override var activities: Map<String, Long>
        get() = getJson(KEY_ACTIVITIES)?.entrySet().orEmpty().associate { it.key to it.value.asLong }
        set(value) = prefs.edit {
            val data = JsonObject().apply { value.forEach { (key, id) -> addProperty(key, id) } }
            putString(KEY_ACTIVITIES, data.toString())
        }

    override var activitiesHash: Int
        get() = prefs.getInt(KEY_ACTIVITIES_HASH, 0)
        set(value) = prefs.edit { putInt(KEY_ACTIVITIES_HASH, value) }

    override var activitiesSyncMs: Long
        get() = prefs.getLong(KEY_ACTIVITIES_SYNC, 0)
        set(value) = prefs.edit { putLong(KEY_ACTIVITIES_SYNC, value) }

    override fun disconnect() {
        prefs.edit { remove(KEY_TOKEN) }
        resetProgress()
    }

    override fun resetProgress() = prefs.edit {
        listOf(
            KEY_CURSOR,
            KEY_LAST_FULL_SYNC,
            KEY_LAST_SYNC,
            KEY_LAST_ERROR,
            KEY_ACTIVITIES,
            KEY_ACTIVITIES_HASH,
            KEY_ACTIVITIES_SYNC,
        ).forEach(::remove)
    }

    private fun getJson(key: String): JsonObject? {
        val text = prefs.getString(key, null) ?: return null
        return runCatching { JsonParser.parseString(text) as? JsonObject }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "notion_sync"
        private const val KEY_TOKEN = "token"
        private const val KEY_LINK = "link"
        private const val KEY_SCHEMA = "schema"
        private const val KEY_CURSOR = "cursor"
        private const val KEY_LAST_FULL_SYNC = "lastFullSync"
        private const val KEY_LAST_SYNC = "lastSync"
        private const val KEY_LAST_ERROR = "lastError"
        private const val KEY_ACTIVITIES = "activities"
        private const val KEY_ACTIVITIES_HASH = "activitiesHash"
        private const val KEY_ACTIVITIES_SYNC = "activitiesSync"
    }
}
