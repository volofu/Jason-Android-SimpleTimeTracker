package com.example.util.simpletimetracker.data_local.task

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskDBO(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "estimate_minutes")
    val estimateMinutes: Double?,

    @ColumnInfo(name = "type_id")
    val typeId: Long,

    @ColumnInfo(name = "is_done")
    val isDone: Boolean,

    @ColumnInfo(name = "last_edited")
    val lastEditedMs: Long,

    @ColumnInfo(name = "is_dirty")
    val isDirty: Boolean,

    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean,
)
