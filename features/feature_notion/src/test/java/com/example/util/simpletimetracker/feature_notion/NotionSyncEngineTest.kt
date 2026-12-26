package com.example.util.simpletimetracker.feature_notion

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.color.model.AppColor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroCycleLogInteractor
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleLogEntry
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.model.Record
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.model.TaskStatus
import com.example.util.simpletimetracker.feature_notion.FakeNotion.Companion.ACTIVITIES
import com.example.util.simpletimetracker.feature_notion.FakeNotion.Companion.SESSIONS
import com.example.util.simpletimetracker.feature_notion.FakeNotion.Companion.TASKS
import com.example.util.simpletimetracker.feature_notion.api.NotionClient
import com.example.util.simpletimetracker.feature_notion.api.NotionClientFactory
import com.example.util.simpletimetracker.feature_notion.api.NotionException
import com.example.util.simpletimetracker.feature_notion.api.NotionSchemaLoader
import com.example.util.simpletimetracker.feature_notion.api.json
import com.example.util.simpletimetracker.feature_notion.sync.NotionActivitiesSync
import com.example.util.simpletimetracker.feature_notion.sync.NotionPendingStartNotifier
import com.example.util.simpletimetracker.feature_notion.sync.NotionSessionsSync
import com.example.util.simpletimetracker.feature_notion.sync.NotionSyncEngine
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

class NotionSyncEngineTest {

    private var now = Instant.parse("2026-12-26T10:00:30Z").toEpochMilli()
    private val minute = TimeUnit.MINUTES.toMillis(1)

    private val notion = FakeNotion { now }
    private val storage = FakeNotionStorage()
    private val taskRepo = FakeTaskRepo()
    private val types = mutableListOf(type(1, ROCKS), type(2, PEBBLES), type(3, "Old", hidden = true))
    private val records = mutableMapOf<Long, Record>()
    private val cycles = mutableListOf<PomodoroCycleLogEntry>()

    // What the timer does.
    private val started = mutableListOf<String>()
    private val stopped = mutableListOf<String>()
    private val pending = mutableListOf<String>()
    private val notified = mutableListOf<String>()
    private var startResult: TaskTimerInteractor.StartResult = TaskTimerInteractor.StartResult.Started
    private var currentTaskId: String? = null

    private val timestampProvider: CurrentTimestampProvider = mock { on { get() } doAnswer { now } }
    private val recordTypeInteractor: RecordTypeInteractor = mock()
    private val recordInteractor: RecordInteractor = mock()
    private val cycleLog: PomodoroCycleLogInteractor = mock()
    private val timer: TaskTimerInteractor = mock()
    private val clientFactory = object : NotionClientFactory() {
        override fun create(token: String) = NotionClient(token, OkHttpClient(), notion.url)
    }

    private val subject = NotionSyncEngine(
        storage = storage,
        clientFactory = clientFactory,
        schemaLoader = NotionSchemaLoader(),
        activitiesSync = NotionActivitiesSync(storage, recordTypeInteractor, timestampProvider),
        sessionsSync = NotionSessionsSync(storage, taskRepo, recordInteractor, cycleLog, timestampProvider),
        taskRepo = taskRepo,
        taskTimerInteractor = timer,
        pendingStartNotifier = object : NotionPendingStartNotifier {
            override fun show(taskTitle: String) {
                notified += taskTitle
            }
        },
        currentTimestampProvider = timestampProvider,
    )

    @Before
    fun before() {
        recordTypeInteractor.stub { onBlocking { getAll() } doAnswer { types.toList() } }
        recordInteractor.stub { onBlocking { get(any()) } doAnswer { records[it.getArgument<Long>(0)] } }
        cycleLog.stub { onBlocking { getAll() } doAnswer { cycles.toList() } }
        timer.stub {
            onBlocking { start(any()) } doAnswer {
                val id = it.getArgument<String>(0)
                started += id
                if (startResult == TaskTimerInteractor.StartResult.Started) currentTaskId = id
                startResult
            }
            onBlocking { stop(any()) } doAnswer {
                stopped += it.getArgument<String>(0)
                currentTaskId = null
            }
            onBlocking { savePending(any()) } doAnswer {
                pending += it.getArgument<String>(0)
                Unit
            }
            onBlocking { getStatuses(any()) } doAnswer { call ->
                call.getArgument<List<Task>>(0).associateWith {
                    when {
                        it.id == currentTaskId -> TaskStatus.RUNNING
                        it.pushedStatus == TaskStatus.RUNNING -> TaskStatus.STOPPED
                        else -> it.pushedStatus
                    }
                }
            }
        }
        // As it is prepared on the Notion side: with names, but without ids.
        listOf(ROCKS, PEBBLES).forEach {
            notion.add(ACTIVITIES, json("Name" to json("title" to listOf(json("text" to json("content" to it))))))
        }
    }

    @After
    fun after() {
        notion.server.shutdown()
    }

    @Test
    fun firstSync(): Unit = runBlocking {
        types += type(4, "Coaching")
        notion.addTask("Report", estimate = 60)
        notion.addTask("Finished", status = "Done")
        notion.addTask("Not needed", status = "Canceled")

        connectAndSync()

        // Prepared rows are used, only the new activity is added, hidden one is not.
        assertEquals(
            listOf(ROCKS to 1.0, PEBBLES to 2.0, "Coaching" to 4.0),
            notion.get(ACTIVITIES).map { it.getText("Name") to it.getNumber("STT id") },
        )
        val task = taskRepo.tasks.values.single()
        assertEquals("Report", task.title)
        assertEquals(60.0, task.estimateMinutes!!, 0.0)
        assertEquals(0L, task.typeId)
        assertNull(task.pushedStatus)
    }

    @Test
    fun nothingIsWrittenWithoutChanges(): Unit = runBlocking {
        notion.addTask("Report", estimate = 60)
        connectAndSync()
        notion.writes.clear()
        val requests = notion.requests

        now += minute
        subject.sync()

        assertTrue(notion.writes.isEmpty())
        assertEquals(1, notion.requests - requests)
    }

    @Test
    fun manyPages(): Unit = runBlocking {
        repeat(230) { notion.addTask("Task $it") }
        connectAndSync()
        assertEquals(230, taskRepo.tasks.size)
    }

    @Test
    fun startFromNotion(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60)
        connectAndSync()

        now += 5 * minute
        notion.edit(page, "Timer request" to json("select" to json("name" to "Start")))
        now += 10_000
        subject.sync()

        assertEquals(listOf(taskRepo.getByPageId(page.id)!!.id), started)
        assertNull(page.getSelect("Timer request"))
        assertEquals("Running", page.getSelect("Timer status"))

        // Same request is not executed again.
        now += minute
        subject.sync()
        assertEquals(1, started.size)

        notion.edit(page, "Timer request" to json("select" to json("name" to "Stop")))
        subject.sync()
        assertEquals(started, stopped)
        assertEquals("Stopped", page.getSelect("Timer status"))
    }

    @Test
    fun onlyNewestStartIsExecuted(): Unit = runBlocking {
        connectAndSync()
        val first = notion.addTask("First", estimate = 5, request = "Start", editedMs = now - 3 * minute)
        val second = notion.addTask("Second", estimate = 5, request = "Start", editedMs = now)
        storage.cursorMs = now - 10 * minute
        subject.sync()

        assertEquals(listOf(taskRepo.getByPageId(second.id)!!.id), started)
        assertNull(first.getSelect("Timer request"))
        assertNull(second.getSelect("Timer request"))
    }

    @Test
    fun oldRequestIsClearedButNotExecuted(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60, request = "Start", editedMs = now - 60 * minute)
        connectAndSync()
        assertTrue(started.isEmpty())
        assertNull(page.getSelect("Timer request"))
    }

    @Test
    fun requestIsNotExecutedIfItCouldNotBeCleared(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60, request = "Start")
        subject.connect(FakeNotion.TOKEN, FakeNotion.LINK)
        notion.failures += "PATCH pages/${page.id}" to MockResponse().setResponseCode(500).setBody("{}")
        assertError(NotionException.Type.OTHER) { subject.sync() }
        assertTrue(started.isEmpty())

        subject.sync()
        assertEquals(1, started.size)
    }

    @Test
    fun startWithoutEstimate(): Unit = runBlocking {
        startResult = TaskTimerInteractor.StartResult.NeedsActivity
        val page = notion.addTask("Report", request = "Start")
        connectAndSync()
        assertEquals("Needs estimate", page.getSelect("Timer status"))
        assertNull(page.getSelect("Timer request"))
    }

    @Test
    fun startWithUnexplainedDelay(): Unit = runBlocking {
        startResult = TaskTimerInteractor.StartResult.NeedsDelayReason
        val page = notion.addTask("Report", estimate = 60, request = "Start")
        connectAndSync()
        assertEquals(listOf(taskRepo.getByPageId(page.id)!!.id), pending)
        assertEquals(listOf("Report"), notified)
        assertNull(page.getSelect("Timer status"))
    }

    @Test
    fun activityChosenInNotion(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60)
        connectAndSync()
        val pebbles = notion.get(ACTIVITIES).first { it.getText("Name") == PEBBLES }

        now += minute
        notion.edit(page, "STT Activity" to json("relation" to listOf(json("id" to pebbles.id))))
        subject.sync()

        assertEquals(2L, taskRepo.getByPageId(page.id)!!.typeId)
    }

    @Test
    fun activityChosenInTheApp(): Unit = runBlocking {
        val page = notion.addTask("Report")
        connectAndSync()
        val task = taskRepo.getByPageId(page.id)!!
        taskRepo.save(task.copy(typeId = 1, isDirty = true))
        subject.sync()

        val rocks = notion.get(ACTIVITIES).first { it.getText("Name") == ROCKS }
        assertEquals(listOf<String?>(rocks.id), page.getRelation("STT Activity"))
        assertEquals(1L, taskRepo.get(task.id)!!.typeId)
        assertEquals(false, taskRepo.get(task.id)!!.isDirty)
    }

    @Test
    fun taskCreatedInTheApp(): Unit = runBlocking {
        connectAndSync()
        taskRepo.save(newTask())
        subject.sync()

        val page = notion.get(TASKS).single()
        assertEquals("New", page.getText("Task name"))
        assertEquals(1, page.getRelation("STT Activity").size)
        assertEquals(page.id, taskRepo.get("local")!!.pageId)
    }

    @Test
    fun taskIsNotCreatedTwiceIfAnswerIsLost(): Unit = runBlocking {
        connectAndSync()
        taskRepo.save(newTask())
        notion.isNextCreateLost = true
        assertError(NotionException.Type.OTHER) { subject.sync() }
        now += minute
        subject.sync()

        assertEquals(1, notion.get(TASKS).size)
        assertEquals(notion.get(TASKS).single().id, taskRepo.get("local")!!.pageId)
        assertEquals(1, taskRepo.tasks.size)
    }

    @Test
    fun sessionIsSent(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60)
        connectAndSync()
        val start = now
        addSession(taskRepo.getByPageId(page.id)!!.id, start, start + 40 * minute)
        cycles += cycle(PomodoroCycleType.Focus, start + 25 * minute, 25 * minute)
        cycles += cycle(PomodoroCycleType.Break, start + 30 * minute, 5 * minute)
        // Skipped.
        cycles += cycle(PomodoroCycleType.Focus, start + 38 * minute, 8 * minute)
        // From another session.
        cycles += cycle(PomodoroCycleType.Focus, start - minute, 25 * minute)
        now += 41 * minute
        subject.sync()

        val session = notion.get(SESSIONS).single()
        assertEquals("Report", session.getText("Name"))
        assertEquals("session", session.getText("STT id"))
        assertEquals(40.0, session.getNumber("Minutes")!!, 0.0)
        assertEquals(1.0, session.getNumber("Pomodoros")!!, 0.0)
        assertEquals(listOf<String?>(page.id), session.getRelation("Task"))
        assertEquals(1, session.getRelation("Activity").size)
        val sentStart = session.properties.getAsJsonObject("Start").getAsJsonObject("date").get("start").asString
        assertEquals(start, OffsetDateTime.parse(sentStart).toInstant().toEpochMilli())
        assertEquals(false, taskRepo.sessions.getValue("session").isDirty)
    }

    @Test
    fun sessionIsNotSentTwiceIfAnswerIsLost(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60)
        connectAndSync()
        addSession(taskRepo.getByPageId(page.id)!!.id, now, now + minute)
        notion.isNextCreateLost = true
        assertError(NotionException.Type.OTHER) { subject.sync() }
        subject.sync()

        assertEquals(1, notion.get(SESSIONS).size)
        assertEquals(notion.get(SESSIONS).single().id, taskRepo.sessions.getValue("session").pageId)
    }

    @Test
    fun recordIsChangedAndDeleted(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60)
        connectAndSync()
        addSession(taskRepo.getByPageId(page.id)!!.id, now, now + 10 * minute)
        now += 10 * minute
        subject.sync()

        records[10] = records.getValue(10).copy(timeEnded = now + 5 * minute)
        subject.sync()
        assertEquals(15.0, notion.get(SESSIONS).single().getNumber("Minutes")!!, 0.0)

        records.clear()
        subject.sync()
        assertTrue(notion.get(SESSIONS).isEmpty())
        assertTrue(taskRepo.sessions.isEmpty())
    }

    @Test
    fun manyDeletedRecordsDoNotDeleteHistory(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60)
        connectAndSync()
        val taskId = taskRepo.getByPageId(page.id)!!.id
        repeat(6) { addSession(taskId, now, now + minute, id = "session$it", recordId = 10L + it) }
        subject.sync()
        records.clear()
        subject.sync()
        subject.sync()
        assertEquals(6, notion.get(SESSIONS).size)
    }

    @Test
    fun taskDeletedInNotion(): Unit = runBlocking {
        val deleted = notion.addTask("Deleted", estimate = 60)
        notion.addTask("Other", estimate = 60)
        connectAndSync()
        deleted.isInTrash = true
        now += TimeUnit.DAYS.toMillis(1)
        subject.sync()
        assertEquals(listOf("Other"), taskRepo.tasks.values.filter { !it.isDone }.map { it.title })
    }

    @Test
    fun taskDoneInNotion(): Unit = runBlocking {
        val page = notion.addTask("Report", estimate = 60)
        connectAndSync()
        now += minute
        notion.edit(page, "Status" to json("status" to json("name" to "Done")))
        subject.sync()
        assertTrue(taskRepo.getByPageId(page.id)!!.isDone)
    }

    @Test
    fun activityIsRenamedAndHidden(): Unit = runBlocking {
        connectAndSync()
        types[0] = type(1, "Renamed")
        types[1] = type(2, PEBBLES, hidden = true)
        subject.sync()
        val rows = notion.get(ACTIVITIES)
        assertEquals(listOf("Renamed", PEBBLES), rows.map { it.getText("Name") })
        assertEquals(true, rows[1].properties.getAsJsonObject("Archived").get("checkbox").asBoolean)
    }

    @Test
    fun problemWithOnePageDoesNotStopOthers(): Unit = runBlocking {
        val first = notion.addTask("First", estimate = 60)
        val second = notion.addTask("Second", estimate = 60)
        connectAndSync()
        addSession(taskRepo.getByPageId(first.id)!!.id, now, now + minute, id = "a", recordId = 10)
        addSession(taskRepo.getByPageId(second.id)!!.id, now + 1, now + minute, id = "b", recordId = 11)
        notion.pages.remove(first.id)
        assertError(NotionException.Type.INVALID_REQUEST) { subject.sync() }
        assertEquals(listOf("Second"), notion.get(SESSIONS).map { it.getText("Name") })
    }

    @Test
    fun rateLimitIsWaitedFor(): Unit = runBlocking {
        notion.addTask("Report", estimate = 60)
        repeat(2) {
            notion.failures += "POST data_sources/tasks/query" to
                MockResponse().setResponseCode(429).setHeader("Retry-After", "0").setBody("{}")
        }
        connectAndSync()
        assertEquals(1, taskRepo.tasks.size)
    }

    @Test
    fun connectionErrors(): Unit = runBlocking {
        assertError(NotionException.Type.TOKEN_REJECTED) { subject.connect("wrong", FakeNotion.LINK) }
        assertError(NotionException.Type.TOKEN_REJECTED) { subject.connect("", FakeNotion.LINK) }
        assertError(NotionException.Type.WRONG_LINK) {
            subject.connect(FakeNotion.TOKEN, "https://www.notion.so/team")
        }
        assertError(NotionException.Type.NOT_FOUND) {
            subject.connect(FakeNotion.TOKEN, "https://www.notion.so/" + "a".repeat(32))
        }
        notion.removeProperty(TASKS, "Timer request")
        val error = assertError(NotionException.Type.MISSING_PROPERTIES) {
            subject.connect(FakeNotion.TOKEN, FakeNotion.LINK)
        }
        assertTrue(error.details.contains("Timer request"))
        assertEquals(false, storage.isConnected)

        notion.server.shutdown()
        assertError(NotionException.Type.OFFLINE) { subject.connect(FakeNotion.TOKEN, FakeNotion.LINK) }
    }

    @Test
    fun anotherDatabaseRemovesTasks(): Unit = runBlocking {
        notion.addTask("Report", estimate = 60)
        connectAndSync()
        // Same one.
        subject.connect("", FakeNotion.LINK)
        assertEquals(1, taskRepo.tasks.size)

        storage.schema = storage.schema!!.copy(tasksId = "other")
        subject.connect("", FakeNotion.LINK)
        assertTrue(taskRepo.tasks.isEmpty())
    }

    @Test
    fun linkFormats() {
        val id = FakeNotion.DATABASE_ID
        listOf(
            FakeNotion.LINK,
            id,
            "https://www.notion.so/$id",
            "https://app.notion.com/p/team/$id?v=ffffffffffffffffffffffffffffffff&pvs=4",
            "01234567-89ab-cdef-0123-456789abcdef",
            // Ends with letters that could be a part of an id.
            "https://www.notion.so/team/Decade-$id",
        ).forEach { assertEquals(it, id, NotionSchemaLoader.parseId(it)) }
        assertNull(NotionSchemaLoader.parseId(""))
    }

    private suspend fun connectAndSync() {
        subject.connect(FakeNotion.TOKEN, FakeNotion.LINK)
        subject.sync()
        assertNotNull(storage.schema)
    }

    private suspend fun assertError(
        type: NotionException.Type,
        block: suspend () -> Unit,
    ): NotionException {
        try {
            block()
        } catch (e: NotionException) {
            assertEquals(type, e.type)
            return e
        }
        fail("No error")
        error("")
    }

    private suspend fun addSession(
        taskId: String,
        start: Long,
        end: Long,
        id: String = "session",
        recordId: Long = 10,
    ) {
        records[recordId] = Record(
            id = recordId,
            typeId = 1,
            timeStarted = start,
            timeEnded = end,
            comment = "",
            tags = emptyList(),
        )
        taskRepo.saveSession(
            TaskSession(
                id = id,
                taskId = taskId,
                recordId = recordId,
                typeId = 1,
                timeStarted = start,
                timeEnded = end,
                pageId = null,
                isDirty = true,
            ),
        )
    }

    private fun newTask() = Task(
        id = "local",
        pageId = null,
        title = "New",
        estimateMinutes = null,
        typeId = 1,
        isDone = false,
        lastEditedMs = now,
        pushedStatus = null,
        isDirty = true,
    )

    private fun cycle(type: PomodoroCycleType, endMs: Long, actualMs: Long) = PomodoroCycleLogEntry(
        endMs = endMs,
        type = type,
        actualMs = actualMs,
        plannedMs = if (type == PomodoroCycleType.Focus) 25 * minute else 5 * minute,
    )

    private fun type(id: Long, name: String, hidden: Boolean = false) = RecordType(
        id = id,
        name = name,
        icon = "",
        color = AppColor(0, "", null),
        defaultDuration = 0,
        note = "",
        hidden = hidden,
    )

    companion object {
        private const val ROCKS = "🪨☁️ UduTech - Desk Time: Rocks"
        private const val PEBBLES = "⏳☁️ UduTech - Desk Time: Pebbles"
    }
}
