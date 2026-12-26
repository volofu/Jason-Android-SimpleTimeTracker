package com.example.util.simpletimetracker.data_local.task

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Task of a running activity.
 */
@Entity(tableName = "taskLinks")
data class TaskLinkDBO(
    @PrimaryKey
    @ColumnInfo(name = "type_id")
    val typeId: Long,

    @ColumnInfo(name = "task_id")
    val taskId: String,
)
