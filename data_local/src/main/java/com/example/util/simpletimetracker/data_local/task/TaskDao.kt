package com.example.util.simpletimetracker.data_local.task

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TaskDao {

    @Query("SELECT * FROM tasks")
    suspend fun getAll(): List<TaskDBO>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun get(id: String): TaskDBO?

    @Query("SELECT * FROM tasks WHERE page_id = :pageId LIMIT 1")
    suspend fun getByPageId(pageId: String): TaskDBO?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(data: TaskDBO)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM tasks")
    suspend fun clear()

    @Query("SELECT * FROM taskSessions")
    suspend fun getSessions(): List<TaskSessionDBO>

    @Query("SELECT * FROM taskSessions WHERE record_id = :recordId LIMIT 1")
    suspend fun getSessionByRecord(recordId: Long): TaskSessionDBO?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(data: TaskSessionDBO)

    @Query("DELETE FROM taskSessions WHERE id = :id")
    suspend fun deleteSession(id: String)

    @Query("DELETE FROM taskSessions")
    suspend fun clearSessions()

    @Query("SELECT * FROM taskLinks")
    suspend fun getLinks(): List<TaskLinkDBO>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(data: TaskLinkDBO)

    @Query("DELETE FROM taskLinks WHERE type_id = :typeId")
    suspend fun deleteLink(typeId: Long)

    @Query("DELETE FROM taskLinks")
    suspend fun clearLinks()
}
