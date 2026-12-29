package com.example.util.simpletimetracker.feature_task_sync

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.color.model.AppColor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroCycleLogInteractor
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleLogEntry
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.model.Record
import com.example.util.simpletimetracker.domain.record.model.RunningRecord
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.domain.task.interactor.TaskEditInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskSessionInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor.StartResult
import com.example.util.simpletimetracker.domain.task.interactor.TaskTypeInteractor
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.model.TaskTimer
import com.example.util.simpletimetracker.feature_task_sync.FakeTaskApp.Companion.isNull
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncClient
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncClientFactory
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncException
import com.example.util.simpletimetracker.feature_task_sync.api.array
import com.example.util.simpletimetracker.feature_task_sync.api.json
import com.example.util.simpletimetracker.feature_task_sync.api.number
import com.example.util.simpletimetracker.feature_task_sync.api.obj
import com.example.util.simpletimetracker.feature_task_sync.api.string
import com.example.util.simpletimetracker.feature_task_sync.sync.TaskPendingStartNotifier
import com.example.util.simpletimetracker.feature_task_sync.sync.TaskSyncCommandHandler
import com.example.util.simpletimetracker.feature_task_sync.sync.TaskSyncEngine
import com.example.util.simpletimetracker.feature_task_sync.sync.TaskSyncRequestMapper
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.util.concurrent.TimeUnit

class TaskSyncEngineTest {

    private var now = Instant.parse("2026-12-26T10:00:30Z").toEpochMilli()
    private val minute = TimeUnit.MINUTES.toMillis(1)

    private val app = FakeTaskApp { now }
    private val storage = FakeStorage()
    private val taskRepo = FakeTaskRepo()
    private val types = mutableListOf(type(1, "Desk Time: Rocks"), type(2, "Desk Time: Pebbles"), type(3, "Old", true))
    private val records = mutableMapOf<Long, Record>()
    private val running = mutableListOf<RunningRecord>()
    private val cycles = mutableListOf<PomodoroCycleLogEntry>()

    // What the timer does.
    private val calls = mutableListOf<String>()
    private var startResult: StartResult = StartResult.Started
    private var timerState = TaskTimer(TaskTimer.State.STOPPED, null, null, null)

    private val clock: CurrentTimestampProvider = mock { on { get() } doAnswer { now } }
    private val recordTypes: RecordTypeInteractor = mock()
    private val recordInteractor: RecordInteractor = mock()
    private val runningRecords: RunningRecordInteractor = mock()
    private val cycleLog: PomodoroCycleLogInteractor = mock()
    private val timer: TaskTimerInteractor = mock()
    private val edit = TaskEditInteractor(taskRepo, mock(), clock)
    private val sessions = TaskSessionInteractor(taskRepo, recordInteractor, runningRecords, clock)
    private val notifier = object : TaskPendingStartNotifier {
        override fun show(taskTitle: String) {
            calls += "notify $taskTitle"
        }
    }

    private val subject = TaskSyncEngine(
        storage = storage,
        clientFactory = TaskSyncClientFactory(),
        requestMapper = TaskSyncRequestMapper(),
        commandHandler = TaskSyncCommandHandler(storage, taskRepo, timer, notifier, clock),
        taskRepo = taskRepo,
        taskEditInteractor = edit,
        taskSessionInteractor = sessions,
        taskTimerInteractor = timer,
        taskTypeInteractor = TaskTypeInteractor(
            mock {
                onBlocking { getTaskLongTypeId() } doAnswer { 0L }
                onBlocking { getTaskShortTypeId() } doAnswer { 0L }
            },
            recordTypes,
        ),
        recordTypeInteractor = recordTypes,
        pomodoroCycleLogInteractor = cycleLog,
        currentTimestampProvider = clock,
    )

    @Before
    fun before() {
        recordTypes.stub { onBlocking { getAll() } doAnswer { types.toList() } }
        recordInteractor.stub { onBlocking { get(any()) } doAnswer { records[it.getArgument<Long>(0)] } }
        runningRecords.stub { onBlocking { getAll() } doAnswer { running.toList() } }
        cycleLog.stub { onBlocking { getAll() } doAnswer { cycles.toList() } }
        timer.stub {
            onBlocking { getTimer() } doAnswer { timerState }
            onBlocking { start(any()) } doAnswer {
                val id = it.getArgument<String>(0)
                calls += "start $id"
                if (startResult == StartResult.Started) timerState = TaskTimer(TaskTimer.State.RUNNING, id, 1, now)
                startResult
            }
            onBlocking { stop(any()) } doAnswer {
                val id = it.getArgument<String>(0)
                calls += "stop $id"
                val isRunning = timerState.taskId == id
                if (isRunning) timerState = TaskTimer(TaskTimer.State.STOPPED, null, null, null)
                isRunning
            }
            onBlocking { savePending(any()) } doAnswer {
                calls += "pending ${it.getArgument<String>(0)}"
                Unit
            }
        }
    }

    @After
    fun after() {
        app.server.shutdown()
    }

    @Test
    fun firstSyncMergesBothSides(): Unit = runBlocking {
        app.put("remote", title = "Remote", estimate = 12.5, activityId = 2)
        edit.save(id = null, title = " Local ", estimateMinutes = 60.0, typeId = 1, isDone = false)
        connectAndSync()

        val remote = taskRepo.tasks.getValue("remote")
        assertEquals("Remote", remote.title)
        assertEquals(12.5, remote.estimateMinutes!!, 0.0)
        assertEquals(2L, remote.typeId)
        assertFalse(remote.isDirty)

        val local = app.tasks.values.single { it.string("title") == "Local" }
        assertEquals(60.0, local.number("estimateMinutes")!!, 0.0)
        assertEquals(1.0, local.number("activityId")!!, 0.0)
        assertTrue(taskRepo.getDirty().isEmpty())
        assertEquals("Test", storage.serverName)
        assertEquals(now, storage.lastSyncMs)

        val first = app.requests.first()
        assertTrue(first.isNull("cursor"))
        assertEquals(listOf(false, false, true), first.array("activities").map { it.get("archived").asBoolean })
        val rule = first.obj("activityRule")!!
        assertEquals(1.0, rule.number("overActivityId")!!, 0.0)
        assertEquals(2.0, rule.number("upToActivityId")!!, 0.0)
    }

    @Test
    fun nothingIsSentWithoutChanges(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        app.requests.clear()
        subject.sync()

        val request = app.requests.single()
        assertFalse(request.has("activities"))
        assertFalse(request.has("activityRule"))
        assertEquals(0, (request.get("tasks") as JsonArray).size())
        assertEquals("stopped", request.obj("timer")!!.string("state"))
        assertTrue(request.obj("timer")!!.isNull("taskId"))

        types += type(4, "New")
        subject.sync()
        assertEquals(4, app.requests.last().array("activities").size)
    }

    @Test
    fun lastEditWins(): Unit = runBlocking {
        app.put("a", title = "First")
        connectAndSync()

        now += minute
        saveTask("a", "Phone")
        app.put("a", title = "Server", editedMs = now + 1)
        subject.sync()
        assertEquals("Server", taskRepo.tasks.getValue("a").title)
        assertFalse(taskRepo.tasks.getValue("a").isDirty)

        now += minute
        app.put("a", title = "Server 2")
        now += minute
        saveTask("a", "Phone 2")
        subject.sync()
        assertEquals("Phone 2", app.tasks.getValue("a").string("title"))
        assertEquals("Phone 2", taskRepo.tasks.getValue("a").title)
    }

    @Test
    fun editDuringRequestIsNotLost(): Unit = runBlocking {
        app.put("a", title = "First")
        connectAndSync()
        now += minute
        saveTask("a", "Second")
        app.onRequest = {
            app.onRequest = {}
            now += minute
            runBlocking { saveTask("a", "Third") }
        }
        subject.sync()
        assertEquals("Third", taskRepo.tasks.getValue("a").title)
        subject.sync()
        assertEquals("Third", app.tasks.getValue("a").string("title"))
        assertFalse(taskRepo.tasks.getValue("a").isDirty)
    }

    @Test
    fun deletedOnBothSides(): Unit = runBlocking {
        app.put("a")
        app.put("b")
        connectAndSync()
        addSession("s", "b", recordId = 1)
        subject.sync()

        now += minute
        edit.delete("a")
        app.put("b", deleted = true)
        taskRepo.saveLink(1, "b")
        subject.sync()

        assertTrue(taskRepo.tasks.isEmpty())
        assertTrue(taskRepo.sessions.isEmpty())
        assertTrue(taskRepo.getLinks().isEmpty())
        assertTrue(app.tasks.getValue("a").get("deleted").asBoolean)
    }

    @Test
    fun deletedTaskNeedsOnlyId(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        app.change = {
            it.add("tasks", array(json("id" to "a", "deleted" to true, "editedAt" to "2026-12-26T12:00:00+01:00")))
        }
        subject.sync()
        assertTrue(taskRepo.tasks.isEmpty())
    }

    @Test
    fun sessions(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        val start = now - 30 * minute
        addSession("s", "a", recordId = 1, start = start, end = start + 25 * minute)
        cycles += cycle(start, start + 25 * minute, isCompleted = true)
        cycles += cycle(start, start + 10 * minute, isCompleted = false)
        subject.sync()

        val sent = app.sessions.getValue("s")
        assertEquals("a", sent.string("taskId"))
        assertEquals(25.0, sent.number("minutes")!!, 0.0)
        assertEquals(1.0, sent.number("pomodoros")!!, 0.0)
        assertEquals(Instant.ofEpochMilli(start).toString(), sent.string("startedAt"))

        // Record is changed, then deleted.
        records[1] = records.getValue(1).copy(typeId = 2, timeEnded = start + 30 * minute)
        subject.sync()
        assertEquals(30.0, app.sessions.getValue("s").number("minutes")!!, 0.0)
        assertEquals(2.0, app.sessions.getValue("s").number("activityId")!!, 0.0)
        records.clear()
        subject.sync()
        assertTrue(app.sessions.isEmpty())
        assertTrue(taskRepo.sessions.isEmpty())
    }

    @Test
    fun historyStaysIfRecordsAreCleared(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        repeat(6) { addSession("s$it", "a", recordId = it + 1L) }
        subject.sync()
        records.clear()
        subject.sync()
        assertEquals(6, app.sessions.size)
    }

    @Test
    fun manySessionsAreSentInParts(): Unit = runBlocking {
        repeat(700) { edit.save(null, "Task $it", null, 0, false) }
        repeat(1200) { addSession("s$it", "a", recordId = it + 1L) }
        connectAndSync()
        assertEquals(700, app.tasks.size)
        assertEquals(1200, app.sessions.size)
        assertTrue(app.requests.all { it.array("tasks").size <= 500 && it.array("sessions").size <= 500 })
        // Tasks go first.
        assertTrue(app.requests.first().array("sessions").isEmpty())
    }

    @Test
    fun lostAnswerIsSentAgain(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        addSession("s", "a", recordId = 1)
        edit.save(null, "New", null, 0, false)
        app.failures += null
        assertError(TaskSyncException.Type.OTHER) { subject.sync() }
        subject.sync()
        assertEquals(1, app.sessions.size)
        assertEquals(2, app.tasks.size)
        assertEquals(2, taskRepo.tasks.size)
        assertTrue(taskRepo.getDirtySessions().isEmpty())
    }

    @Test
    fun serverLostItsData(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        addSession("s", "a", recordId = 1)
        subject.sync()
        app.loseData()
        app.put("b")
        subject.sync()
        assertEquals(setOf("a", "b"), app.tasks.keys)
        assertEquals(setOf("a", "b"), taskRepo.tasks.keys)
        assertEquals(1, app.sessions.size)
        assertTrue(app.requests.last().has("activities"))
    }

    @Test
    fun startAndStop(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        app.command("1", "start", "a")
        subject.sync()
        assertEquals(listOf("start a"), calls)
        // Result and the timer are known right away.
        assertEquals("started", app.results["1"])
        val sent = app.requests.last().obj("timer")!!
        assertEquals("running", sent.string("state"))
        assertEquals("a", sent.string("taskId"))
        assertEquals(1.0, sent.number("activityId")!!, 0.0)

        app.command("2", "stop", "a")
        app.command("3", "stop", "a", createdMs = now + 1)
        subject.sync()
        assertEquals("stopped", app.results["2"])
        assertEquals("not_running", app.results["3"])
    }

    @Test
    fun commandWithItsNewTask(): Unit = runBlocking {
        connectAndSync()
        app.put("a")
        app.command("1", "start", "a")
        subject.sync()
        assertEquals(listOf("start a"), calls)
    }

    @Test
    fun commandIsExecutedOnce(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        app.command("1", "start", "a")
        // Second request with the result fails.
        app.onRequest = {
            app.onRequest = {}
            app.failures += FakeTaskApp.error(500, "Broken")
        }
        assertError(TaskSyncException.Type.OTHER) { subject.sync() }
        assertNull(app.results["1"])
        subject.sync()
        assertEquals("started", app.results["1"])

        // Server forgot about the result.
        app.results.clear()
        subject.sync()
        subject.sync()
        assertEquals("started", app.results["1"])
        assertEquals(listOf("start a"), calls)
    }

    @Test
    fun onlyTheLastStartIsExecuted(): Unit = runBlocking {
        listOf("a", "b", "c").forEach { app.put(it) }
        connectAndSync()
        app.command("3", "start", "c", now + 3)
        app.command("1", "start", "a", now + 1)
        app.command("2", "start", "b", now + 2)
        subject.sync()
        assertEquals(listOf("start c"), calls)
        assertEquals(mapOf("1" to "superseded", "2" to "superseded", "3" to "started"), app.results)

        calls.clear()
        app.command("4", "start", "a", now + 4)
        app.command("5", "stop", "a", now + 5)
        subject.sync()
        assertEquals(listOf("stop a"), calls)
        assertEquals("superseded", app.results["4"])
    }

    @Test
    fun otherResults(): Unit = runBlocking {
        app.put("a", title = "Report")
        connectAndSync()
        app.command("old", "start", "a", now - 21 * minute)
        subject.sync()
        assertEquals("expired", app.results["old"])
        assertTrue(calls.isEmpty())

        startResult = StartResult.NeedsActivity
        app.command("1", "start", "a")
        subject.sync()
        assertEquals("needs_activity", app.results["1"])

        startResult = StartResult.NeedsDelayReason
        calls.clear()
        app.command("2", "start", "a")
        subject.sync()
        assertEquals("needs_delay_reason", app.results["2"])
        assertEquals(listOf("start a", "pending a", "notify Report"), calls)

        app.command("3", "dance", "a")
        subject.sync()
        assertEquals("unsupported", app.results["3"])
    }

    @Test
    fun wrongAnswerChangesNothing(): Unit = runBlocking {
        app.put("a")
        connectAndSync()
        val cursor = storage.cursor
        now += minute
        saveTask("a", "Phone")
        val time = "2026-12-26T10:00:00Z"
        mapOf(
            "tasks[0].title should be a text" to json("id" to "b", "editedAt" to time),
            "tasks[0].id should be a text" to json("title" to "b", "editedAt" to time),
            "tasks[0].editedAt should be a time like 2026-01-31T09:30:00Z" to
                json("id" to "b", "title" to "b", "editedAt" to "today"),
            "tasks[0].estimateMinutes should be a number or null" to
                json("id" to "b", "title" to "b", "editedAt" to time, "estimateMinutes" to "10"),
        ).forEach { (text, task) ->
            app.change = { it.add("tasks", array(task)) }
            assertEquals(text, assertError(TaskSyncException.Type.WRONG_ANSWER) { subject.sync() }.details)
        }
        app.change = { it.remove("cursor") }
        assertError(TaskSyncException.Type.WRONG_ANSWER) { subject.sync() }

        assertEquals(cursor, storage.cursor)
        assertEquals(setOf("a"), taskRepo.tasks.keys)
        assertTrue(taskRepo.tasks.getValue("a").isDirty)
    }

    @Test
    fun errors(): Unit = runBlocking {
        assertError(TaskSyncException.Type.TOKEN_REJECTED) { subject.connect("wrong", app.url) }
        assertError(TaskSyncException.Type.TOKEN_REJECTED) { subject.connect("", app.url) }
        assertError(TaskSyncException.Type.TOKEN_REJECTED) { subject.connect("line\nbreak", app.url) }
        assertError(TaskSyncException.Type.NOT_FOUND) { subject.connect(FakeTaskApp.TOKEN, app.url + "/other") }
        assertError(TaskSyncException.Type.WRONG_ADDRESS) { subject.connect(FakeTaskApp.TOKEN, "http://example.com") }
        assertNull(storage.token)

        connectAndSync()
        // Saved token is used again, but is not sent to some other server.
        subject.connect("", app.url)
        assertError(TaskSyncException.Type.TOKEN_REJECTED) { subject.connect("", app.url + "/other") }
        assertNotNull(storage.token)

        app.failures += MockResponse().setResponseCode(503).setHeader("Retry-After", "0")
        subject.sync()
        app.server.shutdown()
        assertError(TaskSyncException.Type.OFFLINE) { subject.sync() }
    }

    @Test
    fun addresses() {
        fun check(expected: String?, text: String) = assertEquals(text, expected, TaskSyncClient.parseAddress(text))
        check("https://example.com", " example.com/ ")
        check("https://example.com/api", "https://example.com/api/")
        check("http://10.0.2.2:8787", "http://10.0.2.2:8787")
        check("http://localhost:8787", "http://localhost:8787")
        check("http://192.168.1.5", "http://192.168.1.5")
        check("http://172.20.0.1", "http://172.20.0.1")
        check(null, "http://172.32.0.1")
        check(null, "http://10.evil.com")
        check(null, "http://localhost.evil.com")
        check(null, "http://user@localhost")
        check(null, "https://user:password@example.com")
        check(null, "https://example.com/?a=b")
        check(null, "ftp://example.com")
        check(null, "")
    }

    private suspend fun connectAndSync() {
        subject.connect(FakeTaskApp.TOKEN, app.url)
        subject.sync()
    }

    private suspend fun saveTask(id: String, title: String) = edit.save(id, title, null, 0, false)

    private suspend fun addSession(
        id: String,
        taskId: String,
        recordId: Long,
        start: Long = now - 10 * minute,
        end: Long = now - 5 * minute,
    ) {
        records[recordId] = Record(
            id = recordId,
            typeId = 1,
            timeStarted = start,
            timeEnded = end,
            comment = "",
            tags = emptyList(),
        )
        taskRepo.saveSession(TaskSession(id, taskId, recordId, 1, start, end, isDirty = true))
    }

    private fun cycle(start: Long, end: Long, isCompleted: Boolean) = PomodoroCycleLogEntry(
        type = PomodoroCycleType.Focus,
        endMs = end,
        actualMs = end - start,
        plannedMs = if (isCompleted) end - start else end - start + 1,
    )

    private fun array(vararg items: JsonObject) = JsonArray().apply { items.forEach(::add) }

    private suspend fun assertError(type: TaskSyncException.Type, block: suspend () -> Unit): TaskSyncException {
        try {
            block()
        } catch (e: TaskSyncException) {
            assertEquals(type, e.type)
            return e
        }
        fail("No error, expected $type")
        error("Not reachable")
    }

    private fun type(id: Long, name: String, hidden: Boolean = false) = RecordType(
        id = id,
        name = name,
        icon = "",
        color = AppColor(0, "", null),
        defaultDuration = 0,
        note = "",
        hidden = hidden,
    )
}
