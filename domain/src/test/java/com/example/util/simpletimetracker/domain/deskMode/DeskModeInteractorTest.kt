package com.example.util.simpletimetracker.domain.deskMode

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.deskMode.interactor.DeskModeInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroSettingsInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroStateInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroCycleLogInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroStartInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroStopInteractor
import com.example.util.simpletimetracker.domain.pomodoro.mapper.PomodoroCycleDurationsMapper
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.prefs.repo.PrefsRepo
import com.example.util.simpletimetracker.domain.record.interactor.AddRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.AddRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RemoveRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.model.Record
import com.example.util.simpletimetracker.domain.record.model.RunningRecord
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verifyBlocking

/**
 * Pomodoro interactors are real here, only the storage of records is replaced.
 */
class DeskModeInteractorTest {

    private var now = 1_000_000_000L
    private val running = mutableListOf<RunningRecord>()
    private val values = mutableMapOf<String, Any?>()

    // Remembers everything that is written.
    private val prefsRepo: PrefsRepo = java.lang.reflect.Proxy.newProxyInstance(
        PrefsRepo::class.java.classLoader,
        arrayOf(PrefsRepo::class.java),
    ) { _, method, args ->
        val key = method.name.drop(3)
        if (method.name.startsWith("set")) {
            values[key] = args[0]
            null
        } else {
            values[key] ?: when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Long::class.javaPrimitiveType -> 0L
                Int::class.javaPrimitiveType -> 0
                String::class.java -> ""
                Set::class.java -> emptySet<String>()
                else -> null
            }
        }
    } as PrefsRepo

    private val prefs = PrefsInteractor(
        prefsRepo = prefsRepo,
        isSystemInDarkModeInteractor = mock(),
        isExportFormatAvailableInteractor = mock(),
        daysOfWeekDataLocalMapper = mock(),
        calendarTypeMapper = mock(),
    )
    private val timestampProvider: CurrentTimestampProvider = mock { on { get() } doAnswer { now } }
    private val runningRecordInteractor: RunningRecordInteractor = mock()
    private val recordInteractor: RecordInteractor = mock()
    private val addRecordMediator: AddRecordMediator = mock()
    private val cycleLog: PomodoroCycleLogInteractor = mock()
    private val getState = GetPomodoroStateInteractor(prefs)
    private val start = PomodoroStartInteractor(prefs, getState, mock(), cycleLog)
    private val stop = PomodoroStopInteractor(
        prefsInteractor = prefs,
        runningRecordInteractor = runningRecordInteractor,
        pomodoroCycleNotificationInteractor = mock(),
        pomodoroCycleLogInteractor = cycleLog,
        getPomodoroStateInteractor = getState,
        getPomodoroSettingsInteractor = GetPomodoroSettingsInteractor(prefs),
        pomodoroCycleDurationsMapper = PomodoroCycleDurationsMapper(timestampProvider),
        currentTimestampProvider = timestampProvider,
    )
    private val addRunning: AddRunningRecordMediator = mock()
    private val removeRunning: RemoveRunningRecordMediator = mock()

    private val subject = DeskModeInteractor(
        prefsInteractor = prefs,
        pomodoroStartInteractor = start,
        pomodoroStopInteractor = stop,
        getPomodoroStateInteractor = getState,
        runningRecordInteractor = runningRecordInteractor,
        recordInteractor = recordInteractor,
        recordTypeInteractor = mock<RecordTypeInteractor>(),
        addRunningRecordMediator = addRunning,
        removeRunningRecordMediator = removeRunning,
        addRecordMediator = addRecordMediator,
        currentTimestampProvider = timestampProvider,
        taskTimeInteractor = mock(),
    )

    @Before
    fun before(): Unit = runBlocking {
        prefs.setPomodoroFocusTime(1500)
        prefs.setPomodoroBreakTime(300)
        runningRecordInteractor.stub {
            onBlocking { getAll() } doAnswer { running.toList() }
            onBlocking { has(any()) } doAnswer { call -> running.any { it.id == call.getArgument<Long>(0) } }
        }
        removeRunning.stub {
            onBlocking { removeWithRecordAdd(any(), any(), any(), anyOrNull(), anyOrNull(), any()) } doAnswer { call ->
                running.remove(call.getArgument<RunningRecord>(0))
                Unit
            }
        }
        addRunning.stub {
            onBlocking {
                startTimer(any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
            } doAnswer { call ->
                val typeId = call.getArgument<Long>(0)
                running.add(RunningRecord(typeId, now, "", emptyList()))
                runBlocking { start.checkAndStart(typeId) }
            }
        }
    }

    @Test
    fun enableStopsActivitiesAndCountsDelay(): Unit = runBlocking {
        running.add(RunningRecord(1, now - 5000, "", emptyList()))

        subject.enable()
        now += 60_000

        assertTrue(running.isEmpty())
        assertEquals(60_000L, subject.getDelay()?.durationMs)
    }

    @Test
    fun sameActivityOnAnotherTaskIsNewEntry(): Unit = runBlocking {
        running.add(RunningRecord(2, now - 5000, "", emptyList()))

        subject.switchActivity(typeId = 2)
        assertEquals(now - 5000, running.single().timeStarted)

        subject.switchActivity(typeId = 2, taskId = "task")
        assertEquals(now, running.single().timeStarted)
    }

    @Test
    fun pomodoroIsNotStartedUntilDelayIsExplained(): Unit = runBlocking {
        subject.enable()
        val delayStarted = now
        now += 60_000

        assertFalse(subject.startFocus(typeId = 2))
        assertTrue(running.isEmpty())
        assertTrue(isStopped())

        subject.saveDelay(typeId = 7)
        assertTrue(subject.startFocus(typeId = 2))
        assertEquals(listOf(2L), running.map { it.id })
        assertFalse(isStopped())
        assertNull(subject.getDelay())

        argumentCaptor<Record>().apply {
            verifyBlocking(addRecordMediator) { add(capture(), any()) }
            assertEquals(7L, firstValue.typeId)
            assertEquals(delayStarted, firstValue.timeStarted)
            assertEquals(now, firstValue.timeEnded)
        }
    }

    @Test
    fun activityStartedElsewhereDoesNotBypassDelay(): Unit = runBlocking {
        subject.enable()
        now += 60_000
        running.add(RunningRecord(2, now, "", emptyList()))
        start.checkAndStart(2)
        now += 30_000

        assertTrue(isStopped())
        assertEquals(60_000L, subject.getDelay()?.durationMs)
    }

    @Test
    fun switchingActivityKeepsTimer(): Unit = runBlocking {
        subject.enable()
        subject.startFocus(typeId = 2)
        val started = prefs.getPomodoroModeStartedTimestampMs()
        now += 60_000

        subject.switchActivity(typeId = 3)
        stop.checkAndStop(2)

        assertEquals(listOf(3L), running.map { it.id })
        assertEquals(started, prefs.getPomodoroModeStartedTimestampMs())
    }

    @Test
    fun stoppingActivityDuringFocusStartsDelay(): Unit = runBlocking {
        subject.enable()
        subject.startFocus(typeId = 2)
        // Timer uses system time on start.
        prefs.setPomodoroModeStartedTimestampMs(now)
        now += 60_000
        running.clear()
        stop.checkAndStop(2)
        now += 20_000

        assertTrue(isStopped())
        assertEquals(20_000L, subject.getDelay()?.durationMs)
    }

    @Test
    fun trackedTimeIsNotADelay(): Unit = runBlocking {
        subject.enable()
        val enabled = now
        now += 60_000
        recordInteractor.stub {
            onBlocking { getPrev(any(), any()) } doReturn Record(
                typeId = 5, timeStarted = enabled, timeEnded = enabled + 45_000, comment = "", tags = emptyList(),
            )
        }

        assertEquals(15_000L, subject.getDelay()?.durationMs)
    }

    @Test
    fun disableStopsEverything(): Unit = runBlocking {
        subject.enable()
        subject.startFocus(typeId = 2)

        subject.disable()

        assertFalse(subject.isEnabled())
        assertTrue(running.isEmpty())
        assertTrue(isStopped())
        assertNull(subject.getDelay())
    }

    private suspend fun isStopped(): Boolean {
        return getState.execute() is GetPomodoroStateInteractor.State.Stopped
    }
}
