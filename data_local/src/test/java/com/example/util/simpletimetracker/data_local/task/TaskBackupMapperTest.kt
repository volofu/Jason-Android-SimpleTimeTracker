package com.example.util.simpletimetracker.data_local.task

import com.example.util.simpletimetracker.domain.task.model.Task
import com.example.util.simpletimetracker.domain.task.model.TaskSession
import com.example.util.simpletimetracker.domain.task.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskBackupMapperTest {

    private val subject = TaskBackupMapper(TaskDataLocalMapper())

    @Test
    fun task() {
        val task = Task(
            id = "id",
            pageId = "page",
            title = "🪨 Report",
            estimateMinutes = 12.5,
            typeId = 3,
            isDone = true,
            lastEditedMs = 100,
            pushedStatus = TaskStatus.PAUSED,
            isDirty = true,
            isCreateAttempted = true,
        )
        assertEquals(task, restore(subject.toBackupString(task)))

        val empty = task.copy(
            pageId = null,
            estimateMinutes = null,
            isDone = false,
            pushedStatus = null,
            isDirty = false,
            isCreateAttempted = false,
        )
        assertEquals(empty, restore(subject.toBackupString(empty)))
    }

    @Test
    fun titleDoesNotBreakTheFile() {
        val task = Task("id", null, "a\tb\nc", null, 0, false, 0, null, false)
        val text = subject.toBackupString(task)
        assertEquals(1, text.count { it == '\n' })
        assertEquals("a b c", restore(text)?.title)
    }

    @Test
    fun session() {
        val session = TaskSession(
            id = "id",
            taskId = "task",
            recordId = 1,
            typeId = 2,
            timeStarted = 3,
            timeEnded = 4,
            pageId = "page",
            isDirty = true,
            isCreateAttempted = true,
        )
        listOf(session, session.copy(pageId = null, isDirty = false, isCreateAttempted = false)).forEach {
            val parts = subject.toBackupString(it).trimEnd('\n').split("\t")
            assertEquals(it, subject.sessionFromBackupString(parts))
            assertNull(subject.taskFromBackupString(parts))
        }
    }

    private fun restore(text: String): Task? {
        return subject.taskFromBackupString(text.trimEnd('\n').split("\t"))
    }
}
