package com.example.util.simpletimetracker.feature_task_sync

import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.example.util.simpletimetracker.feature_task_sync.api.array
import com.example.util.simpletimetracker.feature_task_sync.api.json
import com.example.util.simpletimetracker.feature_task_sync.api.string
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.time.Instant

/**
 * Server from dev_files/task_sync_api.md.
 */
class FakeTaskApp(private val now: () -> Long) : Dispatcher() {

    val server = MockWebServer().also { it.dispatcher = this }
    val url: String get() = server.url("/").toString().trimEnd('/')

    val tasks = linkedMapOf<String, JsonObject>()
    val sessions = linkedMapOf<String, JsonObject>()
    val commands = mutableListOf<JsonObject>()
    val results = mutableMapOf<String, String>()
    val requests = mutableListOf<JsonObject>()

    // Answers instead of the usual ones, null - request is processed, but the answer is lost.
    val failures = mutableListOf<MockResponse?>()
    var change: (JsonObject) -> Unit = {}
    var onRequest: () -> Unit = {}

    private val versions = mutableMapOf<String, Int>()
    private var version = 0
    private var storeId = "a"

    fun put(
        id: String,
        title: String = id,
        estimate: Any? = null,
        activityId: Long? = null,
        done: Boolean = false,
        deleted: Boolean = false,
        editedMs: Long = now(),
    ) {
        save(
            json(
                "id" to id,
                "title" to title,
                "estimateMinutes" to estimate,
                "activityId" to activityId,
                "done" to done,
                "deleted" to deleted,
                "editedAt" to Instant.ofEpochMilli(editedMs).toString(),
            ),
        )
    }

    fun command(id: String, type: String, taskId: String, createdMs: Long = now()) {
        commands += json(
            "id" to id,
            "type" to type,
            "taskId" to taskId,
            "createdAt" to Instant.ofEpochMilli(createdMs).toString(),
        )
    }

    fun loseData() {
        storeId += "a"
        version = 0
        tasks.clear()
        sessions.clear()
    }

    private fun save(task: JsonObject) {
        val id = task.string("id")!!
        tasks[id] = task
        versions[id] = ++version
    }

    override fun dispatch(request: RecordedRequest): MockResponse = synchronized(this) {
        if (request.getHeader("Authorization") != "Bearer $TOKEN") return error(401, "Wrong token")
        if (request.path == "/stt/v1/info") return answer(json("name" to "Test", "apiVersion" to 1))
        if (request.path != "/stt/v1/sync") return error(404, "Not found")
        val isLost = failures.isNotEmpty() && failures.first() == null
        if (failures.isNotEmpty()) failures.removeAt(0)?.let { return it }

        val body = JsonParser.parseString(request.body.readUtf8()).asJsonObject
        requests += body
        val cursor = body.string("cursor")
        if (cursor != null && cursor.substringBefore(":") != storeId) return error(410, "Unknown cursor")
        val since = cursor?.substringAfter(":")?.toInt() ?: 0

        body.array("tasks").forEach { task ->
            val saved = tasks[task.string("id")]
            val isOlder = saved != null && getEdited(task) < getEdited(saved)
            // Is returned again, as something that the phone does not know.
            if (isOlder) save(saved!!) else if (task != saved) save(task)
        }
        body.array("sessions").forEach {
            val id = it.string("id")!!
            if (it.get("deleted").asBoolean) sessions.remove(id) else sessions[id] = it
        }
        body.array("commandResults").forEach { results[it.string("id")!!] = it.string("result")!! }
        onRequest()

        val changed = tasks.filterKeys { versions.getValue(it) > since }.values.toList()
        val answer = json(
            "cursor" to "$storeId:$version",
            "now" to Instant.ofEpochMilli(now()).toString(),
            "tasks" to changed,
            "commands" to commands.filter { it.string("id") !in results },
        ).also(change)
        return if (isLost) error(500, "Lost") else answer(answer)
    }

    private fun getEdited(task: JsonObject) = Instant.parse(task.string("editedAt"))

    private fun answer(body: JsonObject) = MockResponse().setBody(body.toString())

    companion object {
        const val TOKEN = "token"

        fun error(code: Int, text: String): MockResponse {
            return MockResponse().setResponseCode(code).setBody(json("error" to text).toString())
        }

        fun JsonObject.isNull(name: String) = get(name) is JsonNull
    }
}
