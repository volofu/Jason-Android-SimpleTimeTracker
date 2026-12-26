package com.example.util.simpletimetracker.domain.pomodoro.interactor

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.pomodoro.mapper.PomodoroCycleDurationsMapper
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import javax.inject.Inject

class PomodoroStopInteractor @Inject constructor(
    private val prefsInteractor: PrefsInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val pomodoroCycleNotificationInteractor: PomodoroCycleNotificationInteractor,
    private val pomodoroCycleLogInteractor: PomodoroCycleLogInteractor,
    private val getPomodoroStateInteractor: GetPomodoroStateInteractor,
    private val getPomodoroSettingsInteractor: GetPomodoroSettingsInteractor,
    private val pomodoroCycleDurationsMapper: PomodoroCycleDurationsMapper,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    suspend fun stop() {
        // Unfinished cycle is logged as cut short.
        pomodoroCycleLogInteractor.sync(cutShort = true)
        prefsInteractor.setPomodoroModeStartedTimestampMs(0)
        prefsInteractor.setPomodoroModePausedTimestampMs(0)
        prefsInteractor.setPomodoroEntryStartedTimestampMs(0)
        prefsInteractor.setPomodoroPauseTotalMs(0)
        prefsInteractor.setPomodoroResumeTypeId(0)
        pomodoroCycleLogInteractor.reset()
        pomodoroCycleNotificationInteractor.cancel()
        // Time until the next pomodoro is a delay.
        if (prefsInteractor.getDeskModeEnabled()) {
            prefsInteractor.setDeskModeDelayStarted(currentTimestampProvider.get())
        }
    }

    suspend fun checkAndStop(typeId: Long) {
        if (!prefsInteractor.getEnablePomodoroMode()) return

        val currentRunningRecords = runningRecordInteractor.getAll().map { it.id }

        if (prefsInteractor.getDeskModeEnabled()) {
            // There is no focus without an activity, but a break can be without one.
            if (currentRunningRecords.isEmpty() && isFocusRunning()) stop()
            return
        }

        val typesWithAutoStart = prefsInteractor.getAutostartPomodoroActivities()

        // If was auto started and when stopped.
        if (typeId in typesWithAutoStart &&
            currentRunningRecords.none { it in typesWithAutoStart }
        ) {
            stop()
        }
    }

    private suspend fun isFocusRunning(): Boolean {
        if (getPomodoroStateInteractor.execute() !is GetPomodoroStateInteractor.State.Running) return false
        return pomodoroCycleDurationsMapper.map(
            timeStartedMs = prefsInteractor.getPomodoroModeStartedTimestampMs(),
            settings = getPomodoroSettingsInteractor.execute(),
        ).cycleType == PomodoroCycleType.Focus
    }
}
