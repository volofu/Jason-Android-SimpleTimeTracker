package com.example.util.simpletimetracker.domain.task

import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.model.RunningRecord
import com.example.util.simpletimetracker.domain.task.interactor.TaskSessionInteractor
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.repo.TaskRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock

class TaskSessionInteractorTest {

    @Test
    fun durations(): Unit = runBlocking {
        val sessions = listOf(session("1", "a", 0, 100), session("2", "b", 100, 150), session("3", "a", 200, 250))
        val taskRepo: TaskRepo = mock {
            onBlocking { getSessions() } doAnswer { sessions }
            onBlocking { getLinks() } doAnswer { mapOf(1L to "a", 2L to "c", 9L to "b") }
        }
        val running: RunningRecordInteractor = mock {
            onBlocking { getAll() } doAnswer { listOf(1L, 2L, 3L).map { RunningRecord(it, 900, "", emptyList()) } }
        }
        val clock: CurrentTimestampProvider = mock { on { get() } doAnswer { 1000L } }
        val subject = TaskSessionInteractor(taskRepo, mock(), running, clock)

        assertEquals(mapOf("a" to 250L, "b" to 50L, "c" to 100L), subject.getDurations())
        assertEquals(listOf("3", "1"), subject.getSessions("a").map { it.id })
    }

    private fun session(id: String, taskId: String, start: Long, end: Long) = TaskSession(
        id = id,
        taskId = taskId,
        recordId = 1,
        typeId = 1,
        timeStarted = start,
        timeEnded = end,
        isDirty = false,
    )
}
