package com.example.util.simpletimetracker.feature_task_sync.api

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Protocol is described in dev_files/task_sync_api.md. All requests throw [TaskSyncException].
 */
class TaskSyncClient(
    private val address: String,
    private val token: String,
    private val httpClient: OkHttpClient,
) {

    // Null values matter, they clear a field.
    private val gson = GsonBuilder().serializeNulls().create()

    suspend fun getInfo(): JsonObject = execute("info", null)

    suspend fun sync(body: JsonObject): JsonObject = execute("sync", body)

    private suspend fun execute(path: String, body: JsonObject?): JsonObject = withContext(Dispatchers.IO) {
        val request = try {
            Request.Builder()
                .url("$address/stt/v1/$path")
                .header("Authorization", "Bearer $token")
                .apply { if (body != null) post(gson.toJson(body).toRequestBody(JSON_MEDIA_TYPE)) }
                .build()
        } catch (e: IllegalArgumentException) {
            // Not the characters that can be sent.
            throw TaskSyncException(TaskSyncException.Type.TOKEN_REJECTED)
        }

        var attempt = 0
        while (true) {
            val waitMs = try {
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) return@withContext parse(response)
                    if (response.code !in RETRY_CODES || attempt >= MAX_RETRIES) throw mapError(response)
                    getRetryDelay(response)
                }
            } catch (e: IOException) {
                throw TaskSyncException(TaskSyncException.Type.OFFLINE)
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
        } ?: throw TaskSyncException(TaskSyncException.Type.WRONG_ANSWER, "not a JSON object")
    }

    private fun mapError(response: Response): TaskSyncException {
        val message = runCatching { parse(response).string("error") }.getOrNull().orEmpty()
        val type = when (response.code) {
            401, 403 -> TaskSyncException.Type.TOKEN_REJECTED
            404, 405 -> TaskSyncException.Type.NOT_FOUND
            410 -> TaskSyncException.Type.CURSOR_REJECTED
            else -> TaskSyncException.Type.OTHER
        }
        return TaskSyncException(type, "${response.code} $message".trim())
    }

    private fun getRetryDelay(response: Response): Long {
        val seconds = response.header("Retry-After")?.toLongOrNull() ?: DEFAULT_RETRY_SECONDS
        return TimeUnit.SECONDS.toMillis(seconds.coerceIn(0, MAX_RETRY_SECONDS))
    }

    companion object {
        private const val MAX_RETRIES = 2
        private const val DEFAULT_RETRY_SECONDS = 1L
        private const val MAX_RETRY_SECONDS = 30L

        // Too many requests and overloaded, request was not processed.
        private val RETRY_CODES = listOf(429, 503)
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
        private val localAddressRegex =
            Regex("""localhost|(127|10)(\.\d{1,3}){3}|192\.168(\.\d{1,3}){2}|172\.(1[6-9]|2\d|3[01])(\.\d{1,3}){2}""")

        /**
         * Null if it is not an address, or if token would be sent over the internet without encryption.
         */
        fun parseAddress(text: String): String? {
            val clean = text.trim().trimEnd('/')
            if (clean.isEmpty()) return null
            val url = (if ("://" in clean) clean else "https://$clean").toHttpUrlOrNull() ?: return null
            if (url.query != null || url.fragment != null || url.username.isNotEmpty()) return null
            if (!url.isHttps && !url.host.matches(localAddressRegex)) return null
            return url.toString().trimEnd('/')
        }
    }
}
