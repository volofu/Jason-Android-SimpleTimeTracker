package com.example.util.simpletimetracker.feature_task_sync.sync

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.task.interactor.TaskTimerInteractor
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import com.example.util.simpletimetracker.feature_task_sync.api.TaskSyncAnswer.Command
import com.example.util.simpletimetracker.feature_task_sync.storage.TaskSyncStorage
import com.example.util.simpletimetracker.feature_task_sync.storage.TaskSyncStorage.HandledCommand
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Start and stop that were pressed in the task app.
 */
class TaskSyncCommandHandler @Inject constructor(
    private val storage: TaskSyncStorage,
    private val taskRepo: TaskRepo,
    private val taskTimerInteractor: TaskTimerInteractor,
    private val pendingStartNotifier: TaskPendingStartNotifier,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    /**
     * Returns true if there are new results to send.
     */
    suspend fun handle(commands: List<Command>, serverNowMs: Long?): Boolean {
        if (commands.isEmpty()) return false
        val handledIds = storage.commands.map { it.id }.toSet()
        val receivedIds = commands.map { it.id }.toSet()
        // Task app did not get the result, it is not executed again.
        storage.commands = storage.commands.map { if (it.id in receivedIds) it.copy(isSent = false) else it }

        val new = commands.filter { it.id !in handledIds }.distinctBy { it.id }.sortedBy { it.createdMs }
        if (new.isEmpty()) return false
        // Is saved first: if the app is closed in the middle, command is not executed twice.
        storage.commands += new.map { HandledCommand(id = it.id, result = RESULT_FAILED, isSent = false) }

        val now = serverNowMs ?: currentTimestampProvider.get()
        new.forEachIndexed { index, command ->
            val result = when {
                now - command.createdMs > VALID_MS -> RESULT_EXPIRED
                isSuperseded(command, new.drop(index + 1)) -> RESULT_SUPERSEDED
                else -> try {
                    execute(command)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.e(e)
                    RESULT_FAILED
                }
            }
            storage.commands = storage.commands.map { if (it.id == command.id) it.copy(result = result) else it }
        }
        return true
    }

    // Only one task can be running.
    private fun isSuperseded(command: Command, next: List<Command>): Boolean {
        return command.type == TYPE_START &&
            next.any { it.type == TYPE_START || (it.type == TYPE_STOP && it.taskId == command.taskId) }
    }

    private suspend fun execute(command: Command): String = when (command.type) {
        TYPE_START -> start(command.taskId)
        TYPE_STOP -> if (taskTimerInteractor.stop(command.taskId)) RESULT_STOPPED else RESULT_NOT_RUNNING
        else -> RESULT_UNSUPPORTED
    }

    private suspend fun start(taskId: String): String = when (taskTimerInteractor.start(taskId)) {
        is TaskTimerInteractor.StartResult.Started -> RESULT_STARTED
        is TaskTimerInteractor.StartResult.NotFound -> RESULT_NOT_FOUND
        is TaskTimerInteractor.StartResult.NeedsActivity -> RESULT_NEEDS_ACTIVITY
        is TaskTimerInteractor.StartResult.NeedsDelayReason -> {
            taskTimerInteractor.savePending(taskId)
            pendingStartNotifier.show(taskRepo.get(taskId)?.title.orEmpty())
            RESULT_NEEDS_DELAY_REASON
        }
    }

    companion object {
        private const val TYPE_START = "start"
        private const val TYPE_STOP = "stop"

        private const val RESULT_STARTED = "started"
        private const val RESULT_STOPPED = "stopped"
        private const val RESULT_NEEDS_ACTIVITY = "needs_activity"
        private const val RESULT_NEEDS_DELAY_REASON = "needs_delay_reason"
        private const val RESULT_NOT_RUNNING = "not_running"
        private const val RESULT_NOT_FOUND = "not_found"
        private const val RESULT_EXPIRED = "expired"
        private const val RESULT_SUPERSEDED = "superseded"
        private const val RESULT_UNSUPPORTED = "unsupported"
        private const val RESULT_FAILED = "failed"

        // Background check is every 15 minutes, older command is not what the user wants now.
        private val VALID_MS = TimeUnit.MINUTES.toMillis(20)
    }
}
