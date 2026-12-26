package com.example.util.simpletimetracker.domain.deskMode.interactor

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroStateInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroStartInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroStopInteractor
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.record.interactor.AddRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.AddRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RemoveRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.model.Record
import com.example.util.simpletimetracker.domain.record.model.RecordBase
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimeInteractor
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * In desk mode pomodoro is the main screen. Any time without a pomodoro is a delay, and the next
 * pomodoro can be started only after it is known what the delay was spent on.
 */
class DeskModeInteractor @Inject constructor(
    private val prefsInteractor: PrefsInteractor,
    private val pomodoroStartInteractor: PomodoroStartInteractor,
    private val pomodoroStopInteractor: PomodoroStopInteractor,
    private val getPomodoroStateInteractor: GetPomodoroStateInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val recordInteractor: RecordInteractor,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val addRunningRecordMediator: AddRunningRecordMediator,
    private val removeRunningRecordMediator: RemoveRunningRecordMediator,
    private val addRecordMediator: AddRecordMediator,
    private val currentTimestampProvider: CurrentTimestampProvider,
    private val taskTimeInteractor: TaskTimeInteractor,
) {

    suspend fun isEnabled(): Boolean {
        return prefsInteractor.getDeskModeEnabled()
    }

    suspend fun enable() {
        if (isEnabled()) return
        // Nothing in desk mode works without pomodoro.
        prefsInteractor.setEnablePomodoroMode(true)
        prefsInteractor.setDeskModeEnabled(true)
        restart()
    }

    /**
     * Stops pomodoro and everything that is tracked. Follow with [startOffActivity].
     */
    suspend fun disable() {
        prefsInteractor.setDeskModeEnabled(false)
        prefsInteractor.setDeskModeDelayStarted(0)
        pomodoroStopInteractor.stop()
        stopActivities()
    }

    /**
     * Starts the activity that is set for the time outside of desk mode.
     */
    suspend fun startOffActivity(timeStartedMs: Long) {
        val type = recordTypeInteractor.get(prefsInteractor.getDeskModeOffTypeId()) ?: return
        if (type.hidden) return
        addRunningRecordMediator.startTimer(
            typeId = type.id,
            tags = emptyList(),
            comment = "",
            timeStarted = AddRunningRecordMediator.StartTime.Timestamp(timeStartedMs),
        )
        // This activity can be set to start pomodoro, which was just turned off.
        if (getPomodoroStateInteractor.execute() !is GetPomodoroStateInteractor.State.Stopped) {
            pomodoroStopInteractor.stop()
        }
    }

    /**
     * Back to the full timer: nothing is tracked and the delay is counted from now.
     */
    suspend fun restart() {
        pomodoroStopInteractor.stop()
        stopActivities()
    }

    /**
     * Null if there is no delay or it is accounted for already.
     */
    suspend fun getDelay(): Delay? {
        if (!isEnabled()) return null
        if (getPomodoroStateInteractor.execute() !is GetPomodoroStateInteractor.State.Stopped) return null
        val savedStart = prefsInteractor.getDeskModeDelayStarted()
        if (savedStart == 0L) return null

        val now = currentTimestampProvider.get()
        // Activity could have been started outside of the pomodoro screen, delay ends with it.
        val end = runningRecordInteractor.getAll().minOfOrNull { it.timeStarted }
        // Some of the time could have been tracked by hand.
        val prevRecordEnd = recordInteractor.getPrev(end ?: now)?.timeEnded ?: 0L
        val start = maxOf(savedStart, prevRecordEnd).coerceAtMost(end ?: now)
        return Delay(
            startedMs = start,
            endedMs = end,
            durationMs = (end ?: now) - start,
        )
    }

    /**
     * True if it is necessary to ask what the delay was spent on.
     * Several seconds are given just to choose an activity.
     */
    suspend fun isDelayReasonNeeded(): Boolean {
        return (getDelay() ?: return false).durationMs >= DELAY_TO_IGNORE_MS
    }

    suspend fun saveDelay(typeId: Long) {
        val delay = getDelay() ?: return
        addRecordMediator.add(
            Record(
                typeId = typeId,
                timeStarted = delay.startedMs,
                timeEnded = delay.endedMs ?: currentTimestampProvider.get(),
                comment = "",
                tags = emptyList(),
            ),
        )
        prefsInteractor.setDeskModeDelayStarted(0)
    }

    /**
     * Returns false if it is not known yet what the delay was spent on, nothing is started then.
     */
    suspend fun startFocus(
        typeId: Long,
        tags: List<RecordBase.Tag> = emptyList(),
        comment: String = "",
        taskId: String? = null,
    ): Boolean {
        if (isDelayReasonNeeded()) return false
        prefsInteractor.setDeskModeDelayStarted(0)
        switchActivity(typeId, tags, comment, taskId)
        // Would be already started if activity was started just now.
        if (getPomodoroStateInteractor.execute() is GetPomodoroStateInteractor.State.Stopped) {
            pomodoroStartInteractor.start()
        }
        return true
    }

    /**
     * Changes current activity, pomodoro continues as it was.
     */
    suspend fun switchActivity(
        typeId: Long,
        tags: List<RecordBase.Tag> = emptyList(),
        comment: String = "",
        taskId: String? = null,
    ) {
        val now = currentTimestampProvider.get()
        // Same activity on another task is a new entry.
        val isTaskChanged = taskId != null && taskTimeInteractor.getTaskId(typeId) != taskId
        stopActivities(exceptTypeId = typeId.takeUnless { isTaskChanged }, timeEnded = now)
        if (runningRecordInteractor.has(typeId)) return
        addRunningRecordMediator.startTimer(
            typeId = typeId,
            tags = tags,
            comment = comment,
            timeStarted = AddRunningRecordMediator.StartTime.Timestamp(now),
            taskId = taskId,
        )
    }

    private suspend fun stopActivities(
        exceptTypeId: Long? = null,
        timeEnded: Long? = null,
    ) {
        runningRecordInteractor.getAll()
            .filter { it.id != exceptTypeId }
            .forEach {
                removeRunningRecordMediator.removeWithRecordAdd(
                    runningRecord = it,
                    timeEnded = timeEnded,
                    checkPomodoroStop = false,
                )
            }
    }

    data class Delay(
        val startedMs: Long,
        // Null if delay is not over.
        val endedMs: Long?,
        val durationMs: Long,
    )

    companion object {
        private val DELAY_TO_IGNORE_MS = TimeUnit.SECONDS.toMillis(10)
    }
}
