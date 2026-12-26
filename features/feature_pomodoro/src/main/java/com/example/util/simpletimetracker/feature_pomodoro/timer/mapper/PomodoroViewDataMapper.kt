package com.example.util.simpletimetracker.feature_pomodoro.timer.mapper

import com.example.util.simpletimetracker.core.mapper.ColorMapper
import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.extension.toDuration
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroStateInteractor
import com.example.util.simpletimetracker.domain.pomodoro.mapper.PomodoroCycleDurationsMapper
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleSettings
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroButtonState
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroInfo
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroInfoState
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroTimerState
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class PomodoroViewDataMapper @Inject constructor(
    private val resourceRepo: ResourceRepo,
    private val pomodoroCycleDurationsMapper: PomodoroCycleDurationsMapper,
    private val pomodoroStatsViewDataMapper: PomodoroStatsViewDataMapper,
    private val colorMapper: ColorMapper,
) {

    fun mapButtonState(
        showMoreControls: Boolean,
        state: GetPomodoroStateInteractor.State,
    ): PomodoroButtonState {
        val isStarted = state is GetPomodoroStateInteractor.State.Running
        val iconResId = if (isStarted) {
            R.drawable.button_stop
        } else {
            R.drawable.button_play
        }
        val buttons = if (showMoreControls) {
            setOf(
                PomodoroButtonState.Button.Prev,
                PomodoroButtonState.Button.Start,
                PomodoroButtonState.Button.Next,
                PomodoroButtonState.Button.Restart,
                PomodoroButtonState.Button.Pause,
            )
        } else {
            setOf(
                PomodoroButtonState.Button.Restart,
                PomodoroButtonState.Button.Start,
                PomodoroButtonState.Button.Next,
            )
        }

        return PomodoroButtonState(
            iconResId = iconResId,
            additionalButtonsVisible = isStarted,
            buttons = buttons,
        )
    }

    fun mapTimerState(
        state: GetPomodoroStateInteractor.State,
        timeStartedMs: Long,
        timePausedMs: Long,
        timerUpdateMs: Long,
        settings: PomodoroCycleSettings,
        // Not null if an infinite timer is shown instead of pomodoro cycles.
        countUpElapsedMs: Long? = null,
        countUpIsPause: Boolean = true,
        // Not null if pomodoro is not started in desk mode.
        delayMs: Long? = null,
    ): PomodoroTimerState {
        // Min increment of one pixel.
        val maxProgress = 1024 * Math.PI
        val isStarted = state !is GetPomodoroStateInteractor.State.Stopped
        val isPaused = state is GetPomodoroStateInteractor.State.Paused

        if (delayMs != null && !isStarted) {
            return mapPauseTimerState(
                elapsedMs = delayMs,
                hint = R.string.desk_mode_delay_hint,
                referenceMs = DELAY_REFERENCE_MS,
                maxProgress = maxProgress.toInt(),
                timerUpdateMs = timerUpdateMs,
            )
        }

        if (countUpElapsedMs != null && !isStartedAndRunning(state)) {
            return mapPauseTimerState(
                elapsedMs = countUpElapsedMs,
                hint = if (countUpIsPause) R.string.pomodoro_info_pause else R.string.pomodoro_info_elapsed,
                referenceMs = settings.focusTimeMs,
                maxProgress = maxProgress.toInt(),
                timerUpdateMs = timerUpdateMs,
            )
        }

        return if (isStarted) {
            val timerUpdate = if (isPaused) 0 else timerUpdateMs
            val result = pomodoroCycleDurationsMapper.map(
                timeStartedMs = if (isPaused) {
                    timeStartedMs + System.currentTimeMillis() - timePausedMs
                } else {
                    timeStartedMs
                },
                settings = settings,
            )
            val currentCycle = result.cycleType
            val cycleDuration = pomodoroCycleDurationsMapper.mapToCycleTime(
                cycleType = result.cycleType,
                settings = settings,
            )
            val currentCycleDuration = result.currentCycleDurationMs

            val timeLeft = cycleDuration - currentCycleDuration
            val progression = (currentCycleDuration + timerUpdate) *
                maxProgress / cycleDuration
            val times = formatInterval(timeLeft)

            PomodoroTimerState(
                maxProgress = maxProgress.toInt(),
                progress = progression.toInt(),
                timerUpdateMs = timerUpdate,
                time = mapToTime(times),
                currentCycleHint = mapCurrentStateHint(currentCycle),
            )
        } else {
            val times = formatInterval(settings.focusTimeMs)
            val currentCycle = PomodoroCycleType.Focus

            PomodoroTimerState(
                maxProgress = maxProgress.toInt(),
                progress = 0,
                timerUpdateMs = timerUpdateMs,
                time = mapToTime(times),
                currentCycleHint = mapCurrentStateHint(currentCycle),
            )
        }
    }

    fun mapInfoState(
        info: PomodoroInfo,
    ): PomodoroInfoState {
        val activity = info.activity
        val hasActivity = activity != null
        val hasComment = activity?.comment?.isNotBlank() == true
        val typeName = when {
            activity?.name?.isNotEmpty() == true -> activity.name
            info.delay != null -> resourceRepo.getString(R.string.desk_mode_nothing_tracked)
            else -> resourceRepo.getString(R.string.pomodoro_info_no_activity)
        }
        val comment = when {
            hasComment -> activity?.comment.orEmpty().trim()
            !hasActivity && info.delay != null -> resourceRepo.getString(R.string.desk_mode_choose_activity)
            else -> resourceRepo.getString(R.string.pomodoro_info_no_comment)
        }

        val entryTimes = info.entry?.let { entry ->
            listOf(
                R.string.pomodoro_info_total to entry.totalMs,
                R.string.pomodoro_state_focus to entry.focusMs,
                R.string.pomodoro_info_pause to entry.pauseMs,
            ).joinToString(separator = "  \u00B7  ") { (label, value) ->
                "${resourceRepo.getString(label)} ${formatClock(value)}"
            }
        }.orEmpty()

        val pausedActivity = info.pausedActivity?.let {
            val name = it.name.ifEmpty { resourceRepo.getString(R.string.pomodoro_info_no_activity) }
            resourceRepo.getString(R.string.pomodoro_info_paused_task, name)
        }.orEmpty()
        val pausedComment = info.pausedActivity?.let {
            val pausedComment = it.comment.trim()
                .ifEmpty { resourceRepo.getString(R.string.pomodoro_info_no_comment) }
            resourceRepo.getString(R.string.pomodoro_info_paused_comment, pausedComment)
        }.orEmpty()

        val task = when {
            info.taskTitle != null -> resourceRepo.getString(R.string.notion_task_current, info.taskTitle)
            info.isTasksAvailable -> resourceRepo.getString(R.string.notion_task_choose)
            else -> ""
        }

        return PomodoroInfoState(
            isDeskMode = info.isDeskMode,
            activityName = typeName,
            comment = comment,
            isCommentPlaceholder = !hasComment,
            task = task,
            pausedActivity = pausedActivity,
            pausedComment = pausedComment,
            entryTimes = entryTimes,
            editButtonVisible = activity?.isRunning == true,
            quickPicks = info.quickPicks.map {
                PomodoroInfoState.QuickPick(
                    typeId = it.id,
                    name = it.name,
                    color = colorMapper.mapToColorInt(it.color, info.isDarkTheme),
                )
            },
            stats = pomodoroStatsViewDataMapper.map(info),
        )
    }

    // 1:23:45
    private fun formatClock(durationMs: Long): String {
        val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(durationMs.coerceAtLeast(0L))
        val hr = totalSeconds / 3600
        val min = totalSeconds % 3600 / 60
        val sec = totalSeconds % 60
        return "$hr:${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
    }

    private fun isStartedAndRunning(state: GetPomodoroStateInteractor.State): Boolean {
        return state is GetPomodoroStateInteractor.State.Running
    }

    // Time on an activity without pomodoro cycles is not limited, but the focus time is a reference
    // for how long is too long: ring fills and background turns from white to red.
    private fun mapPauseTimerState(
        elapsedMs: Long,
        hint: Int,
        referenceMs: Long,
        maxProgress: Int,
        timerUpdateMs: Long,
    ): PomodoroTimerState {
        val elapsed = elapsedMs.coerceAtLeast(0L)
        val fraction = if (referenceMs > 0L) {
            (elapsed.toDouble() / referenceMs).coerceIn(0.0, 1.0).toFloat()
        } else {
            1f
        }
        return PomodoroTimerState(
            maxProgress = maxProgress,
            progress = (fraction * maxProgress).toInt(),
            timerUpdateMs = timerUpdateMs,
            time = mapToTime(formatInterval(elapsed)),
            currentCycleHint = resourceRepo.getString(hint),
            pauseBackgroundFraction = fraction,
        )
    }

    private fun mapToTime(
        data: TimeState,
    ): String {
        val minutes = data.min.toDuration()
        val seconds = data.sec.toDuration()
        return if (data.hr > 0) "${data.hr}:$minutes:$seconds" else "$minutes:$seconds"
    }

    private fun formatInterval(interval: Long): TimeState {
        val hr: Long = TimeUnit.MILLISECONDS.toHours(
            interval,
        )
        val min: Long = TimeUnit.MILLISECONDS.toMinutes(
            interval - TimeUnit.HOURS.toMillis(hr),
        )
        val sec: Long = TimeUnit.MILLISECONDS.toSeconds(
            interval - TimeUnit.HOURS.toMillis(hr) - TimeUnit.MINUTES.toMillis(min),
        )
        return TimeState(
            hr = hr,
            min = min,
            sec = sec,
        )
    }

    private fun mapCurrentStateHint(
        cycleType: PomodoroCycleType,
    ): String {
        return when (cycleType) {
            is PomodoroCycleType.Focus -> R.string.pomodoro_state_focus
            is PomodoroCycleType.Break -> R.string.pomodoro_state_break
            is PomodoroCycleType.LongBreak -> R.string.pomodoro_state_long_break
        }.let(resourceRepo::getString)
    }

    companion object {
        // Choosing what to do should not take longer.
        private const val DELAY_REFERENCE_MS = 5 * 60 * 1000L
    }

    private data class TimeState(
        val hr: Long,
        val min: Long,
        val sec: Long,
    )
}
