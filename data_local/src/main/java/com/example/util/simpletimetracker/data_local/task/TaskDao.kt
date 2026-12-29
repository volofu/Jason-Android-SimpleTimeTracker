package com.example.util.simpletimetracker.data_local.task

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TaskDao {

    @Query("SELECT * FROM tasks WHERE is_deleted = 0")
    suspend fun getAll(): List<TaskDBO>

    @Query("SELECT * FROM tasks WHERE is_dirty = 1")
    suspend fun getDirty(): List<TaskDBO>

    @Query("UPDATE tasks SET is_dirty = 1")
    suspend fun markAllDirty()

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun get(id: String): TaskDBO?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(data: TaskDBO)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM tasks")
    suspend fun clear()

    @Query("SELECT * FROM taskSessions WHERE is_deleted = 0")
    suspend fun getSessions(): List<TaskSessionDBO>

    @Query("SELECT * FROM taskSessions WHERE is_dirty = 1")
    suspend fun getDirtySessions(): List<TaskSessionDBO>

    @Query("UPDATE taskSessions SET is_dirty = 1")
    suspend fun markAllSessionsDirty()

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
