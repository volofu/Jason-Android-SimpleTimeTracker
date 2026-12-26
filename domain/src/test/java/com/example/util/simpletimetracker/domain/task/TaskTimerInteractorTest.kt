package com.example.util.simpletimetracker.domain.task

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.color.model.AppColor
import com.example.util.simpletimetracker.domain.deskMode.interactor.DeskModeInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroStateInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroBreakCategoryInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroPauseInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroResumeTargetInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroStartInteractor
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.model.RunningRecord
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimeInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor.StartResult
import com.example.util.simpletimetracker.domain.task.interactor.TaskTypeInteractor
import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.model.TaskStatus
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verifyBlocking

class TaskTimerInteractorTest {

    private val tasks = linkedMapOf<String, Task>()
    private val sessions = mutableListOf<TaskSession>()
    private val links = mutableMapOf<Long, String>()
    private val running = mutableListOf<RunningRecord>()
    private var types = listOf(type(1, "🪨☁️ UduTech - Desk Time: Rocks"), type(2, "⏳ Desk Time: Pebbles"), type(3, "Walk"))
    private var isDeskMode = true
    private var isDelayExplained = true
    private var state: GetPomodoroStateInteractor.State = GetPomodoroStateInteractor.State.Stopped
    private var resumeTarget: PomodoroResumeTargetInteractor.Target? = null

    private val taskRepo: TaskRepo = mock {
        onBlocking { getAll() } doAnswer { tasks.values.toList() }
        onBlocking { get(any()) } doAnswer { tasks[it.getArgument<String>(0)] }
        onBlocking { save(any()) } doAnswer {
            it.getArgument<Task>(0).let { task -> tasks[task.id] = task }
        }
        onBlocking { getLinks() } doAnswer { links.toMap() }
        onBlocking { saveLink(any(), any()) } doAnswer { links[it.getArgument<Long>(0)] = it.getArgument(1) }
        onBlocking { removeLink(any()) } doAnswer {
            links.remove(it.getArgument<Long>(0))
            Unit
        }
        onBlocking { saveSession(any()) } doAnswer {
            sessions += it.getArgument<TaskSession>(0)
            Unit
        }
    }
    private val sync: TaskSyncInteractor = mock()
    private val prefs: PrefsInteractor = mock {
        onBlocking { getEnablePomodoroMode() } doAnswer { true }
        onBlocking { getTaskPendingId() } doAnswer { "" }
        onBlocking { getTaskLongTypeId() } doAnswer { 0L }
        onBlocking { getTaskShortTypeId() } doAnswer { 0L }
    }
    private val recordTypes: RecordTypeInteractor = mock { onBlocking { getAll() } doAnswer { types } }
    private val runningRecords: RunningRecordInteractor = mock { onBlocking { getAll() } doAnswer { running.toList() } }
    private val deskMode: DeskModeInteractor = mock()
    private val getState: GetPomodoroStateInteractor = mock { onBlocking { execute() } doAnswer { state } }
    private val start: PomodoroStartInteractor = mock()
    private val pause: PomodoroPauseInteractor = mock()
    private val resume: PomodoroResumeTargetInteractor = mock { onBlocking { get() } doAnswer { resumeTarget } }
    private val breaks: PomodoroBreakCategoryInteractor = mock {
        onBlocking { getBreakTypeIds() } doAnswer { setOf(3L) }
    }
    private val time = TaskTimeInteractor(taskRepo, sync)
    private val clock: CurrentTimestampProvider = mock { on { get() } doAnswer { 1_000_000L } }

    private val subject = TaskTimerInteractor(
        taskRepo = taskRepo,
        taskTypeInteractor = TaskTypeInteractor(prefs, recordTypes),
        taskSyncInteractor = sync,
        prefsInteractor = prefs,
        runningRecordInteractor = runningRecords,
        recordTypeInteractor = recordTypes,
        pomodoroBreakCategoryInteractor = breaks,
        deskModeInteractor = deskMode,
        getPomodoroStateInteractor = getState,
        pomodoroStartInteractor = start,
        pomodoroPauseInteractor = pause,
        pomodoroResumeTargetInteractor = resume,
        currentTimestampProvider = clock,
    )

    @Before
    fun before() {
        deskMode.stub {
            onBlocking { isEnabled() } doAnswer { isDeskMode }
            onBlocking { startFocus(any(), any(), any(), anyOrNull()) } doAnswer {
                if (isDelayExplained) runBlocking { run(it.getArgument(0), it.getArgument(3)) }
                isDelayExplained
            }
            onBlocking { switchActivity(any(), any(), any(), anyOrNull()) } doAnswer {
                runBlocking { run(it.getArgument(0), it.getArgument(3)) }
            }
        }
    }

    @Test
    fun activityDependsOnEstimate(): Unit = runBlocking {
        suspend fun startedType(estimate: Double?, typeId: Long = 0): Long? {
            running.clear()
            tasks["a"] = task("a", estimate, typeId)
            subject.start("a")
            return running.singleOrNull()?.id
        }
        assertEquals(1L, startedType(60.0))
        assertEquals(1L, startedType(25.5))
        assertEquals(2L, startedType(25.0))
        assertEquals(2L, startedType(5.0))
        // Chosen one is more important.
        assertEquals(3L, startedType(60.0, typeId = 3))
        assertEquals(3L, startedType(null, typeId = 3))
        // Chosen one was deleted.
        assertEquals(1L, startedType(60.0, typeId = 99))
        assertNull(startedType(null))
        assertEquals(StartResult.NeedsActivity, subject.start("a"))
        assertEquals(StartResult.NotFound, subject.start("none"))
    }

    @Test
    fun delayShouldBeExplained(): Unit = runBlocking {
        isDelayExplained = false
        tasks["a"] = task("a", 60.0)
        assertEquals(StartResult.NeedsDelayReason, subject.start("a"))
        assertTrue(running.isEmpty())
    }

    @Test
    fun withoutDeskModePomodoroIsStarted(): Unit = runBlocking {
        isDeskMode = false
        tasks["a"] = task("a", 60.0)
        assertEquals(StartResult.Started, subject.start("a"))
        assertEquals("a", links[1])
        verifyBlocking(start) { start() }
    }

    @Test
    fun runningPomodoroIsNotRestarted(): Unit = runBlocking {
        state = GetPomodoroStateInteractor.State.Running
        tasks["a"] = task("a", 60.0)
        assertEquals(StartResult.Started, subject.start("a"))
        assertEquals(1L, running.single().id)
        verifyBlocking(start, never()) { start() }
        verifyBlocking(deskMode, never()) { startFocus(any(), any(), any(), anyOrNull()) }
    }

    @Test
    fun startDuringPauseContinuesPomodoro(): Unit = runBlocking {
        state = GetPomodoroStateInteractor.State.Paused
        tasks["a"] = task("a", 60.0)
        subject.start("a")
        verifyBlocking(pause) { startAfterPause() }
        verifyBlocking(resume) { clear() }
    }

    @Test
    fun statuses(): Unit = runBlocking {
        val current = task("current", 60.0)
        val waiting = task("waiting", 60.0).copy(pushedStatus = TaskStatus.RUNNING)
        val finished = task("finished", 60.0).copy(pushedStatus = TaskStatus.RUNNING)
        val estimated = task("estimated", 60.0).copy(pushedStatus = TaskStatus.NEEDS_ESTIMATE)
        val notEstimated = task("notEstimated", null).copy(pushedStatus = TaskStatus.NEEDS_ESTIMATE)
        val untouched = task("untouched", 60.0)
        val all = listOf(current, waiting, finished, estimated, notEstimated, untouched)
        all.forEach { tasks[it.id] = it }
        resumeTarget = PomodoroResumeTargetInteractor.Target(1, "", emptyList(), "waiting")

        state = GetPomodoroStateInteractor.State.Running
        run(1, "current")
        var result = subject.getStatuses(all)
        assertEquals(TaskStatus.RUNNING, result[current])
        // Something else is already in progress.
        assertEquals(TaskStatus.STOPPED, result[waiting])
        assertEquals(TaskStatus.STOPPED, result[finished])
        assertNull(result[estimated])
        assertEquals(TaskStatus.NEEDS_ESTIMATE, result[notEstimated])
        assertNull(result[untouched])

        // Break.
        running.clear()
        run(3, null)
        assertEquals(TaskStatus.PAUSED, subject.getStatuses(all)[waiting])

        state = GetPomodoroStateInteractor.State.Stopped
        assertEquals(TaskStatus.STOPPED, subject.getStatuses(all)[waiting])
    }

    @Test
    fun onlyCurrentTaskIsStopped(): Unit = runBlocking {
        state = GetPomodoroStateInteractor.State.Running
        tasks["a"] = task("a", 60.0)
        tasks["b"] = task("b", 60.0)
        run(1, "a")
        subject.stop("b")
        verifyBlocking(deskMode, never()) { restart() }
        subject.stop("a")
        verifyBlocking(deskMode) { restart() }
    }

    @Test
    fun createdTaskGetsRunningActivityAndItsTime(): Unit = runBlocking {
        run(3, null)
        subject.createFromRunning("Think")
        val task = tasks.values.single()
        assertEquals("Think", task.title)
        assertEquals(3L, task.typeId)
        assertTrue(task.isDirty)

        time.onStopped(running.single(), recordId = 5, timeEnded = 2000)
        val session = sessions.single()
        assertEquals(task.id, session.taskId)
        assertEquals(running.single().timeStarted, session.timeStarted)
        assertEquals(2000L, session.timeEnded)
        assertTrue(links.isEmpty())
    }

    @Test
    fun timeFollowsActivityChange(): Unit = runBlocking {
        time.onStarted(1, "a")
        time.onTypeChanged(1, 2)
        assertEquals(mapOf(2L to "a"), links)
        // Too short to be saved.
        time.onStopped(record(2), recordId = null, timeEnded = 2)
        assertTrue(sessions.isEmpty())
        assertTrue(links.isEmpty())
        // Activity without a task.
        time.onStopped(record(2), recordId = 6, timeEnded = 2)
        assertTrue(sessions.isEmpty())
    }

    @Test
    fun oldLinkIsNotReused(): Unit = runBlocking {
        time.onStarted(1, "a")
        time.onStarted(1, null)
        assertTrue(links.isEmpty())
    }

    private suspend fun run(typeId: Long, taskId: String?) {
        running += record(typeId)
        time.onStarted(typeId, taskId)
    }

    private fun record(typeId: Long) = RunningRecord(typeId, 1000, "", emptyList())

    private fun task(id: String, estimate: Double?, typeId: Long = 0) = Task(
        id = id,
        pageId = id,
        title = id,
        estimateMinutes = estimate,
        typeId = typeId,
        isDone = false,
        lastEditedMs = 0,
        pushedStatus = null,
        isDirty = false,
    )

    private fun type(id: Long, name: String) = RecordType(
        id = id,
        name = name,
        icon = "",
        color = AppColor(0, "", null),
        defaultDuration = 0,
        note = "",
    )
}
