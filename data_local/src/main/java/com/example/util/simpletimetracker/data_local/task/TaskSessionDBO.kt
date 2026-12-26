package com.example.util.simpletimetracker.data_local.task

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "taskSessions")
data class TaskSessionDBO(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "task_id")
    val taskId: String,

    @ColumnInfo(name = "record_id")
    val recordId: Long,

    @ColumnInfo(name = "type_id")
    val typeId: Long,

    @ColumnInfo(name = "time_started")
    val timeStarted: Long,

    @ColumnInfo(name = "time_ended")
    val timeEnded: Long,

    @ColumnInfo(name = "page_id")
    val pageId: String?,

    @ColumnInfo(name = "is_dirty")
    val isDirty: Boolean,

    @ColumnInfo(name = "is_create_attempted")
    val isCreateAttempted: Boolean,
)
