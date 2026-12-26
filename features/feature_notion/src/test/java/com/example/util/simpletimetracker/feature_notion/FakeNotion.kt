package com.example.util.simpletimetracker.feature_notion

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.example.util.simpletimetracker.feature_notion.api.array
import com.example.util.simpletimetracker.feature_notion.api.json
import com.example.util.simpletimetracker.feature_notion.api.obj
import com.example.util.simpletimetracker.feature_notion.api.string
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Behaves like Notion: knows its properties, rounds edit time and rejects what does not fit.
 */
class FakeNotion(private val now: () -> Long) : Dispatcher() {

    val server = MockWebServer().also { it.dispatcher = this }
    val url: String get() = server.url("/").toString().trimEnd('/')

    val pages = linkedMapOf<String, Page>()
    val writes = mutableListOf<String>()
    var requests = 0

    // Answers instead of the usual ones, for method and path.
    val failures = mutableListOf<Pair<String, MockResponse>>()

    // Page is created, but the answer is lost.
    var isNextCreateLost = false

    private val schemas = mutableMapOf(
        TASKS to linkedMapOf(
            "Task name" to json("type" to "title"),
            "Estimate (Mins.)" to json("type" to "number"),
            "Status" to json(
                "type" to "status",
                "status" to json(
                    "options" to listOf("Not started", "Doing", "Done", "Canceled")
                        .map { json("id" to "id-$it", "name" to it) },
                    "groups" to listOf(
                        json("name" to "To-do", "option_ids" to listOf("id-Not started")),
                        json("name" to "Complete", "option_ids" to listOf("id-Done", "id-Canceled")),
                    ),
                ),
            ),
            "STT Activity" to json("type" to "relation", "relation" to json("data_source_id" to ACTIVITIES)),
            "Timer request" to json("type" to "select"),
            "Timer status" to json("type" to "select"),
            "Sessions" to json("type" to "relation", "relation" to json("data_source_id" to SESSIONS)),
        ),
        ACTIVITIES to linkedMapOf(
            "Name" to json("type" to "title"),
            "STT id" to json("type" to "number"),
            "Archived" to json("type" to "checkbox"),
        ),
        SESSIONS to linkedMapOf(
            "Name" to json("type" to "title"),
            "Task" to json("type" to "relation"),
            "Activity" to json("type" to "relation"),
            "Start" to json("type" to "date"),
            "End" to json("type" to "date"),
            "Minutes" to json("type" to "number"),
            "Pomodoros" to json("type" to "number"),
            "STT id" to json("type" to "rich_text"),
        ),
    )

    fun removeProperty(source: String, name: String) {
        schemas.getValue(source).remove(name)
    }

    fun add(source: String, properties: JsonObject, editedMs: Long = now()): Page {
        val id = "page-${pages.size + 1}"
        return Page(id, source, JsonObject(), editedMs).also {
            pages[id] = it
            write(it, properties)
        }
    }

    fun addTask(
        title: String,
        estimate: Int? = null,
        status: String = "Not started",
        request: String? = null,
        editedMs: Long = now(),
    ): Page = add(
        TASKS,
        json(
            "Task name" to json("title" to listOf(json("text" to json("content" to title)))),
            "Estimate (Mins.)" to json("number" to estimate),
            "Status" to json("status" to json("name" to status)),
            "Timer request" to json("select" to request?.let { json("name" to it) }),
        ),
        editedMs,
    )

    fun edit(page: Page, vararg properties: Pair<String, JsonObject>) {
        write(page, json(*properties))
        page.editedMs = now()
    }

    fun get(source: String): List<Page> = pages.values.filter { it.source == source && !it.isInTrash }

    override fun dispatch(request: RecordedRequest): MockResponse {
        requests++
        val path = request.path.orEmpty().removePrefix("/v1/")
        val key = "${request.method} $path"
        if (request.getHeader("Authorization") != "Bearer $TOKEN") return error(401, "API token is invalid.")
        if (request.getHeader("Notion-Version").isNullOrEmpty()) return error(400, "Version")
        failures.firstOrNull { key.startsWith(it.first) }?.let {
            failures -= it
            return it.second
        }
        val body = request.body.readUtf8().takeIf { it.isNotEmpty() }
            ?.let { JsonParser.parseString(it).asJsonObject }
        val parts = path.split("/")
        return when {
            parts[0] == "databases" && parts[1] == DATABASE_ID ->
                ok(json("data_sources" to listOf(json("id" to TASKS, "name" to "Todo"))))
            parts[0] == "data_sources" && parts.size == 2 && parts[1] in schemas -> ok(getSource(parts[1]))
            parts[0] == "data_sources" && parts.getOrNull(2) == "query" -> query(parts[1], body!!)
            parts[0] == "pages" && request.method == "POST" -> create(body!!)
            parts[0] == "pages" && request.method == "PATCH" -> update(parts[1], body!!)
            else -> error(404, "Could not find object")
        }
    }

    private fun getSource(id: String): JsonObject {
        val properties = JsonObject()
        schemas.getValue(id).forEach { (name, value) -> properties.add(name, value) }
        return json("id" to id, "title" to listOf(json("plain_text" to id)), "properties" to properties)
    }

    private fun query(source: String, body: JsonObject): MockResponse {
        val filter = body.obj("filter")
        val found = get(source).filter { filter == null || isMatching(it, filter) }.sortedByDescending { it.roundedMs }
        val start = body.string("start_cursor")?.toInt() ?: 0
        val size = body.get("page_size").asInt
        val end = minOf(start + size, found.size)
        return ok(
            json(
                "results" to found.subList(start, end).map(::toJson),
                "has_more" to (end < found.size),
                "next_cursor" to end.toString().takeIf { end < found.size },
            ),
        )
    }

    private fun isMatching(page: Page, filter: JsonObject): Boolean {
        if (filter.has("and")) return filter.array("and").all { isMatching(page, it) }
        if (filter.string("timestamp") != null) {
            val from = Instant.parse(filter.obj("last_edited_time")!!.string("on_or_after")).toEpochMilli()
            return page.roundedMs >= from
        }
        val property = page.properties.obj(filter.string("property")!!)
        filter.obj("status")?.let {
            return property?.obj("status")?.string("name") != it.string("does_not_equal")
        }
        listOf("title", "rich_text").forEach { type ->
            filter.obj(type)?.let { return page.getText(filter.string("property")!!) == it.string("equals") }
        }
        error("Unknown filter $filter")
    }

    private fun create(body: JsonObject): MockResponse {
        val source = body.obj("parent")!!.string("data_source_id")!!
        val problem = findProblem(source, body.obj("properties")!!)
        if (problem != null) return error(400, problem)
        val page = add(source, body.obj("properties")!!)
        writes += "create $source"
        if (isNextCreateLost) {
            isNextCreateLost = false
            return error(502, "Lost")
        }
        return ok(toJson(page))
    }

    private fun update(id: String, body: JsonObject): MockResponse {
        val page = pages[id]?.takeIf { !it.isInTrash } ?: return error(404, "Could not find page")
        if (body.has("in_trash")) {
            page.isInTrash = body.get("in_trash").asBoolean
            writes += "trash ${page.source}"
            return ok(toJson(page))
        }
        val properties = body.obj("properties")!!
        val problem = findProblem(page.source, properties)
        if (problem != null) return error(400, problem)
        write(page, properties)
        page.editedMs = now()
        writes += "update ${page.source} ${properties.keySet().joinToString()}"
        return ok(toJson(page))
    }

    private fun findProblem(source: String, properties: JsonObject): String? {
        properties.entrySet().forEach { (name, value) ->
            val type = schemas.getValue(source)[name]?.string("type") ?: return "$name is not a property that exists."
            if (!value.asJsonObject.has(type)) return "$name is expected to be $type."
            value.asJsonObject.array("relation").forEach {
                if (it.string("id") !in pages) return "Could not find page $it"
            }
        }
        return null
    }

    private fun write(page: Page, properties: JsonObject) {
        properties.entrySet().forEach { (name, value) ->
            val data = value.asJsonObject.deepCopy()
            // Text is written and read in different ways.
            listOf("title", "rich_text").forEach { type ->
                (data.get(type) as? JsonArray)?.forEach {
                    it.asJsonObject.addProperty("plain_text", it.asJsonObject.obj("text")!!.string("content"))
                }
            }
            page.properties.add(name, data)
        }
    }

    private fun toJson(page: Page): JsonObject = json(
        "id" to page.id,
        "last_edited_time" to Instant.ofEpochMilli(page.roundedMs).toString(),
        "properties" to page.properties,
    )

    private fun ok(body: JsonObject) = MockResponse().setBody(body.toString())

    private fun error(code: Int, message: String) =
        MockResponse().setResponseCode(code).setBody(json("message" to message).toString())

    class Page(
        val id: String,
        val source: String,
        val properties: JsonObject,
        var editedMs: Long,
        var isInTrash: Boolean = false,
    ) {
        val roundedMs: Long
            get() = Instant.ofEpochMilli(editedMs).truncatedTo(ChronoUnit.MINUTES).toEpochMilli()

        fun getText(name: String): String = properties.obj(name)
            ?.let { it.array("title") + it.array("rich_text") }.orEmpty()
            .joinToString(separator = "") { it.string("plain_text").orEmpty() }

        fun getSelect(name: String): String? = properties.obj(name)?.obj("select")?.string("name")

        fun getNumber(name: String): Double? =
            properties.obj(name)?.get("number")?.takeIf { !it.isJsonNull }?.asDouble

        fun getRelation(name: String): List<String?> =
            properties.obj(name)?.array("relation").orEmpty().map { it.string("id") }
    }

    companion object {
        const val TOKEN = "test-token"
        const val DATABASE_ID = "0123456789abcdef0123456789abcdef"
        const val LINK = "https://www.notion.so/team/Todo-List-0123456789abcdef0123456789abcdef?v=ffffffffffffffffffffffffffffffff"
        const val TASKS = "tasks"
        const val ACTIVITIES = "activities"
        const val SESSIONS = "sessions"
    }
}
