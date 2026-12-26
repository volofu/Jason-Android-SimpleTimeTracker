package com.example.util.simpletimetracker.feature_pomodoro.timer.viewModel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.util.simpletimetracker.core.base.BaseViewModel
import com.example.util.simpletimetracker.core.base.SingleLiveEvent
import com.example.util.simpletimetracker.core.extension.set
import com.example.util.simpletimetracker.core.interactor.DeskModeOffInteractor
import com.example.util.simpletimetracker.core.mapper.TimeMapper
import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.deskMode.interactor.DeskModeInteractor
import com.example.util.simpletimetracker.domain.record.interactor.AddRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RemoveRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.model.RunningRecord
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroSettingsInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroStateInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroNextCycleInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroPauseInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroBreakCategoryInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroBreathingInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroResumeTargetInteractor
import com.example.util.simpletimetracker.domain.pomodoro.mapper.PomodoroCycleSequenceMapper
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroBreathingDevice
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroRestartCycleInteractor
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroStartInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimeInteractor
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.feature_pomodoro.timer.interactor.PomodoroInfoInteractor
import com.example.util.simpletimetracker.feature_pomodoro.timer.mapper.PomodoroViewDataMapper
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroButtonState
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroInfo
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroInfoState
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroTimerState
import com.example.util.simpletimetracker.navigation.Router
import com.example.util.simpletimetracker.navigation.params.screen.ChangeRunningRecordFromPomodoroParams
import com.example.util.simpletimetracker.navigation.params.screen.ChangeRunningRecordParams
import com.example.util.simpletimetracker.navigation.params.screen.PomodoroSettingsParams
import com.example.util.simpletimetracker.navigation.params.screen.StandardDialogParams
import com.example.util.simpletimetracker.navigation.params.screen.TypesSelectionDialogParams
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class PomodoroViewModel @Inject constructor(
    private val router: Router,
    private val pomodoroViewDataMapper: PomodoroViewDataMapper,
    private val prefsInteractor: PrefsInteractor,
    private val pomodoroStartInteractor: PomodoroStartInteractor,
    private val pomodoroNextCycleInteractor: PomodoroNextCycleInteractor,
    private val pomodoroRestartCycleInteractor: PomodoroRestartCycleInteractor,
    private val pomodoroPauseInteractor: PomodoroPauseInteractor,
    private val getPomodoroStateInteractor: GetPomodoroStateInteractor,
    private val getPomodoroSettingsInteractor: GetPomodoroSettingsInteractor,
    private val resourceRepo: ResourceRepo,
    private val pomodoroInfoInteractor: PomodoroInfoInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val recordInteractor: RecordInteractor,
    private val addRunningRecordMediator: AddRunningRecordMediator,
    private val removeRunningRecordMediator: RemoveRunningRecordMediator,
    private val pomodoroResumeTargetInteractor: PomodoroResumeTargetInteractor,
    private val pomodoroBreakCategoryInteractor: PomodoroBreakCategoryInteractor,
    private val pomodoroCycleSequenceMapper: PomodoroCycleSequenceMapper,
    private val recordTypeInteractor: RecordTypeInteractor,
    private val deskModeInteractor: DeskModeInteractor,
    private val deskModeOffInteractor: DeskModeOffInteractor,
    private val pomodoroBreathingInteractor: PomodoroBreathingInteractor,
    private val timeMapper: TimeMapper,
    private val taskRepo: TaskRepo,
    private val taskTimeInteractor: TaskTimeInteractor,
    private val taskTimerInteractor: TaskTimerInteractor,
    private val taskSyncInteractor: TaskSyncInteractor,
) : BaseViewModel() {

    val buttonState: LiveData<PomodoroButtonState> = MutableLiveData()
    val timerState: LiveData<PomodoroTimerState> = MutableLiveData()
    val infoState: LiveData<PomodoroInfoState> = MutableLiveData()
    val statsExpanded: LiveData<Boolean> = MutableLiveData(false)
    val openTasks: SingleLiveEvent<Unit> = SingleLiveEvent()

    private var timerJob: Job? = null
    private var infoJob: Job? = null
    private var tasksJob: Job? = null

    // Not null if an infinite timer is shown instead of pomodoro cycles.
    private var countUp: PomodoroInfo.CountUp? = null

    // Break is offered once, this is when its cycle started.
    private var lastBreakPromptKey: Long? = null

    // Same for the activity started not from this screen.
    private var lastStartedOutsideKey: Long? = null

    private var currentDelay: DeskModeInteractor.Delay? = null

    fun onVisible() {
        startUpdate()
        startInfoUpdate()
        startTasksUpdate()
        // Category for break activities should be available to assign activities to.
        viewModelScope.launch { pomodoroBreakCategoryInteractor.getOrCreate() }
    }

    fun onHidden() {
        stopUpdate()
    }

    fun onIncludeUnutilizedChanged(value: Boolean) = viewModelScope.launch {
        prefsInteractor.setPomodoroPieIncludeUnutilized(value)
        updateInfoState()
    }

    fun onExpandClicked() {
        statsExpanded.set(statsExpanded.value != true)
    }

    fun onSettingsClicked() {
        router.navigate(PomodoroSettingsParams)
    }

    // Stop ends the work session: nothing should be tracked after it,
    // except of the activity that is set for the time outside of desk mode.
    fun onStartStopClicked() = viewModelScope.launch {
        val state = getPomodoroStateInteractor.execute()
        when (state) {
            is GetPomodoroStateInteractor.State.Running -> {
                turnOffDeskMode()
                return@launch
            }
            is GetPomodoroStateInteractor.State.Paused -> {
                resumeAfterPause()
                pomodoroPauseInteractor.startAfterPause()
            }
            is GetPomodoroStateInteractor.State.Stopped -> {
                if (deskModeInteractor.isEnabled()) {
                    startInDeskMode()
                    return@launch
                }
                resumeLastActivityIfNoneRunning()
                // Activity start could have started pomodoro by itself.
                if (getPomodoroStateInteractor.execute() is GetPomodoroStateInteractor.State.Stopped) {
                    pomodoroStartInteractor.start()
                }
            }
        }
        updateState()
    }

    fun onDeskModeChanged(enabled: Boolean) = viewModelScope.launch {
        if (enabled == deskModeInteractor.isEnabled()) return@launch
        if (enabled) {
            deskModeInteractor.enable()
            updateState()
        } else {
            turnOffDeskMode()
        }
    }

    fun onQuickPickClicked(typeId: Long) = viewModelScope.launch {
        startFocus(typeId)
    }

    fun onQuickPickMoreClicked() {
        showFocusActivitySelection()
    }

    fun onSwitchActivityClicked() = viewModelScope.launch {
        val isStopped = getPomodoroStateInteractor.execute() is GetPomodoroStateInteractor.State.Stopped
        if (isStopped && deskModeInteractor.isEnabled()) {
            showFocusActivitySelection()
        } else {
            showActivitySelection(
                tag = SWITCH_ACTIVITY_SELECTION_TAG,
                title = resourceRepo.getString(R.string.pomodoro_switch_activity),
                excludedTypeId = getActiveRunningRecord()?.id,
            )
        }
    }

    fun onRestartClicked() = viewModelScope.launch {
        if (deskModeInteractor.isEnabled()) {
            deskModeInteractor.restart()
        } else {
            pomodoroRestartCycleInteractor.execute()
        }
        resetAnimation()
        updateState()
    }

    // Pause means that current activity is not being focused on anymore:
    // stop it (so that the time is not tracked as work) and ask what to do during the pause.
    fun onPauseClicked() = viewModelScope.launch {
        if (getPomodoroStateInteractor.execute() !is GetPomodoroStateInteractor.State.Running) return@launch
        pomodoroPauseInteractor.pause()
        val pausedTimestamp = prefsInteractor.getPomodoroModePausedTimestampMs()
        val runningRecord = getActiveRunningRecord()
        if (runningRecord != null) {
            pomodoroResumeTargetInteractor.save(
                typeId = runningRecord.id,
                comment = runningRecord.comment,
                tags = runningRecord.tags,
                taskId = taskTimeInteractor.getTaskId(runningRecord.id),
            )
            removeRunningRecordMediator.removeWithRecordAdd(
                runningRecord = runningRecord,
                // Pause activity time starts exactly when this one ends.
                timeEnded = pausedTimestamp.takeIf { it != 0L },
                // Otherwise pomodoro would be stopped instead of paused.
                checkPomodoroStop = false,
            )
        } else {
            pomodoroResumeTargetInteractor.clear()
        }
        updateState()
        showActivitySelection(
            tag = PAUSE_ACTIVITY_SELECTION_TAG,
            title = resourceRepo.getString(R.string.change_record_message_choose_type),
            excludedTypeId = runningRecord?.id,
        )
    }

    fun onDataSelected(tag: String, dataIds: List<Long>) = viewModelScope.launch {
        // Otherwise the next screen would be opened under the dialog that is still closing.
        delay(DIALOG_CLOSE_MS)
        if (deskModeOffInteractor.onDataSelected(DESK_MODE_OWNER, tag, dataIds)) {
            router.back()
            return@launch
        }
        val typeId = dataIds.firstOrNull() ?: return@launch
        when {
            tag == PAUSE_ACTIVITY_SELECTION_TAG -> startPauseActivity(typeId)
            tag == BREAK_ACTIVITY_SELECTION_TAG -> startBreakActivity(typeId)
            tag == FOCUS_ACTIVITY_SELECTION_TAG -> startFocus(typeId)
            tag == SWITCH_ACTIVITY_SELECTION_TAG -> {
                deskModeInteractor.switchActivity(typeId)
                updateState()
            }
            tag.startsWith(TASK_ACTIVITY_SELECTION_TAG) -> {
                val taskId = tag.removePrefix(TASK_ACTIVITY_SELECTION_TAG)
                taskTimerInteractor.setType(taskId, typeId)
                startTask(taskId)
            }
            tag.startsWith(TASK_DELAY_REASON_SELECTION_TAG) -> {
                deskModeInteractor.saveDelay(typeId)
                startTask(tag.removePrefix(TASK_DELAY_REASON_SELECTION_TAG))
            }
            tag.startsWith(DELAY_REASON_SELECTION_TAG) -> {
                val focusTypeId = tag.removePrefix(DELAY_REASON_SELECTION_TAG).toLongOrNull()
                    ?: return@launch
                deskModeInteractor.saveDelay(typeId)
                startFocus(focusTypeId)
            }
        }
    }

    fun onTaskClicked() {
        openTasks.set(Unit)
    }

    fun onTaskSelected(taskId: String) = viewModelScope.launch {
        // Same as for the other dialogs.
        delay(DIALOG_CLOSE_MS)
        startTask(taskId)
    }

    fun onPositiveClick(tag: String?) {
        if (tag == BREATHING_DIALOG_TAG) pomodoroBreathingInteractor.start(PomodoroBreathingDevice.PHONE)
    }

    fun onNegativeClick(tag: String?) {
        if (tag == BREATHING_DIALOG_TAG) pomodoroBreathingInteractor.start(PomodoroBreathingDevice.WATCH)
    }

    fun onEditEntryClicked() = viewModelScope.launch {
        val runningRecord = getActiveRunningRecord() ?: return@launch
        router.navigate(
            ChangeRunningRecordFromPomodoroParams(
                params = ChangeRunningRecordParams(
                    transitionName = "",
                    id = runningRecord.id,
                    from = ChangeRunningRecordParams.From.RunningRecords,
                    preview = null,
                ),
            ),
        )
    }

    fun onPrevClicked() = viewModelScope.launch {
        pomodoroNextCycleInteractor.executePrev()
        resetAnimation()
        updateTimerState()
    }

    fun onNextClicked() = viewModelScope.launch {
        val wasBreak = getCurrentCycleType().let {
            it == PomodoroCycleType.Break || it == PomodoroCycleType.LongBreak
        }
        pomodoroNextCycleInteractor.executeNext()
        // Skipped break means going back to work.
        if (wasBreak) resumeFocusAfterBreak()
        resetAnimation()
        updateTimerState()
        updateInfoState()
    }

    // If several activities are running (multitasking), the one started last is the active one.
    private suspend fun getActiveRunningRecord(): RunningRecord? {
        return runningRecordInteractor.getAll().maxByOrNull { it.timeStarted }
    }

    private suspend fun resumeLastActivityIfNoneRunning() {
        if (runningRecordInteractor.getAll().isNotEmpty()) return
        val lastRecord = recordInteractor.getPrev(System.currentTimeMillis()) ?: return
        addRunningRecordMediator.startTimer(
            typeId = lastRecord.typeId,
            tags = lastRecord.tags,
            comment = lastRecord.comment,
        )
    }

    // Stops pause activity and brings back the activity that was paused, with its comment and tags.
    private suspend fun resumeAfterPause() {
        val target = pomodoroResumeTargetInteractor.get()
        if (target == null) {
            resumeLastActivityIfNoneRunning()
            return
        }
        val runningRecord = getActiveRunningRecord()
        if (runningRecord != null && runningRecord.id != target.typeId) {
            removeRunningRecordMediator.removeWithRecordAdd(
                runningRecord = runningRecord,
                checkPomodoroStop = false,
            )
        }
        if (!runningRecordInteractor.has(target.typeId)) {
            addRunningRecordMediator.startTimer(
                typeId = target.typeId,
                tags = target.tags,
                comment = target.comment,
                taskId = target.taskId,
            )
        }
        pomodoroResumeTargetInteractor.clear()
    }

    private suspend fun turnOffDeskMode() {
        val isFinished = deskModeOffInteractor.turnOff(DESK_MODE_OWNER)
        updateState()
        if (isFinished) router.back()
    }

    private suspend fun startInDeskMode() {
        val runningTypeId = getActiveRunningRecord()?.id
        if (runningTypeId != null) startFocus(runningTypeId) else showFocusActivitySelection()
    }

    // It should be known what the delay was spent on, otherwise pomodoro is not started.
    private suspend fun startFocus(typeId: Long) {
        if (!deskModeInteractor.startFocus(typeId)) showDelayReasonSelection(DELAY_REASON_SELECTION_TAG + typeId)
        updateState()
    }

    private suspend fun startPendingTask() {
        taskTimerInteractor.takePending()?.let { startTask(it) }
    }

    private suspend fun startTask(taskId: String) {
        when (taskTimerInteractor.start(taskId)) {
            is TaskTimerInteractor.StartResult.NeedsActivity -> {
                val title = taskRepo.get(taskId)?.title.orEmpty()
                showActivitySelection(
                    tag = TASK_ACTIVITY_SELECTION_TAG + taskId,
                    title = resourceRepo.getString(R.string.notion_task_activity_title, title),
                    subtitle = resourceRepo.getString(R.string.notion_task_activity_subtitle),
                )
            }
            is TaskTimerInteractor.StartResult.NeedsDelayReason ->
                showDelayReasonSelection(TASK_DELAY_REASON_SELECTION_TAG + taskId)
            is TaskTimerInteractor.StartResult.Started,
            is TaskTimerInteractor.StartResult.NotFound,
            -> Unit
        }
        updateState()
    }

    private suspend fun showDelayReasonSelection(tag: String) {
        val delay = deskModeInteractor.getDelay() ?: return
        val duration = timeMapper.formatDuration(TimeUnit.MILLISECONDS.toSeconds(delay.durationMs))
        showActivitySelection(
            tag = tag,
            title = resourceRepo.getString(R.string.desk_mode_delay_reason_title, duration),
            subtitle = resourceRepo.getString(R.string.desk_mode_delay_reason_subtitle),
        )
    }

    private fun showFocusActivitySelection() {
        showActivitySelection(
            tag = FOCUS_ACTIVITY_SELECTION_TAG,
            title = resourceRepo.getString(R.string.desk_mode_choose_activity),
        )
    }

    private fun showActivitySelection(
        tag: String,
        title: String,
        subtitle: String = "",
        excludedTypeId: Long? = null,
    ) {
        TypesSelectionDialogParams(
            tag = tag,
            title = title,
            subtitle = subtitle,
            type = TypesSelectionDialogParams.Type.Activity,
            selectedTypeIds = emptyList(),
            selectedTagValues = emptyList(),
            selectedTagValueOnStart = emptyList(),
            isMultiSelectAvailable = false,
            idsShouldBeVisible = emptyList(),
            excludedTypeIds = listOfNotNull(excludedTypeId),
            showHints = false,
            allowTagValueSelection = false,
        ).let(router::navigate)
    }

    // Pause activity is tracked as a regular running activity, but pomodoro stays paused:
    // no cycles, no tags or comment prompt.
    private suspend fun startPauseActivity(typeId: Long) {
        if (getPomodoroStateInteractor.execute() !is GetPomodoroStateInteractor.State.Paused) return
        if (!runningRecordInteractor.has(typeId)) {
            val pausedTimestamp = prefsInteractor.getPomodoroModePausedTimestampMs()
            addRunningRecordMediator.startTimer(
                typeId = typeId,
                tags = emptyList(),
                comment = "",
                timeStarted = if (pausedTimestamp != 0L) {
                    AddRunningRecordMediator.StartTime.Timestamp(pausedTimestamp)
                } else {
                    AddRunningRecordMediator.StartTime.TakeCurrent
                },
            )
        }
        updateState()
    }

    private suspend fun getCurrentCycleType(): PomodoroCycleType? {
        if (getPomodoroStateInteractor.execute() !is GetPomodoroStateInteractor.State.Running) return null
        val virtualNow = System.currentTimeMillis() - prefsInteractor.getPomodoroModeStartedTimestampMs()
        return pomodoroCycleSequenceMapper
            .getAt(virtualNow, getPomodoroSettingsInteractor.execute())
            ?.type
    }

    // When a break cycle starts, activities for a real break are offered first,
    // the other ones are one tap away.
    private suspend fun checkBreakPrompt() {
        if (getPomodoroStateInteractor.execute() !is GetPomodoroStateInteractor.State.Running) return
        val started = prefsInteractor.getPomodoroModeStartedTimestampMs()
        val virtualNow = System.currentTimeMillis() - started
        val cycle = pomodoroCycleSequenceMapper
            .getAt(virtualNow, getPomodoroSettingsInteractor.execute())
            ?: return
        if (cycle.type == PomodoroCycleType.Focus) return

        val key = started + cycle.startMs
        if (key == lastBreakPromptKey) return
        lastBreakPromptKey = key

        showBreakActivitySelection()
        // On top of the activities, because it is relevant only when the break starts.
        val isJustStarted = virtualNow - cycle.startMs < BREATHING_PROMPT_PERIOD_MS
        if (isJustStarted && prefsInteractor.getPomodoroBreathingEnabled()) showBreathingDialog()
    }

    private fun showBreathingDialog() {
        StandardDialogParams(
            tag = BREATHING_DIALOG_TAG,
            title = resourceRepo.getString(R.string.pomodoro_breathing_title),
            message = resourceRepo.getString(R.string.pomodoro_breathing_message),
            btnPositive = resourceRepo.getString(R.string.pomodoro_breathing_phone),
            btnNegative = resourceRepo.getString(R.string.pomodoro_breathing_watch),
        ).let(router::navigate)
    }

    // Activity can be started not from this screen, for example from a widget.
    // Pomodoro should start with it, but only after the delay is explained.
    private suspend fun checkStartedOutside() {
        val delay = deskModeInteractor.getDelay() ?: return
        val running = getActiveRunningRecord() ?: return
        if (running.timeStarted == lastStartedOutsideKey) return
        lastStartedOutsideKey = running.timeStarted
        if (delay.endedMs != null) startFocus(running.id)
    }

    private suspend fun showBreakActivitySelection() {
        val breakTypeIds = pomodoroBreakCategoryInteractor.getBreakTypeIds()
        // Nothing to offer if no activity is assigned to the break category.
        if (breakTypeIds.isEmpty()) return
        val runningId = getActiveRunningRecord()?.id
        if (runningId != null && runningId in breakTypeIds) return

        val typesToHide = recordTypeInteractor.getAll()
            .filter { !it.hidden && it.id !in breakTypeIds }
            .map { it.id }
        TypesSelectionDialogParams(
            tag = BREAK_ACTIVITY_SELECTION_TAG,
            title = resourceRepo.getString(R.string.pomodoro_break_select_title),
            subtitle = "",
            type = TypesSelectionDialogParams.Type.Activity,
            selectedTypeIds = emptyList(),
            selectedTagValues = emptyList(),
            selectedTagValueOnStart = emptyList(),
            isMultiSelectAvailable = false,
            idsShouldBeVisible = emptyList(),
            excludedTypeIds = typesToHide,
            showHints = false,
            allowTagValueSelection = false,
            showExcludedTypesButtonText = resourceRepo.getString(R.string.pomodoro_break_show_all),
        ).let(router::navigate)
    }

    // Work activity ends when the break starts, it is brought back when the break is skipped.
    private suspend fun startBreakActivity(typeId: Long) {
        val breakTypeIds = pomodoroBreakCategoryInteractor.getBreakTypeIds()
        val runningRecord = getActiveRunningRecord()
        if (runningRecord != null && runningRecord.id != typeId) {
            if (runningRecord.id !in breakTypeIds) {
                pomodoroResumeTargetInteractor.save(
                    typeId = runningRecord.id,
                    comment = runningRecord.comment,
                    tags = runningRecord.tags,
                    taskId = taskTimeInteractor.getTaskId(runningRecord.id),
                )
            }
            removeRunningRecordMediator.removeWithRecordAdd(
                runningRecord = runningRecord,
                checkPomodoroStop = false,
            )
        }
        if (!runningRecordInteractor.has(typeId)) {
            addRunningRecordMediator.startTimer(
                typeId = typeId,
                tags = emptyList(),
                comment = "",
            )
        }
        updateInfoState()
    }

    private suspend fun resumeFocusAfterBreak() {
        val target = pomodoroResumeTargetInteractor.get() ?: return
        val runningRecord = getActiveRunningRecord()
        if (runningRecord?.id == target.typeId) return
        if (runningRecord != null) {
            removeRunningRecordMediator.removeWithRecordAdd(
                runningRecord = runningRecord,
                checkPomodoroStop = false,
            )
        }
        addRunningRecordMediator.startTimer(
            typeId = target.typeId,
            tags = target.tags,
            comment = target.comment,
            taskId = target.taskId,
        )
        pomodoroResumeTargetInteractor.clear()
    }

    private fun resetAnimation() {
        timerState.value?.copy(progress = 0)?.let(timerState::set)
    }

    private fun startUpdate() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                updateButtonState()
                updateTimerState()
                delay(TIMER_UPDATE_MS)
            }
        }
    }

    private fun stopUpdate() {
        timerJob?.cancel()
        infoJob?.cancel()
        tasksJob?.cancel()
    }

    // Tasks can be started from Notion, while this screen is opened it should happen soon.
    private fun startTasksUpdate() {
        tasksJob?.cancel()
        tasksJob = viewModelScope.launch {
            while (isActive) {
                // Was requested while the app was closed, no need to wait for the network.
                startPendingTask()
                taskSyncInteractor.pull()
                startPendingTask()
                delay(TASKS_UPDATE_MS)
            }
        }
    }

    private suspend fun updateState() {
        // Timer depends on the info.
        updateInfoState()
        updateButtonState()
        updateTimerState()
    }

    private fun startInfoUpdate() {
        infoJob?.cancel()
        infoJob = viewModelScope.launch {
            while (isActive) {
                updateInfoState()
                checkBreakPrompt()
                checkStartedOutside()
                delay(INFO_UPDATE_MS)
            }
        }
    }

    private suspend fun updateInfoState() {
        val info = pomodoroInfoInteractor.execute()
        countUp = info.countUp
        currentDelay = info.delay
        infoState.set(pomodoroViewDataMapper.mapInfoState(info))
    }

    private suspend fun updateButtonState() {
        val data = loadButtonState()
        buttonState.set(data)
    }

    private suspend fun loadButtonState(): PomodoroButtonState {
        return pomodoroViewDataMapper.mapButtonState(
            showMoreControls = prefsInteractor.getPomodoroShowMoreControls(),
            state = getPomodoroStateInteractor.execute(),
        )
    }

    private suspend fun updateTimerState() {
        val data = loadTimerState()
        timerState.set(data)
    }

    private suspend fun loadTimerState(): PomodoroTimerState {
        return pomodoroViewDataMapper.mapTimerState(
            state = getPomodoroStateInteractor.execute(),
            timeStartedMs = prefsInteractor.getPomodoroModeStartedTimestampMs(),
            timePausedMs = prefsInteractor.getPomodoroModePausedTimestampMs(),
            timerUpdateMs = TIMER_UPDATE_MS,
            settings = getPomodoroSettingsInteractor.execute(),
            countUpElapsedMs = countUp?.let { System.currentTimeMillis() - it.startedMs },
            countUpIsPause = countUp?.isPause ?: true,
            delayMs = currentDelay?.let { (it.endedMs ?: System.currentTimeMillis()) - it.startedMs },
        )
    }

    companion object {
        private const val TIMER_UPDATE_MS = 250L
        private const val INFO_UPDATE_MS = 1000L
        private const val TASKS_UPDATE_MS = 15_000L
        private const val DIALOG_CLOSE_MS = 300L
        private const val BREATHING_PROMPT_PERIOD_MS = 60_000L
        private const val DESK_MODE_OWNER = "POMODORO"
        private const val BREATHING_DIALOG_TAG = "POMODORO_BREATHING_DIALOG_TAG"
        private const val FOCUS_ACTIVITY_SELECTION_TAG = "POMODORO_FOCUS_ACTIVITY_SELECTION_TAG"
        private const val SWITCH_ACTIVITY_SELECTION_TAG = "POMODORO_SWITCH_ACTIVITY_SELECTION_TAG"
        private const val DELAY_REASON_SELECTION_TAG = "POMODORO_DELAY_REASON_SELECTION_TAG_"
        private const val TASK_ACTIVITY_SELECTION_TAG = "POMODORO_TASK_ACTIVITY_SELECTION_TAG_"
        private const val TASK_DELAY_REASON_SELECTION_TAG = "POMODORO_TASK_DELAY_REASON_SELECTION_TAG_"
        private const val BREAK_ACTIVITY_SELECTION_TAG = "POMODORO_BREAK_ACTIVITY_SELECTION_TAG"
        private const val PAUSE_ACTIVITY_SELECTION_TAG = "POMODORO_PAUSE_ACTIVITY_SELECTION_TAG"
    }
}
