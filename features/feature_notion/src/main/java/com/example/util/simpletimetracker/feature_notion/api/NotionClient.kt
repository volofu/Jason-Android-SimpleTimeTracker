package com.example.util.simpletimetracker.feature_notion.api

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Only the requests that are needed, all of them throw [NotionException].
 */
class NotionClient(
    private val token: String,
    private val httpClient: OkHttpClient,
    private val baseUrl: String = BASE_URL,
) {

    // Null values matter, they clear a property.
    private val gson = GsonBuilder().serializeNulls().create()

    suspend fun getDatabase(id: String): JsonObject = execute("GET", "databases/$id")

    suspend fun getDataSource(id: String): JsonObject = execute("GET", "data_sources/$id")

    suspend fun createPage(dataSourceId: String, properties: JsonObject): JsonObject = execute(
        method = "POST",
        path = "pages",
        body = json(
            "parent" to json("type" to "data_source_id", "data_source_id" to dataSourceId),
            "properties" to properties,
        ),
    )

    suspend fun updatePage(id: String, properties: JsonObject): JsonObject =
        execute("PATCH", "pages/$id", json("properties" to properties))

    suspend fun trashPage(id: String): JsonObject =
        execute("PATCH", "pages/$id", json("in_trash" to true))

    suspend fun query(
        dataSourceId: String,
        filter: JsonObject? = null,
        limit: Int = Int.MAX_VALUE,
    ): List<JsonObject> {
        val result = mutableListOf<JsonObject>()
        var cursor: String? = null
        do {
            val body = json(
                "page_size" to PAGE_SIZE,
                "sorts" to listOf(json("timestamp" to "last_edited_time", "direction" to "descending")),
            )
            filter?.let { body.add("filter", it) }
            cursor?.let { body.addProperty("start_cursor", it) }
            val response = execute("POST", "data_sources/$dataSourceId/query", body)
            result += response.array("results")
            cursor = response.string("next_cursor")?.takeIf { response.boolean("has_more") }
        } while (cursor != null && result.size < limit)
        return result
    }

    private suspend fun execute(
        method: String,
        path: String,
        body: JsonObject? = null,
    ): JsonObject = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl/v1/$path")
            .header("Authorization", "Bearer $token")
            .header("Notion-Version", API_VERSION)
            .method(method, body?.let(gson::toJson)?.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        var attempt = 0
        while (true) {
            val waitMs = try {
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) return@withContext parse(response)
                    val canRetry = response.code in RETRY_CODES && attempt < MAX_RETRIES
                    if (!canRetry) throw mapError(response)
                    getRetryDelay(response)
                }
            } catch (e: IOException) {
                throw NotionException(NotionException.Type.OFFLINE)
            }
            attempt++
            delay(waitMs)
        }
        @Suppress("UNREACHABLE_CODE")
        error("Not reachable")
    }

    private fun parse(response: Response): JsonObject {
        val text = response.body?.string().orEmpty()
        return try {
            JsonParser.parseString(text) as? JsonObject
        } catch (e: JsonParseException) {
            null
        } ?: throw NotionException(NotionException.Type.OTHER, "Unexpected answer")
    }

    private fun mapError(response: Response): NotionException {
        val message = runCatching { parse(response).string("message") }.getOrNull().orEmpty()
        val type = when (response.code) {
            401 -> NotionException.Type.TOKEN_REJECTED
            403, 404 -> NotionException.Type.NOT_FOUND
            400 -> NotionException.Type.INVALID_REQUEST
            else -> NotionException.Type.OTHER
        }
        return NotionException(type, message.ifEmpty { response.code.toString() })
    }

    private fun getRetryDelay(response: Response): Long {
        val seconds = response.header("Retry-After")?.toLongOrNull() ?: DEFAULT_RETRY_SECONDS
        return TimeUnit.SECONDS.toMillis(seconds.coerceIn(0, MAX_RETRY_SECONDS))
    }

    companion object {
        private const val BASE_URL = "https://api.notion.com"
        private const val API_VERSION = "2026-03-11"
        private const val PAGE_SIZE = 100
        private const val MAX_RETRIES = 4
        private const val DEFAULT_RETRY_SECONDS = 1L
        private const val MAX_RETRY_SECONDS = 60L

        // Too many requests and overloaded, request was not processed.
        private val RETRY_CODES = listOf(429, 529)
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
